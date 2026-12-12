package com.covalent.ifn.loom;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.LevelResource;
import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;

public final class ShellPageStore {
    public static Path local(LoomMachine factory, UUID player) {
        return factory.router().getLevel().getServer().getWorldPath(LevelResource.ROOT)
                .resolve("factory/machines").resolve(factory.panel().machine().toString())
                .resolve("sessions").resolve(player + ".nbt");
    }

    public static CompoundTag read(Path path) throws IOException {
        return Files.exists(path) ? NbtIo.readCompressed(path, NbtAccounter.create(1_000_000)) : new CompoundTag();
    }

    public static void clearLocalPages(Path directory) throws IOException {
        if (Files.notExists(directory)) return;
        try (var entries = Files.newDirectoryStream(directory, "*.nbt")) {
            for (Path entry : entries) Files.deleteIfExists(entry);
        }
    }

    public static void write(Path path, CompoundTag data) throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(), "shell-", ".tmp");
        try {
            NbtIo.writeCompressed(data, tmp);
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private ShellPageStore() {}
}
