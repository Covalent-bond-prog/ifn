package com.covalent.ifn.loom.k0;

import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.loom.MpmRegistry;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnBlocks;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;

public final class MachinePortChecks {
    private MachinePortChecks() {}

    public static void verify(GameTestHelper test, LoomMachine host, UUID owner) throws IOException {
        var registry = MpmRegistry.current();
        boolean ie = ModList.get().isLoaded("immersiveengineering");
        boolean ori = ModList.get().isLoaded("oritech");
        var guest = new GuestMpm(registry.guest(host, owner));
        var visitor = new GuestMpm(registry.guest(host, UUID.randomUUID()));
        for (var pkg : List.of("immersive_engineering", "oritech")) {
            boolean present = pkg.equals("oritech") ? ori : ie;
            String file = "/os/lib/mpm/" + pkg + ".mpm";
            test.assertTrue(registry.index().contains(pkg) == present
                    && guest.descriptors().containsKey(file) == present
                    && registry.tools().containsKey(pkg + ".type") == present, "Optional package discovery " + pkg);
            if (!present) continue;
            var source = "import \"" + file + "\" as device; print device.type(\"192.168.0.7\"); return 0;";
            var disk = new GuestDisk(Map.of("/bin/probe.ls", source), null, false, guest.compilerView());
            test.assertTrue(LoomCompiler.compile(disk, "/bin/probe.ls").length > 0, "K0 import " + pkg);
        }
        if (ie || ori) {
            var level = test.getLevel();
            var cable = host.router().getBlockPos().offset(2, 0, 2);
            var pos = cable.east();
            test.assertTrue(level.isEmptyBlock(cable) && level.isEmptyBlock(pos), "MPM test location occupied");
            level.setBlockAndUpdate(cable, IfnBlocks.FACTORY_CABLE.get().defaultBlockState());
            try {
                if (ie) {
                    var cap = place(test, host, guest, visitor, pos, "immersiveengineering:capacitor_lv");
                    cap.expect("E_PERM", visitor, "set_side", "up", "output");
                    cap.expect("E_SIDE", guest, "set_side", "sideways", "output");
                    cap.expect("E_MODE", guest, "set_side", "up", "wrong");
                    for (var mode : List.of("output", "output", "none", "input")) {
                        cap.check("set_side", mode, "up", mode);
                        cap.check("side", mode, "up");
                    }
                    var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.UP);
                    test.assertTrue(energy != null && energy.receiveEnergy(10, false) == 10, "IE capacitor charging");
                    cap.check("energy", "10", "up");
                    cap.check("capacity", Integer.toString(energy.getMaxEnergyStored()), "up");
                    var barrel = place(test, host, guest, visitor, pos, "immersiveengineering:metal_barrel");
                    barrel.expect("E_SIDE", guest, "set_side", "north", "input");
                    barrel.check("set_side", "output", "up", "output");
                    barrel.check("side", "output", "up");
                    barrel.check("tanks", "1", "up");
                    barrel.check("amount", "0", "up", "0");
                }
                if (ori) {
                    var machine = place(test, host, guest, visitor, pos, "oritech:assembler_block");
                    machine.check("inputs", "4");
                    machine.expect("E_PERM", visitor, "set_input", "sided");
                    machine.expect("E_MODE", guest, "set_input", "wrong");
                    machine.check("input", "fill_left_to_right");
                    for (var mode : List.of("sided", "sided", "fill_evenly", "fill_left_to_right")) {
                        machine.check("set_input", mode, mode);
                        machine.check("input", mode);
                    }
                    var mill = place(test, host, guest, visitor, pos, "oritech:pulverizer_block");
                    mill.check("progress", "0");
                    mill.check("inputs", "1");
                    mill.expect("E_SINGLE_INPUT", guest, "set_input", "sided");
                    mill.check("energy", "0", "up");
                    mill.expect("E_SIDE", guest, "slots", "bogus");
                    mill.expect("E_SLOT", guest, "count", "up", "-1");
                    if (ie) new Target(test, guest, "immersive_engineering", mill.ip)
                            .expect("E_MPM_DEVICE immersive_engineering", guest, "side", "up");
                    level.removeBlock(cable, false);
                    host.panel().invalidateBus();
                    mill.expect("E_NO_DEVICE", guest, "type");
                }
            } finally {
                level.removeBlock(pos, false);
                level.removeBlock(cable, false);
                host.panel().invalidateBus();
            }
        }
        System.out.println("IFN_MPM_PORTS_OK immersiveengineering=" + ie + " oritech=" + ori);
    }

    private static Target place(GameTestHelper test, LoomMachine host, GuestMpm guest, GuestMpm visitor, BlockPos pos,
                                String id) throws IOException {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        test.assertTrue(MpmRegistry.current().device(block), "Registered port " + id);
        var level = test.getLevel();
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        host.panel().invalidateBus();
        var bus = host.panel().bus();
        test.assertTrue(bus.locallyAddressable(pos), "Missing factory IP " + id);
        String ip = DeviceAddress.text(bus.memberAt(pos).address());
        String pkg = id.startsWith("oritech:") ? "oritech" : "immersive_engineering";
        var target = new Target(test, guest, pkg, ip);
        var call = visitor.shell((pkg + ".type " + ip + "\0").getBytes(StandardCharsets.UTF_8));
        test.assertTrue(call != null && call.cost() == 4 && call.execute(GuestDisk.mounted(visitor, null)).equals(id),
                "K0 shell device query " + id);
        return target;
    }

    private record Target(GameTestHelper test, GuestMpm guest, String pkg, String ip) {
        String run(GuestMpm session, String name, String... args) throws IOException {
            var all = new java.util.ArrayList<>(List.of(ip));
            all.addAll(List.of(args));
            var call = session.interpreted(pkg + "." + name, all);
            test.assertTrue(call.cost() == (name.startsWith("set_") ? 16 : 4), "MPM cost " + name);
            return call.execute(GuestDisk.mounted(session, null));
        }
        void check(String name, String expected, String... args) throws IOException {
            var value = run(guest, name, args);
            test.assertTrue(expected.equals(value), pkg + "." + name + " got " + value);
        }
        void expect(String error, GuestMpm session, String name, String... args) throws IOException {
            try { run(session, name, args); }
            catch (IOException e) {
                if (error.equals(e.getMessage())) return;
                throw e;
            }
            throw new IOException(pkg + "." + name + " expected " + error);
        }
    }
}
