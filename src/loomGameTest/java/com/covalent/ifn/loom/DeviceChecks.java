package com.covalent.ifn.loom;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;

final class DeviceChecks {
    private DeviceChecks() {}

    static void verify(GameTestHelper test) throws IOException {
        var registry = MpmRegistry.current();
        boolean routers = ModList.get().isLoaded("modularrouters");
        boolean neural = ModList.get().isLoaded("hostilenetworks");
        test.assertTrue(registry.index().contains("modular_routers") == routers, "Router package discovery");
        test.assertTrue(registry.index().contains("hostile_neural") == neural, "HNN package discovery");
        if (!routers && !neural) return;

        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(47, 2, 47));
        test.assertTrue(level.isEmptyBlock(pos), "Device test location occupied");
        try {
            if (routers) {
                var router = place(test, pos, "modularrouters:modular_router", "modular_routers");
                test.assertTrue(router.read("item").equals("") && router.read("count").equals(0L), "Empty buffer");
                var items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
                test.assertTrue(items != null && items.insertItem(0, new ItemStack(Items.STONE, 64), false).isEmpty(),
                        "Fill router buffer");
                test.assertTrue(router.read("item").equals("minecraft:stone") && router.read("count").equals(64L)
                        && router.read("full").equals(true), "Router buffer stack");
                test.assertTrue(router.read("modules").equals(0L) && (long) router.read("interval") > 0
                        && router.read("batch").equals(1L) && router.read("eco").equals(false)
                        && router.read("redstone").equals("always"), "Router cycle and settings");
                test.assertTrue(router.read("energy").equals(0L) && router.read("capacity").equals(0L),
                        "Router without an energy upgrade");
                test.assertTrue(items.extractItem(0, 64, false).getCount() == 64, "MPM kept the buffer intact");
                level.removeBlock(pos, false);
            }
            if (neural) {
                for (String kind : List.of("sim_chamber", "loot_fabricator")) {
                    var machine = place(test, pos, "hostilenetworks:" + kind, "hostile_neural");
                    boolean chamber = kind.equals("sim_chamber");
                    long slots = chamber ? 4 : 17;
                    test.assertTrue(machine.read("kind").equals(kind) && machine.read("slots").equals(slots), kind);
                    test.assertTrue(machine.read("item", "0").equals("")
                            && machine.read("count", Long.toString(slots - 1)).equals(0L), "HNN empty inventory");
                    for (String slot : List.of("-1", "bad", Long.toString(slots), "9223372036854775807"))
                        machine.expect("E_SLOT", "item", slot);
                    test.assertTrue(machine.read("runtime").equals(0L) && machine.read("redstone").equals("ignored"),
                            "HNN idle");
                    var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, null);
                    test.assertTrue(energy != null && energy.receiveEnergy(16, false) == 16
                            && machine.read("energy").equals(16L)
                            && machine.read("capacity").equals((long) energy.getMaxEnergyStored()), "HNN stored FE");
                    if (chamber) {
                        test.assertTrue(machine.read("failure").equals("none") && machine.read("mode").equals("inference"),
                                "Simulation chamber status");
                    } else {
                        machine.expect("E_MPM_DEVICE sim_chamber", "failure");
                        machine.expect("E_MPM_DEVICE sim_chamber", "mode");
                    }
                    if (routers) new Target(machine.tile, "modular_routers").expect("E_MPM_DEVICE modular_routers", "item");
                    level.removeBlock(pos, false);
                }
            }
        } finally {
            level.removeBlock(pos, false);
        }
        System.out.println("IFN_MPM_DEVICES_OK routers=" + routers + " neural=" + neural);
    }

    private static Target place(GameTestHelper test, BlockPos pos, String id, String name) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        test.assertTrue(MpmRegistry.current().device(block), "MPM endpoint " + id);
        test.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        var tile = test.getLevel().getBlockEntity(pos);
        test.assertTrue(tile != null, "Block entity " + id);
        return new Target(tile, name);
    }

    private record Target(BlockEntity tile, String name) {
        Object read(String function, String... params) throws IOException {
            var args = new ArrayList<>(List.of("192.168.0.42"));
            args.addAll(List.of(params));
            var tool = MpmRegistry.current().tools().get(name + "." + function);
            return MpmRegistry.invoke(tool, false, ip -> {
                if (!ip.equals("192.168.0.42")) throw new IOException("E_NO_DEVICE");
                return tile;
            }, args);
        }

        void expect(String error, String function, String... params) throws IOException {
            try {
                read(function, params);
                throw new AssertionError("Expected " + error);
            } catch (IOException ex) {
                if (!error.equals(ex.getMessage())) throw ex;
            }
        }
    }
}
