package com.covalent.ifn.api.mpm;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.level.block.entity.BlockEntity;

public record MpmPackage(String id, String version, String description,
                         Map<String, String> environment, List<Function> functions) {
    public MpmPackage {
        if (!identifier(id) || version == null || version.isBlank() || description == null || description.isBlank())
            throw new IllegalArgumentException("Invalid MPM package metadata");
        functions = List.copyOf(functions);
        environment = Map.copyOf(environment);
        if (functions.stream().map(Function::name).distinct().count() != functions.size())
            throw new IllegalArgumentException("Duplicate MPM function in " + id);
        for (String key : environment.keySet())
            if (!key.matches("[A-Z][A-Z0-9_]*")) throw new IllegalArgumentException("Invalid MPM environment key " + key);
    }

    private static boolean identifier(String name) {
        return name != null && name.matches("[a-z][a-z0-9]*(_[a-z0-9]+)*");
    }

    public record Function(String name, String help, int arity, int cost, boolean rootOnly,
                           boolean shellTool, Handler handler) {
        public Function {
            if (!identifier(name) || help == null || help.isBlank() || arity < 0 || cost < 1)
                throw new IllegalArgumentException("Invalid MPM function " + name);
            Objects.requireNonNull(handler);
        }
    }

    public interface Context {
        BlockEntity device(String ipv4) throws IOException;
    }

    @FunctionalInterface
    public interface Handler {
        Object invoke(Context context, List<String> arguments) throws IOException;
    }
}
