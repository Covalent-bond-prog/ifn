package com.covalent.ifn.storage;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public final class FactoryVolumes {

    public static final int HEADER_BYTES = 16;
    public static final int FORMAT_VERSION = 1;
    private static final byte[] MAGIC = {'I', 'F', 'N', 'V'};

    private FactoryVolumes() {
    }

    public static Path diskDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("factory").resolve("disks");
    }

    public static Path image(MinecraftServer server, UUID diskId) {
        return diskDir(server).resolve(diskId + ".img");
    }

    public static long used(Path image) {
        try {
            return Files.exists(image) ? Files.size(image) : 0L;
        } catch (IOException e) {
            return 0L;
        }
    }

    public static boolean format(Path image, long capacity) {
        try {
            Files.createDirectories(image.getParent());
            if (Files.exists(image) && Files.size(image) > 0) {
                return true;
            }
            Files.write(image, header(capacity));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static byte[] header(long capacity) {
        return ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.BIG_ENDIAN)
                .put(MAGIC).putInt(FORMAT_VERSION).putLong(capacity).array();
    }

    public static void restoreBootImage(Path image, long capacity) throws IOException {
        Files.createDirectories(image.getParent());
        Path temporary = Files.createTempFile(image.getParent(), ".boot-", ".tmp");
        try {
            Files.write(temporary, header(capacity), java.nio.file.StandardOpenOption.WRITE,
                    java.nio.file.StandardOpenOption.SYNC);
            Files.move(temporary, image, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static long readCapacity(Path image) {
        try {
            if (!Files.exists(image) || Files.size(image) < HEADER_BYTES) {
                return -1L;
            }
            byte[] head = new byte[HEADER_BYTES];
            try (InputStream in = Files.newInputStream(image)) {
                if (in.readNBytes(head, 0, HEADER_BYTES) < HEADER_BYTES) {
                    return -1L;
                }
            }
            ByteBuffer buffer = ByteBuffer.wrap(head).order(ByteOrder.BIG_ENDIAN);
            byte[] magic = new byte[4];
            buffer.get(magic);
            if (magic[0] != MAGIC[0] || magic[1] != MAGIC[1] || magic[2] != MAGIC[2] || magic[3] != MAGIC[3]) {
                return -1L;
            }
            buffer.getInt();
            return buffer.getLong();
        } catch (IOException e) {
            return -1L;
        }
    }
}
