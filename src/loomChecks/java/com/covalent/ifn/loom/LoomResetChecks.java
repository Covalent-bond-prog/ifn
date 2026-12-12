package com.covalent.ifn.loom;

import com.covalent.ifn.storage.FactoryVolumes;
import java.nio.file.Files;
import java.util.Arrays;

final class LoomResetChecks {
    static void run() throws Exception {
        var dir = Files.createTempDirectory("ifn-reset-");
        var boot = dir.resolve("a.img");
        var data = dir.resolve("b.img");
        try {
            long capacity = 16384;
            if (!FactoryVolumes.format(boot, capacity) || !FactoryVolumes.format(data, capacity))
                throw new AssertionError("Could not create test disks");
            var volume = new LoomVolume(boot, capacity, true);
            String original = volume.read("/os/etc/compute.json");
            volume.save("/os/etc/compute.json", "{}");
            volume.save("/jobs/custom.ls", "return 1");
            new LoomVolume(data, capacity, false).save("/production.ls", "return 2");
            var before = Files.readAllBytes(data);
            for (int i = 0; i < 2; i++) {
                FactoryVolumes.restoreBootImage(boot, capacity);
                var restored = new LoomVolume(boot, capacity, true);
                if (!original.equals(restored.read("/os/etc/compute.json")) || restored.read("/jobs/custom.ls") != null
                        || !Arrays.equals(before, Files.readAllBytes(data)))
                    throw new AssertionError("Factory reset failed to isolate or restore its boot disk");
            }
        } finally {
            Files.deleteIfExists(boot);
            Files.deleteIfExists(data);
            Files.delete(dir);
        }
    }
}
