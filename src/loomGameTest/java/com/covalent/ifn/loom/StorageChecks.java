package com.covalent.ifn.loom;

import com.covalent.ifn.block.DfsControllerBlockEntity;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnBlocks;
import com.covalent.ifn.registry.IfnItems;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

final class StorageChecks {
    private StorageChecks() {}

    static String verify(GameTestHelper test, LoomMachine machine) throws IOException {
        var level = test.getLevel();
        var cable = machine.router().getBlockPos().offset(0, 0, 2);
        var pos = cable.south();
        var state = IfnBlocks.DFS_CONTROLLER.get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        level.setBlockAndUpdate(cable.above(), state);
        level.setBlockAndUpdate(cable, IfnBlocks.FACTORY_CABLE.get().defaultBlockState());
        machine.panel().invalidateBus();
        var bus = machine.panel().bus();
        test.assertTrue(bus.locallyAddressable(pos) && bus.locallyAddressable(cable.above()), "DFS LAN leases");
        var ip = DeviceAddress.text(bus.memberAt(pos).address());
        var other = DeviceAddress.text(bus.memberAt(cable.above()).address());
        var id = call(machine, false, "id", ip);
        test.assertTrue(!id.equals(call(machine, false, "id", other)), "Unique DFS identities");
        test.assertTrue(call(machine, false, "capacity", ip).equals(16384L), "DFS capacity");
        expect(machine, false, "E_DFS_DEVICE", "id", "192.168.0.1");
        expect(machine, false, "E_PERM", "write", ip, "/log", "secret");
        expect(machine, true, "E_DFS_PATH", "write", ip, "/../log", "escape");
        expect(machine, true, "E_DFS_ENCODING", "write", ip, "/log", "\uD800");
        test.assertTrue(call(machine, true, "write", ip, "/日志", "中A").equals(4L), "UTF-8 file bytes");
        test.assertTrue(call(machine, false, "list", ip).equals("/日志"), "DFS list");
        expect(machine, false, "E_DFS_NO_FILE", "read", other, "/日志");
        expect(machine, false, "E_PERM", "remove", ip, "/日志");
        expect(machine, true, "E_DFS_FILE_SIZE", "write", ip, "/日志", "中".repeat(1366));
        test.assertTrue(call(machine, false, "read", ip, "/日志").equals("中A"), "Atomic DFS overwrite");
        var status = JsonParser.parseString((String) call(machine, false, "status", ip)).getAsJsonObject();
        test.assertTrue(status.get("mode").getAsString().equals("local") && status.get("used").getAsInt() == 4,
                "DFS status and byte accounting");

        var node = (DfsControllerBlockEntity) level.getBlockEntity(pos);
        var saved = node.saveWithFullMetadata(level.registryAccess());
        var reloaded = (DfsControllerBlockEntity) BlockEntity.loadStatic(pos, state, saved, level.registryAccess());
        test.assertTrue(reloaded != null && id.equals(reloaded.id()) && reloaded.used() == 4
                && reloaded.read("/日志").equals("中A"), "DFS chunk persistence");
        saved.getCompound("files").putString("/too-big", "x".repeat(4097));
        saved.getCompound("files").putString("../invalid", "test");
        saved.getCompound("files").putInt("/number", 1);
        reloaded.loadWithComponents(saved, level.registryAccess());
        test.assertTrue(reloaded.fileCount() == 1 && reloaded.used() == 4 && reloaded.list().equals("/日志"),
                "Invalid persisted entries must not invalidate the whole node");
        var drops = Block.getDrops(state, level, pos, node);
        test.assertTrue(drops.size() == 1 && drops.getFirst().is(IfnItems.DFS_CONTROLLER.get()), "DFS drop");
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos, state);
        test.assertTrue(BlockItem.updateCustomBlockEntityTag(level, null, pos, drops.getFirst()), "DFS item data");
        machine.panel().invalidateBus();
        ip = DeviceAddress.text(machine.panel().bus().memberAt(pos).address());
        test.assertTrue(id.equals(call(machine, false, "id", ip))
                && call(machine, false, "read", ip, "/日志").equals("中A"), "DFS relocation");
        call(machine, true, "remove", ip, "/日志");
        String full = "x".repeat(4096);
        for (int i = 0; i < 4; i++) call(machine, true, "write", ip, "/f" + i, full);
        expect(machine, true, "E_DFS_FULL", "write", ip, "/extra", "x");
        call(machine, true, "write", ip, "/f0", "ok");
        test.assertTrue(call(machine, false, "used", ip).equals(12290L), "DFS reclaim on overwrite");
        for (int i = 4; i < 32; i++) call(machine, true, "write", ip, "/f" + i, "");
        expect(machine, true, "E_DFS_FILE_COUNT", "write", ip, "/extra", "");
        level.removeBlock(cable, false);
        machine.panel().invalidateBus();
        expect(machine, false, "E_NO_DEVICE", "read", ip, "/f0");
        level.setBlockAndUpdate(cable, IfnBlocks.FACTORY_CABLE.get().defaultBlockState());
        machine.panel().invalidateBus();
        var connected = machine.panel().bus();
        test.assertTrue(connected.locallyAddressable(cable.above()), "DFS reconnect");
        return DeviceAddress.text(connected.memberAt(cable.above()).address());
    }

    private static Object call(LoomMachine machine, boolean root, String name, String... args) throws IOException {
        var function = MpmRegistry.current().tools().get("dfs." + name);
        return MpmRegistry.invoke(function, root, MpmRegistry.context(machine), List.of(args));
    }

    private static void expect(LoomMachine machine, boolean root, String error, String name, String... args) throws IOException {
        try {
            call(machine, root, name, args);
        } catch (IOException e) {
            if (error.equals(e.getMessage())) return;
            throw e;
        }
        throw new IOException("dfs." + name + " expected " + error);
    }
}
