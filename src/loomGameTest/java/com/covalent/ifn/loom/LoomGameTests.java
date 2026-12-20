package com.covalent.ifn.loom;

import appeng.api.orientation.IOrientationStrategy;
import com.covalent.ifn.block.*;
import com.covalent.ifn.factory.*;
import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.storage.FactoryVolumes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.io.IOException;
import java.util.*;
import static com.covalent.ifn.registry.IfnBlocks.*;

@net.neoforged.fml.common.EventBusSubscriber(modid="ifn")
@GameTestHolder("ifn")
@PrefixGameTestTemplate(false)
public final class LoomGameTests {
    private static final long[] ticks = new long[100], post = new long[100];
    private static long start, tail;
    private static int index;

    @net.neoforged.bus.api.SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void begin(net.neoforged.neoforge.event.tick.ServerTickEvent.Pre event) {
        start = System.nanoTime();
    }

    @net.neoforged.bus.api.SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void beforeJobs(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        tail = System.nanoTime();
    }

    @net.neoforged.bus.api.SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void finish(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        long now = System.nanoTime();
        ticks[index] = now-start;
        post[index] = now-tail;
        index = (index+1)%ticks.length;
    }

    private static LoomMachine build(GameTestHelper test, BlockPos origin) throws IOException {
        var level = test.getLevel();
        for (int x=0; x<4; x++) for (int z=0; z<4; z++)
            level.setBlockAndUpdate(origin.offset(x,-1,z), FACTORY_FLOOR.get().defaultBlockState());
        var parts = List.of(FACTORY_ROUTER_L3, ENERGY_INPUT_HATCH_L6, ENERGY_OUTPUT_HATCH, FACTORY_DHCP,
                FACTORY_CASING, FACTORY_DRIVE, MEMORY_SLOT, FACTORY_CASING,
                FACTORY_CASING, FACTORY_CONTROLLER_PANEL, FACTORY_CONTROLLER_PANEL, FACTORY_CASING,
                FACTORY_CASING, FACTORY_CASING, FACTORY_CASING, FACTORY_CASING);
        var positions = FactoryPattern.parts(origin, 0);
        for (int i=0; i<parts.size(); i++) {
            var state = parts.get(i).get().defaultBlockState();
            if (i==5 || i==6) state = IOrientationStrategy.get(state).setFacing(state, Direction.SOUTH);
            level.setBlockAndUpdate(positions.get(i), state);
        }
        FactoryMultiblock.refresh(level, positions.get(9));
        var machine = LoomMachine.at((FactoryRouterBlockEntity)level.getBlockEntity(origin));
        test.assertTrue(machine.status().fault()==LoomFault.POWER, "Expected an unpowered factory");
        var power = machine.panel().power();
        power.receive((EnergyHatchBlockEntity)level.getBlockEntity(positions.get(1)), 100000, false);
        test.assertTrue(machine.status().fault()==LoomFault.NO_BOOT, "Missing A");
        var disk = IfnItems.FACTORY_DISK_16K.get().getDefaultInstance();
        var id = FactoryDiskItem.ensureId(disk);
        test.assertTrue(FactoryVolumes.format(FactoryVolumes.image(level.getServer(),id), ((FactoryDiskItem)disk.getItem()).capacity()), "Format A");
        machine.drive().getInternalInventory().setItemDirect(0, disk);
        test.assertTrue(machine.status().fault()==LoomFault.RAM && machine.memory()==1024 && machine.memorySlot().ioPerTick()==0, "Board-only RAM");
        var card = IfnItems.MEMORY_CARD_1K.get().getDefaultInstance();
        machine.memorySlot().cardInventory().setItemDirect(0,card);
        test.assertTrue(machine.status().ready() && machine.memory()==2048 && machine.compute().total()==2, "Cold boot");
        machine.drive().getInternalInventory().setItemDirect(1,disk.copy());
        test.assertTrue(machine.status().fault()==LoomFault.DUPLICATE, "Duplicate A/B");
        machine.drive().getInternalInventory().setItemDirect(1,ItemStack.EMPTY);
        machine.drive().getInternalInventory().setItemDirect(0,ItemStack.EMPTY);
        test.assertTrue(machine.status().fault()==LoomFault.NO_BOOT, "Hot unplug A");
        machine.drive().getInternalInventory().setItemDirect(0,disk);
        test.assertTrue(machine.status().ready() && machine.memorySlot().ioPerTick()==1, "Remount A");
        return machine;
    }

    private static void verifyRecovery(GameTestHelper test, LoomMachine m, UUID owner) throws IOException {
        var registry = test.getLevel().registryAccess();
        var hw = m.router().hardware();
        var one = hw.openShell(m);
        var two = hw.openShell(m);
        var reserve = new LoomBuiltins.Call("vm.alloc", List.of("buf", "800"));
        one.execute(reserve,test.getLevel(),m.memory()-m.usedMemory());
        test.assertTrue(m.usedMemory()==1440, "Shell reservation");
        try {
            two.execute(reserve,test.getLevel(),m.memory()-m.usedMemory());
            test.fail("Shell allocation overcommitted");
        } catch (IOException expected) { test.assertTrue("ENOMEM".equals(expected.getMessage()),"RAM check"); }
        hw.closeShell(one);
        hw.closeShell(two);
        test.assertTrue(m.usedMemory()==640, "Closed shell released RAM");
        var boot = m.status().disk();
        String source = """
                import "std/pattern_provider" as pp
                fn run(o: pp.Order) -> Int { return 1 }
                step publish {
                    pp.requires(run, "minecraft:stone", 3)
                    pp.provide("minecraft:glass", false, run)
                }
                """;
        var module = LoomScriptModule.build("/test.ls",source,m.panel().machine(),boot,boot,UUID.randomUUID(),owner,ItemStack.EMPTY,registry);
        var order = new LoomOrder(UUID.randomUUID(),module,module.entries().getFirst(),test.getLevel().dimension().location().toString(),m.router().getBlockPos());
        order.input.putAll(order.entry.pattern().materials());
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.put("job",order.save(registry));
        var provider = m.router().loom();
        provider.load(tag,registry);
        m.memorySlot().cardInventory().setItemDirect(0,ItemStack.EMPTY);
        provider.tick();
        var saved = provider.save(registry);
        var paused = LoomOrder.load(saved.getCompound("job"),registry);
        test.assertTrue(paused.detail.equals("WAIT_HARDWARE IFN-1101") && paused.input.equals(order.input) && paused.pc==0,"Order buffer on card loss");
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(test.getLevel());
        player.setPos(m.router().getBlockPos().getCenter());
        var shell = new com.covalent.ifn.menu.FactoryLoomShellMenu(com.covalent.ifn.menu.FactoryLoomShellMenu.TYPE,1,player.getInventory(),m.router());
        test.assertTrue(shell.restricted() && shell.output.contains("IFN-1101") && shell.output.contains("reboot") && !shell.commands().contains("run"),"Maintenance prompt " + shell.output);
        provider.load(saved,registry);
        m.memorySlot().cardInventory().setItemDirect(0,IfnItems.MEMORY_CARD_1K.get().getDefaultInstance());
        var power = m.panel().power();
        var energy = new net.minecraft.nbt.CompoundTag();
        power.save(energy);
        power.load(new net.minecraft.nbt.CompoundTag());
        provider.tick();
        test.assertTrue(provider.status().contains("WAIT_HARDWARE IFN-1001") && m.compute().total()==0,"Power outage");
        power.load(energy);
        provider.tick();
        var resumed = LoomOrder.load(provider.save(registry).getCompound("job"),registry);
        test.assertTrue(m.status().ready() && resumed.detail.equals("WAIT_NETWORK") && resumed.input.equals(order.input) && resumed.id.equals(order.id),"Restored order");
    }

    private static void sample(GameTestHelper test, String phase) {
        var times = ticks.clone();
        var jobs = post.clone();
        Arrays.sort(jobs);
        Arrays.sort(times);
        test.assertTrue(times[0]>0, "Incomplete tick samples");
        System.out.printf(Locale.ROOT, "IFN_BENCH %s ticks=%d median=%.3f p95=%.3f max=%.3f post_p95=%.3f ms%n", phase,
                times.length, times[times.length/2]/1e6, times[times.length*95/100-1]/1e6, times[times.length-1]/1e6, jobs[jobs.length*95/100-1]/1e6);
    }

    @GameTest(template="loom_lab", timeoutTicks=800)
    public static void factories(GameTestHelper test) {
        var machines = new ArrayList<LoomMachine>();
        var player = UUID.randomUUID();
        test.runAtTickTime(150, () -> {
            sample(test,"empty");
            try {
                for (int i=0; i<64; i++) machines.add(build(test,test.absolutePos(new BlockPos(1+i%8*6,2,1+i/8*6))));
            } catch (IOException ex) { throw new IllegalStateException(ex); }
        });
        test.runAtTickTime(300, () -> {
            sample(test,"64-idle");
            try {
                for (var m : machines) for (int j=0; j<2; j++)
                    ScriptJobs.start(m, "/load.ls", "let x=0; while(true) { x=(x+1)%10000; print x; }", player, false);
            } catch (IOException ex) { throw new IllegalStateException(ex); }
        });
        test.runAtTickTime(470, () -> {
            sample(test,"64-active-128-jobs");
            for (var m : machines) {
                test.assertTrue(ScriptJobs.reservedBytes(m)>0 && m.compute().total()==2,"Active jobs");
                try {
                    var log = ScriptJobs.status(m,"",false,player,true);
                    test.assertTrue(log.lines().count()==2 && log.lines().allMatch(s -> s.matches(".*load[.]ls [0-9]+")),"Starved worker " + log);
                } catch (IOException ex) { throw new IllegalStateException(ex); }
                m.memorySlot().cardInventory().setItemDirect(0,ItemStack.EMPTY);
            }
        });
        test.runAtTickTime(480, () -> {
            for (var m : machines) {
                test.assertTrue(ScriptJobs.reservedBytes(m)==0 && m.status().fault()==LoomFault.RAM,"Jobs released on card removal");
                m.memorySlot().cardInventory().setItemDirect(0,IfnItems.MEMORY_CARD_1K.get().getDefaultInstance());
                test.assertTrue(m.status().ready(),"Hot recovery");
            }
            try {
                for (var m : machines) for (int j=0; j<2; j++)
                    ScriptJobs.start(m,"/wait.ls","print 1; wait(false, 72000);",player,false);
            } catch (IOException ex) { throw new IllegalStateException(ex); }
        });
        test.runAtTickTime(650, () -> {
            sample(test,"64-wait-128-jobs");
            for (var m : machines) {
                test.assertTrue(ScriptJobs.reservedBytes(m)>0, "Wait did not block");
                ScriptJobs.reset(m);
            }
            try { verifyRecovery(test,machines.getFirst(),player); }
            catch (IOException ex) { throw new IllegalStateException(ex); }
            System.out.println("IFN_HARDWARE_OK");
            test.succeed();
        });
    }
}
