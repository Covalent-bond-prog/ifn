package com.covalent.ifn.loom;

import com.covalent.ifn.api.mpm.MpmPackage;
import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import com.covalent.ifn.block.DfsControllerBlockEntity;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "ifn")
public final class DfsMpm {
    private DfsMpm() {}

    @SubscribeEvent
    public static void register(RegisterMpmPackagesEvent event) {
        event.device(ResourceLocation.parse("ifn:dfs_controller"));
        event.register(new MpmPackage("dfs", "0.1.0", "mpm.ifn.dfs.description", Map.of(), List.of(
                function("id", 1, 4, false, (node, args) -> node.id()),
                function("status", 1, 4, false, (node, args) -> status(node)),
                function("capacity", 1, 4, false, (node, args) -> (long) DfsControllerBlockEntity.CAPACITY),
                function("used", 1, 4, false, (node, args) -> (long) node.used()),
                function("list", 1, 8, false, (node, args) -> node.list()),
                function("read", 2, 8, false, (node, args) -> node.read(args.get(1))),
                function("write", 3, 16, true, (node, args) -> node.write(args.get(1), args.get(2))),
                function("remove", 2, 16, true, (node, args) -> node.remove(args.get(1))))));
    }

    private static String status(DfsControllerBlockEntity node) {
        var result = new JsonObject();
        result.addProperty("mode", "local");
        result.addProperty("id", node.id());
        result.addProperty("used", node.used());
        result.addProperty("capacity", DfsControllerBlockEntity.CAPACITY);
        result.addProperty("files", node.fileCount());
        result.addProperty("maxFiles", DfsControllerBlockEntity.COUNT_LIMIT);
        result.addProperty("maxFileBytes", DfsControllerBlockEntity.FILE_LIMIT);
        return result.toString();
    }

    @FunctionalInterface
    private interface Operation {
        Object apply(DfsControllerBlockEntity node, List<String> args) throws IOException;
    }

    private static MpmPackage.Function function(String name, int arity, int cost, boolean root, Operation operation) {
        return new MpmPackage.Function(name, "mpm.ifn.dfs." + name, arity, cost, root, true, (ctx, args) -> {
            if (!(ctx.device(args.getFirst()) instanceof DfsControllerBlockEntity node))
                throw new IOException("E_DFS_DEVICE");
            return operation.apply(node, args);
        });
    }
}
