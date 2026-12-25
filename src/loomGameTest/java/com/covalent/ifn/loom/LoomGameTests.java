package com.covalent.ifn.loom;

import com.covalent.ifn.registry.IfnItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.io.IOException;
import java.util.*;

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

    private static void verifyRecovery(GameTestHelper test, LoomMachine m, UUID owner) throws IOException {
        var registry = test.getLevel().registryAccess();
        var drive = m.drive();
        var chunk = test.getLevel().getChunkAt(drive.getBlockPos());
        boolean unsaved = chunk.isUnsaved();
        try {
            chunk.setUnsaved(false);
            var first = drive.saveWithFullMetadata(registry);
            var second = drive.saveWithFullMetadata(registry);
            test.assertTrue(first.equals(second) && !chunk.isUnsaved(), "Saving an unchanged drive dirtied its chunk");
            System.out.println("IFN_DRIVE_SAVE_OK repeated=2 dirty=false");
        } finally {
            chunk.setUnsaved(unsaved);
        }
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

    @GameTest(template="loom_lab", batch="release_content", timeoutTicks=400)
    public static void releaseContent(GameTestHelper test) throws IOException {
        ReleaseContentChecks.run(test);
    }

    @GameTest(template="loom_lab", batch="network_dhcp", timeoutTicks=350)
    public static void changeDhcpPrefix(GameTestHelper test) {
        DhcpChecks.changePrefix(test);
    }

    @GameTest(template="loom_lab", batch="network_services", timeoutTicks=1200)
    public static void routedStorageAndLocalCrafting(GameTestHelper test) {
        RoutedServicesChecks.run(test, RoutedServicesChecks.Wiring.ROUTER_THEN_SWITCH);
    }

    @GameTest(template="loom_lab", batch="network_services", timeoutTicks=1200)
    public static void switchedUplinkAndLocalCrafting(GameTestHelper test) {
        RoutedServicesChecks.run(test, RoutedServicesChecks.Wiring.SWITCH_THEN_ROUTER);
    }

    @GameTest(template="loom_lab", batch="network_services", timeoutTicks=1200)
    public static void bridgedStorageAndLocalCrafting(GameTestHelper test) {
        RoutedServicesChecks.run(test, RoutedServicesChecks.Wiring.BRIDGE_THEN_SWITCH);
    }

    @GameTest(template="workshop_lab", batch="large_workshop", timeoutTicks=300)
    public static void largeWorkshop(GameTestHelper test) throws IOException {
        WorkshopChecks.large(test);
    }

    @GameTest(template="workshop_lab", batch="builder", timeoutTicks=5400)
    public static void builder(GameTestHelper test) throws IOException {
        BuilderChecks.run(test);
    }

    @GameTest(template="workshop_lab", batch="display", timeoutTicks=420)
    public static void displays(GameTestHelper test) throws IOException {
        DisplayChecks.run(test);
    }

    @GameTest(template="loom_lab", batch="workshop_doors", timeoutTicks=80)
    public static void workshopDoors(GameTestHelper test) {
        DoorChecks.run(test);
    }

    @GameTest(template="workshop_lab", batch="lightning_hall", timeoutTicks=400)
    public static void lightningHall(GameTestHelper test) throws IOException {
        LightningHallChecks.run(test);
    }

    @GameTest(template="workshop_lab", batch="industrial_halls", timeoutTicks=700)
    public static void industrialHalls(GameTestHelper test) throws IOException {
        IndustrialHallChecks.run(test);
    }

    @GameTest(template="loom_lab", batch="workshops", timeoutTicks=6300)
    public static void workshops(GameTestHelper test) throws IOException {
        WorkshopChecks.run(test);
    }

    @GameTest(template="loom_lab", batch="production_ae2", timeoutTicks=10300)
    public static void crafting(GameTestHelper test) throws IOException {
        ProductionChecks.crafting(test);
    }

    @GameTest(template="loom_lab", batch="production_industry", timeoutTicks=12000)
    public static void industry(GameTestHelper test) throws IOException {
        ProductionChecks.industry(test);
    }

    @GameTest(template="loom_lab", batch="production_services", timeoutTicks=4000)
    public static void services(GameTestHelper test) throws IOException {
        ProductionChecks.services(test);
    }

    @GameTest(template="loom_lab", batch="production_k0", timeoutTicks=6500)
    public static void production(GameTestHelper test) throws IOException {
        ProductionChecks.verify(test);
    }

    @GameTest(template="loom_lab", batch="process_arguments", timeoutTicks=8500)
    public static void processArguments(GameTestHelper test) throws IOException {
        ProductionChecks.arguments(test);
    }

    @GameTest(template="loom_lab", batch="script_files", timeoutTicks=8500)
    public static void scriptFiles(GameTestHelper test) throws IOException {
        ProductionChecks.scriptFiles(test);
    }

    @GameTest(template="loom_lab", batch="loom_utils", timeoutTicks=10000)
    public static void utilities(GameTestHelper test) throws IOException {
        new UtilsGameChecks(test);
    }

    @GameTest(template="loom_lab", batch="shell_scripts", timeoutTicks=10000)
    public static void shellScripts(GameTestHelper test) throws IOException {
        new ShellScriptChecks(test);
    }

    @GameTest(template="loom_lab", batch="shell_files", timeoutTicks=300)
    public static void shellFiles(GameTestHelper test) throws IOException {
        ShellFilesChecks.verify(test);
    }

    @GameTest(template="loom_lab", batch="editors", timeoutTicks=300)
    public static void editors(GameTestHelper test) throws IOException {
        EditorChecks.verify(test);
    }

    @GameTest(template="loom_lab", batch="mpm", timeoutTicks=500)
    public static void packages(GameTestHelper test) throws IOException {
        MpmChecks.verify(test);
    }

    @GameTest(template="loom_lab", timeoutTicks=1400)
    public static void factories(GameTestHelper test) {
        var machines = new ArrayList<LoomMachine>();
        var player = UUID.randomUUID();
        test.runAtTickTime(150, () -> {
            sample(test,"empty");
            try {
                for (int i=0; i<64; i++) machines.add(LoomGameFactory.build(test,test.absolutePos(new BlockPos(1+i%8*6,2,1+i/8*6))));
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
            try {
                for (var m : machines) {
                    m.mount("/").volume().save("/home/load.js", "console.log('LIVE'); while(true) { yield(); }");
                    for (int j=0; j<2; j++) m.router().kernel().submit(m,"/home/load.js",null,player,()->false);
                }
            } catch (IOException ex) { throw new IllegalStateException(ex); }
        });
        test.runAtTickTime(1100, () -> {
            sample(test,"64-K0-128-jobs");
            for (var m : machines) {
                try {
                    String log = ScriptJobs.status(m,"",false,player,true);
                    test.assertTrue(m.router().kernel().ready() && log.lines().count()==2
                            && log.lines().allMatch(s -> s.contains("K0 RUN") && s.endsWith("LIVE")),"K0 starvation " + log);
                } catch (IOException ex) { throw new IllegalStateException(ex); }
                ScriptJobs.reset(m);
            }
            try { verifyRecovery(test,machines.getFirst(),player); }
            catch (IOException ex) { throw new IllegalStateException(ex); }
            System.out.println("IFN_HARDWARE_OK");
            test.succeed();
        });
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid="ifn",bus=net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
    public static final class WorkshopTestAddon {
        @net.neoforged.bus.api.SubscribeEvent
        public static void registerWorkshops(com.covalent.ifn.api.workshop.RegisterWorkshopsEvent event) {
            WorkshopChecks.register(event);
        }
        @net.neoforged.bus.api.SubscribeEvent
        public static void registerNetworks(com.covalent.ifn.api.network.RegisterNetworksEvent event) {
            WorkshopChecks.register(event);
        }
    }
}
