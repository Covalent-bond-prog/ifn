package com.covalent.ifn.loom;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.covalent.ifn.builder.WorkshopBuilder;
import com.covalent.ifn.builder.WorkshopPlan;
import com.covalent.ifn.display.DisplayHub;
import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.menu.FactoryLoomShellMenu;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.workshop.WorkshopController;
import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;

import static com.covalent.ifn.registry.IfnBlocks.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

final class BuilderChecks {
    static void run(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var host = LoomGameFactory.shellHost(test);
        var root = host.router().getBlockPos();
        var player = FakePlayerFactory.getMinecraft(level);
        var password = UUID.randomUUID().toString();
        LoomLogin.set(host, player, password);
        var drive = (DriveBlockEntity) level.getBlockEntity(root.north());
        drive.getInternalInventory().setItemDirect(0, AEItems.ITEM_CELL_256K.stack());
        for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++)
            level.setBlock(root.offset(x, -1, z), FACTORY_FLOOR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        var manual = unit(level, root.offset(9, 0, 3));
        var automatic = unit(level, root.offset(20, 0, 3));
        var network = WorkshopPlan.create("network", manual.getBlockPos(), Direction.NORTH);
        var assembly = WorkshopPlan.create("assembly", automatic.getBlockPos(), Direction.NORTH);
        var bin = manual.getBlockPos().east();
        level.setBlockAndUpdate(bin, Blocks.BARREL.defaultBlockState());
        var supplies = (Container) level.getBlockEntity(bin);
        var tile = WORKSHOP_FLOOR.get().asItem();
        supplies.setItem(0, new ItemStack(tile, 16));
        var hopperPos = manual.getBlockPos().above();
        level.setBlockAndUpdate(hopperPos, Blocks.HOPPER.defaultBlockState());
        var hopper = (Container) level.getBlockEntity(hopperPos);
        hopper.setItem(0, new ItemStack(tile, 32));
        var door = network.steps().stream().filter(WorkshopPlan.Step::door).findFirst().orElseThrow();
        var rack = network.steps().stream().filter(step -> step.state().is(RACK.get())).findFirst().orElseThrow();
        level.setBlockAndUpdate(rack.pos(), rack.state());
        var original = level.getBlockEntity(rack.pos());
        FactoryMultiblock.refresh(level, host.panel().getBlockPos());
        inspectPlans(test, manual.getBlockPos());

        test.runAtTickTime(120, () -> {
            var guest = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "IFNVisitor"));
            guest.setPos(manual.getBlockPos().getCenter());
            manual.interact(guest, true);
            manual.interact(guest, false);
            test.assertTrue(!manual.running() && manual.blueprint().equals("network"), "Visitor changed the plan");
            var ip = address(test, host, manual);
            var other = address(test, host, automatic);
            test.assertTrue(!ip.equals(other), "Duplicate construction unit leases");
            checkAlpha(test, manual);
            checkAlpha(test, automatic);
            for (var name : WorkshopPlan.names()) {
                var bill = WorkshopPlan.materials(name);
                bill.forEach((item, count) -> stockAlpha(test, manual, item, count));
                bill.forEach((item, count) -> {
                    int max = item.getDefaultMaxStackSize();
                    for (int n = count; n > 0; n -= max) test.assertTrue(
                            manual.extractAlpha(item, max, false).getCount() == Math.min(max, n), "Alpha capacity " + name);
                    test.assertTrue(manual.stock(item) == 0, "Could not empty " + name + " inventory");
                });
            }
            stockAlpha(test, manual, tile, 1);
            stockAlpha(test, automatic, tile, 5);
            shell(test, host, player, manual, automatic, ip, other, password);
        });

        test.runAtTickTime(200, () -> {

            level.setBlockAndUpdate(door.upper(), Blocks.STONE.defaultBlockState());
            player.setPos(manual.getBlockPos().getCenter());
            manual.interact(player, false);
        });
        test.runAtTickTime(230, () -> {
            test.assertTrue(!manual.running() && manual.status().equals("blocked") && manual.stock(tile) == 1
                    && level.getBlockState(door.upper()).is(Blocks.STONE)
                    && level.getBlockState(network.steps().getFirst().pos()).is(FACTORY_FLOOR.get()),
                    "Preflight must preserve the obstruction and materials " + manual.status());
            level.removeBlock(door.upper(), false);
            cancelPlacement(test, manual, player, network.steps().getFirst().pos());
            test.assertTrue(host.mainGrid().getStorageService().getInventory().insert(AEItemKey.of(tile), 7,
                    Actionable.MODULATE, IActionSource.ofMachine(host.router())) == 7, "Seed alternative ME supply");
        });
        test.runAtTickTime(260, () -> {
            test.assertTrue(manual.running() && manual.status().equals("materials") && manual.progress() == 0,
                    "Manual construction must wait for alpha " + describe(manual));
            test.assertTrue(supplies.countItem(tile) == 16 && host.mainGrid().getStorageService().getInventory()
                    .extract(AEItemKey.of(tile), 8, Actionable.MODULATE, IActionSource.ofMachine(host.router())) == 7,
                    "Manual mode used a barrel or ME inventory");
            test.assertTrue(hopper.countItem(tile) == 32 && manual.stock(tile) == 0, "Hopper fed a script-only port");
            var needed = materials(network);
            needed.merge(RACK.get().asItem(), -1, Integer::sum);
            needed.forEach((item, count) -> stockAlpha(test, manual, item, count));
        });
        test.runAtTickTime(410, () -> {
            checkFinished(test, host, manual, network);
            test.assertTrue(level.getBlockEntity(rack.pos()) == original, "Already-installed rack was replaced");
            for (var item : materials(network).keySet()) test.assertTrue(manual.stock(item) == 0, "Unused alpha input " + item);
            test.assertTrue(manual.stock(FACTORY_FLOOR.get().asItem()) == 64 && supplies.countItem(tile) == 16
                    && supplies.countItem(FACTORY_FLOOR.get().asItem()) == 0, "Floor refunds must stay in alpha");
            level.removeBlock(automatic.getBlockPos().west(), false);
            host.panel().invalidateBus();
            test.assertTrue(!automatic.online(host) && host.panel().bus().memberAt(automatic.getBlockPos()) == null,
                    "A disconnected construction unit must lose its factory route");
            level.setBlockAndUpdate(automatic.getBlockPos().west(), FACTORY_CABLE.get().defaultBlockState());
            host.panel().invalidateBus();
        });
        test.runAtTickTime(450, () -> runAlphaScript(test, host, player, manual));
        test.runAtTickTime(470, () -> {
            address(test, host, automatic);
            player.setPos(automatic.getBlockPos().getCenter());
            automatic.interact(player, true);
            test.assertTrue(automatic.blueprint().equals("assembly") && automatic.automatic(), "Selected assembly plan");
            test.assertTrue(host.mainGrid() != null, "Missing upstream ME grid");
            test.assertTrue(automatic.insertAlpha(new ItemStack(tile), false).getCount() == 1
                    && automatic.stock(tile) == 5, "Automatic mode accepted alpha input");
            automatic.interact(player, false);
        });
        test.runAtTickTime(485, () -> {
            test.assertTrue(automatic.running() && automatic.status().equals("materials") && automatic.progress() == 0
                    && automatic.stock(tile) == 5, "ME mode consumed buffered tiles " + describe(automatic));
            var storage = host.mainGrid().getStorageService().getInventory();
            materials(assembly).forEach((item, count) -> test.assertTrue(
                    storage.insert(AEItemKey.of(item), count, Actionable.MODULATE, IActionSource.ofMachine(host.router())) == count,
                    "Stock assembly input " + item));
        });
        var wall = assembly.steps().stream().filter(s -> s.state().is(SHIELDED_WALL.get())).findFirst().orElseThrow();
        test.runAtTickTime(590, () -> {
            test.assertTrue(automatic.running() && automatic.progress() > assembly.steps().indexOf(wall)
                    && automatic.progress() < automatic.total(), "Construction should span multiple ticks " + describe(automatic));
            test.assertTrue(level.getBlockState(wall.pos()).is(SHIELDED_WALL.get()), "Early assembly wall missing");
            int current = automatic.progress();
            test.runAfterDelay(10, () -> test.assertTrue(automatic.progress() - current == 20,
                    "Assembly builder should advance by two steps per tick " + describe(automatic)));
            level.removeBlock(wall.pos(), false);
            var storage = host.mainGrid().getStorageService().getInventory();
            test.assertTrue(storage.insert(AEItemKey.of(SHIELDED_WALL.get().asItem()), 1, Actionable.MODULATE,
                    IActionSource.ofMachine(host.router())) == 1, "Stock one spare wall");
        });
        test.runAtTickTime(900, () -> {
            test.assertTrue(!automatic.running() && automatic.status().equals("incomplete")
                    && automatic.progress() == assembly.steps().indexOf(wall) && level.isEmptyBlock(wall.pos()),
                    "Final check must stop at the gap " + describe(automatic));
            var storage = host.mainGrid().getStorageService().getInventory();
            test.assertTrue(storage.extract(AEItemKey.of(SHIELDED_WALL.get().asItem()), 2, Actionable.SIMULATE,
                    IActionSource.ofMachine(host.router())) == 1, "Verification used the spare block");
            automatic.interact(player, false);
        });
        test.runAtTickTime(1260, () -> {
            checkFinished(test, host, automatic, assembly);
            test.assertTrue(automatic.stock(tile) == 5 && automatic.stock(FACTORY_FLOOR.get().asItem()) == 0,
                    "Automatic construction mixed ME and alpha inventories");
            var storage = host.mainGrid().getStorageService().getInventory();
            materials(assembly).forEach((item, count) -> test.assertTrue(
                    storage.extract(AEItemKey.of(item), 1, Actionable.SIMULATE, IActionSource.ofMachine(host.router())) == 0,
                    "Unused ME material " + item));
            test.assertTrue(storage.extract(AEItemKey.of(FACTORY_FLOOR.get().asItem()), 129, Actionable.SIMULATE,
                    IActionSource.ofMachine(host.router())) == 128, "Return all displaced assembly tiles to ME");
            var controller = controller(test, network);
            for (int i = 0; i < 2; i++) controller.getInternalInventory().setItemDirect(i, new ItemStack(IfnItems.RANGE_CARD.get()));
            for (int x = 0; x < 80; x++) for (int z = 0; z < 80; z++)
                if (x >= 32 || z >= 32) level.setBlock(root.offset(x, -1, z), FACTORY_FLOOR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            LoomGameFactory.supplyPower(host);
            var equipment = unit(level, root.offset(18, 0, 36));
            var craft = unit(level, root.offset(55, 0, 2));
            var process = unit(level, root.offset(55, 0, 38));
            FactoryMultiblock.refresh(level, host.panel().getBlockPos());
            buildHalls(test, host, player, craft, process, equipment);
        });
    }

    private static void checkAlpha(GameTestHelper test, WorkshopBuilder unit) {
        var level = test.getLevel();
        var pos = unit.getBlockPos();
        for (var side : Direction.values()) test.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side) == null,
                "Physical item handler exposed on " + side);
        test.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) == null, "Unsided item handler exposed");
        var tile = WORKSHOP_FLOOR.get().asItem();
        var named = new ItemStack(tile);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("reserved"));
        test.assertTrue(unit.insertAlpha(new ItemStack(Blocks.STONE), false).is(Blocks.STONE.asItem())
                && ItemStack.matches(unit.insertAlpha(named.copy(), false), named) && unit.stock(tile) == 0,
                "Alpha must reject foreign items and customized blocks");
        test.assertTrue(unit.insertAlpha(new ItemStack(tile), true).isEmpty() && unit.stock(tile) == 0,
                "Alpha simulation mutated stock");
    }

    private static void stockAlpha(GameTestHelper test, WorkshopBuilder unit, Item item, int count) {
        int before = unit.stock(item);
        int max = item.getDefaultMaxStackSize();
        for (int n = count; n > 0; n -= max) test.assertTrue(
                unit.insertAlpha(new ItemStack(item, Math.min(max, n)), false).isEmpty(), "Alpha refused " + item);
        test.assertTrue(unit.stock(item) == before + count, "Wrong alpha count for " + item);
    }

    private static void runAlphaScript(GameTestHelper test, LoomMachine host, ServerPlayer player, WorkshopBuilder unit) {
        var rack = RACK.get().asItem();
        test.assertTrue(host.mainGrid().getStorageService().getInventory().insert(AEItemKey.of(rack), 3,
                Actionable.MODULATE, IActionSource.ofMachine(host.router())) == 3, "Stock K0 transfer");
        try {
            var path = "/home/builder.ls";
            host.mount("/").volume().save(path, """
                    import "std/sequence" as sq;
                    const m = bind("ip:%s").one();
                    if (sq.faces(m) != 1 || sq.physical(m, "north") != 0) { return 1; }
                    sq.put(m, "alpha", "ifn:rack", 3);
                    sq.take(m, "alpha", "ifn:rack", 2);
                    return 42;
                    """.formatted(address(test, host, unit)));
            var owner = player.getUUID();
            int pid = host.router().kernel().submit(host, path, null, owner, () -> false);
            test.runAfterDelay(780, () -> {
                try {
                    String result = ScriptJobs.status(host, Integer.toString(pid), false, owner, true);
                    long remaining = host.mainGrid().getStorageService().getInventory().extract(AEItemKey.of(rack), 4,
                            Actionable.MODULATE, IActionSource.ofMachine(host.router()));
                    test.assertTrue(result.contains("DONE K0 exit=42") && unit.stock(rack) == 1 && remaining == 2,
                            "K0 alpha transfer " + result + " alpha=" + unit.stock(rack) + " ME=" + remaining);
                } catch (IOException e) { throw new IllegalStateException(e); }
            });
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    private static void cancelPlacement(GameTestHelper test, WorkshopBuilder unit, ServerPlayer player, BlockPos floor) {
        var level = test.getLevel();
        var tile = WORKSHOP_FLOOR.get().asItem();
        java.util.function.Consumer<BlockEvent.EntityPlaceEvent> cancel = event -> {
            if (event.getLevel() != level || !event.getPos().equals(floor)) return;

            stockAlpha(test, unit, tile, 4096);
            event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, cancel);
        unit.interact(player, false);
        test.runAfterDelay(9, () -> {
            NeoForge.EVENT_BUS.unregister(cancel);
            test.assertTrue(!unit.running() && unit.status().equals("returning") && unit.progress() == 0
                    && level.getBlockState(floor).is(FACTORY_FLOOR.get()), "Cancelled floor must roll back " + describe(unit));
            var saved = unit.saveWithoutMetadata(level.registryAccess());
            var copy = new WorkshopBuilder(unit.getBlockPos(), unit.getBlockState());
            copy.loadWithComponents(saved, level.registryAccess());
            var drops = new ArrayList<ItemStack>();
            copy.addAdditionalDrops(level, unit.getBlockPos(), drops);
            test.assertTrue(!copy.running() && copy.status().equals("returning") && copy.stock(tile) == 4096
                    && drops.stream().allMatch(stack -> stack.is(tile) && stack.getCount() <= stack.getMaxStackSize())
                    && drops.stream().mapToInt(ItemStack::getCount).sum() == 4097,
                    "Dismantling a reloaded unit must return alpha and its pending refund exactly once");
            copy.clearContent();
            drops.clear();
            copy.addAdditionalDrops(level, unit.getBlockPos(), drops);
            test.assertTrue(drops.isEmpty() && copy.stock(tile) == 0, "Cleared buffer paid twice");
            test.assertTrue(unit.insertAlpha(new ItemStack(tile), false).getCount() == 1
                    && unit.extractAlpha(tile, 1, true).getCount() == 1 && unit.stock(tile) == 4096,
                    "Alpha full or simulated take mutated stock");
            test.assertTrue(unit.extractAlpha(tile, 1, false).getCount() == 1 && unit.stock(tile) == 4095,
                    "Open one slot for the pending refund");
        });
        test.runAfterDelay(22, () -> {
            test.assertTrue(!unit.running() && unit.status().equals("permission") && unit.progress() == 0
                    && unit.stock(tile) == 4096, "Return one tile without restarting a denied job " + describe(unit));
            for (int i = 0; i < 64; i++) test.assertTrue(unit.extractAlpha(tile, 64, false).getCount() == 64, "Drain alpha");
            test.assertTrue(unit.stock(tile) == 0 && unit.extractAlpha(tile, 1, false).isEmpty(), "Alpha overpayment");
            unit.interact(player, false);
        });
    }

    private static void buildHalls(GameTestHelper test, LoomMachine host, ServerPlayer player,
                                   WorkshopBuilder craft, WorkshopBuilder process, WorkshopBuilder equipment) {
        var level = test.getLevel();
        var crafting = WorkshopPlan.create("craft", craft.getBlockPos(), Direction.NORTH);
        var processing = WorkshopPlan.create("process", process.getBlockPos(), Direction.NORTH);
        var racks = WorkshopPlan.create("equipment", equipment.getBlockPos(), Direction.NORTH);
        var inputs = materials(crafting);
        materials(racks).forEach((item, count) -> inputs.merge(item, count, Integer::sum));
        materials(processing).forEach((item, count) -> inputs.merge(item, count, Integer::sum));
        test.runAtTickTime(1390, () -> {
            test.assertTrue(!address(test, host, craft).equals(address(test, host, process)), "Duplicate hall unit leases");
            var storage = host.mainGrid().getStorageService().getInventory();
            inputs.forEach((item, count) -> test.assertTrue(storage.insert(AEItemKey.of(item), count,
                    Actionable.MODULATE, IActionSource.ofMachine(host.router())) == count, "Stock hall input " + item));
            startHall(test, player, equipment, racks);
            startHall(test, player, craft, crafting);
            startHall(test, player, process, processing);
        });
        test.runAtTickTime(1750, () -> {
            LoomGameFactory.supplyPower(host);
            for (var unit : List.of(craft, process, equipment)) test.assertTrue(unit.running() && unit.progress() > 0
                    && unit.progress() < unit.total(), "Expected concurrent work " + describe(unit));
            int paused = craft.progress(), active = process.progress();
            var cable = craft.getBlockPos().west();
            level.removeBlock(cable, false);
            host.panel().invalidateBus();
            test.runAfterDelay(40, () -> {
                test.assertTrue(craft.running() && craft.status().equals("offline") && craft.progress() == paused,
                        "Disconnected unit must suspend " + describe(craft));
                test.assertTrue(process.progress() - active == 160,
                        "Processing builder should advance by four steps per tick " + describe(process));
                level.setBlockAndUpdate(cable, FACTORY_CABLE.get().defaultBlockState());
                host.panel().invalidateBus();
            });
            test.runAfterDelay(160, () -> test.assertTrue(craft.online(host) && craft.progress() > paused,
                    "Reconnected unit did not resume " + describe(craft)));
        });
        test.runAtTickTime(2750, () -> LoomGameFactory.supplyPower(host));
        test.runAtTickTime(3750, () -> LoomGameFactory.supplyPower(host));
        test.runAtTickTime(4550, () -> LoomGameFactory.supplyPower(host));
        test.runAtTickTime(5150, () -> {
            checkFinished(test, host, equipment, racks);
            checkFinished(test, host, craft, crafting);
            checkFinished(test, host, process, processing);
            for (var plan : List.of(crafting, processing)) {
                var hall = controller(test, plan);
                test.assertTrue(host.panel().shape().layout().at(hall.getBlockPos()).height() == 30,
                        "Invalid simulated hall " + plan.name());
            }
            var storage = host.mainGrid().getStorageService().getInventory();
            for (var item : inputs.keySet()) test.assertTrue(storage.extract(AEItemKey.of(item), 1,
                    Actionable.SIMULATE, IActionSource.ofMachine(host.router())) == 0, "Unused hall material " + item);
            int recovered = 128 + 2 * 32 * 32 + 36 * 36;
            test.assertTrue(storage.extract(AEItemKey.of(FACTORY_FLOOR.get().asItem()), recovered + 1,
                    Actionable.SIMULATE, IActionSource.ofMachine(host.router())) == recovered, "Return all hall tiles to ME");
            var ports = new ArrayList<BlockPos>();
            for (var plan : List.of(crafting, processing)) {
                var port = plan.steps().stream().filter(s -> s.state().is(DISPLAY_HUB.get())).findFirst().orElseThrow().pos();
                var acceptor = port.south().west();
                test.assertTrue(level.getBlockState(acceptor).is(AEBlocks.ENERGY_ACCEPTOR.block())
                        && level.isEmptyBlock(acceptor.above()), "Missing accessible display power input " + plan.name());
                LoomGameFactory.battery(level,acceptor.above());
                ports.add(port);
            }
            test.runAfterDelay(150, () -> {
                for (var port : ports) {
                    var hub = (DisplayHub) level.getBlockEntity(port);
                    var member = host.panel().bus().memberAt(port);
                    test.assertTrue(hub.online() && hub.input() == 1 && hub.width() == 14 && hub.height() == 7
                            && hub.granted() == 197 && hub.factoryChannels() == 197 && member != null
                            && member.channels() == 197 && !member.needsAddress(),
                            "Hall display " + port + " " + hub.granted() + "/" + hub.factoryChannels()
                                    + " online=" + hub.online() + " powered=" + hub.getMainNode().isPowered() + " " + member);
                }
                System.out.println("IFN_BUILDER_OK plans=" + WorkshopPlan.names().size() + " facings=4 network=alpha assembly=ME craft=ME process=ME"
                        + " equipment=ME concurrent=3 resume=ok permissions=ok IP=ok channels=1 shell=ok refund=ok verify=ok"
                        + " LS=alpha physicalPorts=0 hopper=blocked displays=2x197/197 recovered=" + recovered);
                test.succeed();
            });
        });
    }

    private static void startHall(GameTestHelper test, ServerPlayer player, WorkshopBuilder unit, WorkshopPlan plan) {
        player.setPos(unit.getBlockPos().getCenter());
        unit.setAutomatic(true);
        for (int i = 0; i < WorkshopPlan.names().indexOf(plan.name()); i++) unit.interact(player, true);
        test.assertTrue(unit.blueprint().equals(plan.name()) && unit.automatic(), "Select hall plan " + describe(unit));
        unit.interact(player, false);
        test.assertTrue(unit.running(), "Start hall " + describe(unit));
    }

    private static String describe(WorkshopBuilder unit) {
        return unit.blueprint() + " " + unit.status() + " " + unit.progress() + "/" + unit.total() + " at " + unit.target();
    }

    private static WorkshopBuilder unit(Level level, BlockPos pos) {
        level.setBlockAndUpdate(pos, WORKSHOP_BUILDER.get().defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH));
        level.setBlockAndUpdate(pos.west(), FACTORY_CABLE.get().defaultBlockState());
        LoomGameFactory.battery(level,pos.west(2));
        return (WorkshopBuilder) level.getBlockEntity(pos);
    }

    private static String address(GameTestHelper test, LoomMachine host, WorkshopBuilder unit) {
        var bus = host.panel().bus();
        var member = bus.memberAt(unit.getBlockPos());
        test.assertTrue(member != null && member.needsAddress() && member.channels() == 1
                && bus.locallyAddressable(member) && unit.online(host), "Builder admission " + member + " " + unit.status());
        return DeviceAddress.text(member.address());
    }

    private static void shell(GameTestHelper test, LoomMachine host, ServerPlayer player, WorkshopBuilder manual,
                              WorkshopBuilder automatic, String ip, String other, String password) {
        player.setPos(host.router().getBlockPos().getCenter());
        var menu = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 42, player.getInventory(), host.router());
        var json = new Gson();
        var invalid = UUID.randomUUID().toString();
        java.util.function.Consumer<String> send = line -> {
            menu.receiveClientAction("line", json.toJson(line));
            menu.broadcastChanges();
            for (var value : List.of(menu.output, menu.lastCommand))
                test.assertTrue(!value.contains(password) && !value.contains(invalid), "Sensitive shell value echoed");
        };
        test.runAfterDelay(30, () -> {
            send.accept("io/materials " + ip);
            test.assertTrue(menu.output.contains("1 / 64  ifn:workshop_floor"), "Blueprint and alpha stock listing");
        });
        send.accept("io/auto -u root -p " + invalid + " " + ip + " true");
        test.assertTrue(!manual.automatic(), "Invalid authentication accepted");
        test.runAfterDelay(2, () -> {
            send.accept("io/auto -u root -p " + password + " " + ip + " true");
            test.assertTrue(!manual.automatic(), "Failed authentication must throttle immediate retries");
        });
        test.runAfterDelay(12, () -> {
            send.accept("io/auto -u root -p " + ip + " ture");
            test.assertTrue(menu.passwordPrompt, "Expected a cancellable prompt");
            menu.receiveClientAction("cancelPassword", "");
            menu.broadcastChanges();
            test.assertTrue(!menu.passwordPrompt && !manual.automatic() && !automatic.automatic(),
                    "Cancelled password entry changed the material source");
        });
        test.runAfterDelay(45, () -> {
            send.accept("io/auto -u root -p " + ip + " ture");
            test.assertTrue(menu.passwordPrompt && !manual.automatic(), "Hidden input required");
        });
        test.runAfterDelay(47, () -> {
            send.accept(password);
            test.assertTrue(!menu.passwordPrompt && manual.automatic() && !automatic.automatic(), "Enable only requested unit");
        });
        test.runAfterDelay(49, () -> {
            send.accept("io/auto -u root -p " + password + " " + ip + " f");
            test.assertTrue(!manual.automatic(), "Disable material sourcing from ME");
        });
        test.runAfterDelay(51, () -> {
            send.accept("io/auto -u root -p " + password + " " + other + " true");
            test.assertTrue(automatic.automatic() && !manual.automatic(), "Select independent ME material source");
            menu.removed(player);
            try {
                var page = ShellPageStore.read(ShellPageStore.local(host, player.getUUID()));
                test.assertTrue(!page.isEmpty() && !page.toString().contains(password) && !page.toString().contains(invalid),
                        "Sensitive data persisted in local shell history");
            } catch (IOException e) { throw new IllegalStateException(e); }
        });
    }

    private static Map<Item, Integer> materials(WorkshopPlan plan) {
        var counts = new LinkedHashMap<Item, Integer>();
        for (var step : plan.steps()) counts.merge(step.state().getBlock().asItem(), 1, Integer::sum);
        return counts;
    }

    private static WorkshopController controller(GameTestHelper test, WorkshopPlan plan) {
        var step = plan.steps().stream().filter(s -> s.state().is(WorkshopPlan.controller(plan.name()))).findFirst().orElseThrow();
        return (WorkshopController) test.getLevel().getBlockEntity(step.pos());
    }

    private static void checkFinished(GameTestHelper test, LoomMachine host, WorkshopBuilder builder, WorkshopPlan plan) {
        var level = test.getLevel();
        FactoryMultiblock.refresh(level, host.panel().getBlockPos());
        test.assertTrue(!builder.running() && builder.status().equals("complete") && builder.progress() == plan.steps().size(),
                "Incomplete " + describe(builder));
        for (var step : plan.steps()) {
            var block = step.state().getBlock();
            if (!level.getBlockState(step.pos()).is(block)) test.fail("Missing " + block + " at " + step.pos() + " " + builder.status());
            if (step.door()) test.assertTrue(level.getBlockState(step.upper()).equals(step.upperState()), "Missing door upper half");
        }
        test.assertTrue(controller(test, plan).panel() == host.panel(), "Workshop not admitted " + plan.name());
    }

    private static void inspectPlans(GameTestHelper test, BlockPos unit) {
        for (var name : WorkshopPlan.names()) for (var front : Direction.Plane.HORIZONTAL) {
            var plan = WorkshopPlan.create(name, unit, front);
            var occupied = new HashSet<BlockPos>();
            var columns = new HashSet<BlockPos>();
            for (var s:plan.steps()) if (s.state().is(COMPUTE_COLUMN.get())) columns.add(s.pos());
            int y = unit.getY() - 1;
            for (var step : plan.steps()) {
                var p = step.pos();
                if (p.getY() < y || !occupied.add(p) || step.door() && !occupied.add(step.upper()))
                    test.fail("Overlapping or out-of-order step " + p + " " + name);
                y = p.getY();
                if (step.door()) test.assertTrue(step.state().getValue(HORIZONTAL_FACING) == front, "Rotated door");
                if (step.state().is(COMPUTE_COLUMN.get())) test.assertTrue(step.state().getValue(UP) == columns.contains(p.above())
                        && step.state().getValue(DOWN) == columns.contains(p.below()), "Column joints");
            }
            var items = materials(plan);
            test.assertTrue(!items.containsKey(Items.AIR) && items.getOrDefault(WorkshopPlan.controller(name).asItem(), 0) == 1
                    && items.equals(WorkshopPlan.materials(name)), "Incorrect material list " + name + " " + front);
            if (front == Direction.NORTH)
                System.out.println("IFN_BUILDER_PLAN " + name + " steps=" + plan.steps().size() + " materials=" + items.size());
            if (name.equals("petrochemical") || name.equals("pandora"))
                inspectIndustrial(test, plan, unit, front, occupied, items);
            test.assertTrue(items.get(WORKSHOP_FLOOR.get().asItem()) == plan.width() * plan.depth() + (name.equals("equipment")
                    ? plan.steps().stream().filter(s->s.pos().getY()>unit.getY() && s.state().is(WORKSHOP_FLOOR.get())).count():0)
                    && occupied.contains(unit.relative(front.getOpposite())) && !occupied.contains(unit)
                    && plan.maxCorner().getY() - plan.minCorner().getY() + 1 == plan.height(), "Blueprint bounds " + name);
            if (plan.height() == 32) test.assertTrue(items.get(COMPUTE_COLUMN.get().asItem()) == 120
                    && items.get(DISPLAY_PANEL.get().asItem()) == 98 && items.get(DISPLAY_HUB.get().asItem()) == 1
                    && items.get(PROJECTOR_FRAME.get().asItem()) == 8 && items.get(PROJECTOR.get().asItem()) == 1,
                    "Hall equipment " + name);
        }
    }

    private static void inspectIndustrial(GameTestHelper test, WorkshopPlan plan, BlockPos unit, Direction front,
                                          HashSet<BlockPos> occupied, Map<Item, Integer> items) {
        boolean petro = plan.name().equals("petrochemical");
        var door = petro ? SEALED_DOOR.get() : SHIELDED_DOOR.get();
        test.assertTrue(plan.width() == (petro ? 24 : 26) && plan.depth() == (petro ? 32 : 26) && plan.height() == 16
                && items.getOrDefault(door.asItem(), 0) == 2 && items.getOrDefault(GLASS_DOOR.get().asItem(), 0) == 2
                && plan.steps().stream().filter(step -> step.pos().getY() == plan.maxCorner().getY()).count()
                == plan.width() * plan.depth(), "Industrial shell " + plan.name());

        var entry = unit.relative(front.getOpposite(), 3);
        for (int i=0; i<plan.width()/2-3; i++) {
            var pos = entry.relative(front.getClockWise(), i);
            test.assertTrue(!occupied.contains(pos) && !occupied.contains(pos.above()), "Blocked control passage " + pos);
        }
        if (petro) {
            test.assertTrue(items.containsKey(Blocks.OCHRE_FROGLIGHT.asItem()) && items.containsKey(Blocks.CYAN_STAINED_GLASS.asItem())
                    && items.containsKey(Blocks.WAXED_COPPER_GRATE.asItem()), "Missing refinery equipment");
        } else {
            test.assertTrue(items.getOrDefault(WORKSHOP_RAY_LIGHT.get().asItem(), 0) == 8, "Missing field emitters");
            for (var step : plan.steps()) if (step.state().is(WORKSHOP_RAY_LIGHT.get())) {
                var base = step.pos().atY(unit.getY());
                test.assertTrue(plan.steps().stream().anyMatch(s -> s.pos().equals(base) && s.state().is(Blocks.AMETHYST_BLOCK)),
                        "Missing beam collector " + base);
                for (int h=1; h<14; h++) test.assertTrue(!occupied.contains(base.above(h)), "Obstructed emitter " + base);
            }
        }
    }
}
