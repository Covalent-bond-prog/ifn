package com.covalent.ifn.loom;

import com.covalent.ifn.api.mpm.MpmPackage;
import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import com.covalent.ifn.loom.mpm.GitHistory;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "ifn")
public final class GitMpm {
    private GitMpm() {}

    @SubscribeEvent
    public static void register(RegisterMpmPackagesEvent event) {
        event.register(new MpmPackage("git", "1.0.0", "mpm.ifn.git.description", Map.of(), List.of(
                command("init", 1, true), command("status", 1, false), command("commit", 2, true),
                command("log", 1, false), command("show", 2, false), command("restore", 2, true),
                command("export", 1, false))));
    }

    private static MpmPackage.Function command(String name, int arity, boolean write) {
        return new MpmPackage.Function(name, "mpm.ifn.git." + name, arity, write ? 64 : 16, write, true, (ctx, args) -> {
            if (!(ctx instanceof MpmRegistry.MachineContext local)) throw new IOException("E_FACTORY_OFFLINE");
            String path = LoomVolume.path(args.getFirst());
            boolean data = path.equals("/data") || path.startsWith("/data/");
            var volume = local.machine().mount(path).volume();
            return GitHistory.run(new MountedFiles(volume, data), name, args);
        });
    }

    private record MountedFiles(LoomVolume volume, boolean data) implements GitHistory.Files {
        private String local(String path) throws IOException {
            if (data != (path.equals("/data") || path.startsWith("/data/"))) throw new IOException("E_GIT_PATH");
            return data ? path.equals("/data") ? "/" : path.substring(5) : path;
        }

        @Override public boolean directory(String path) throws IOException { return volume.isDirectory(local(path)); }
        @Override public String read(String path) throws IOException { return volume.read(local(path)); }
        @Override public void save(String path, String value) throws IOException { volume.save(local(path), value); }
    }
}
