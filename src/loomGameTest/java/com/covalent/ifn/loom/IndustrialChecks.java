package com.covalent.ifn.loom;

import com.covalent.ifn.compat.ThermalChecks;
import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.neoforged.fml.ModList;

final class IndustrialChecks {
    private IndustrialChecks() {}

    static void verify(GameTestHelper test) throws IOException {
        var registry = MpmRegistry.current();
        boolean apothic = ModList.get().isLoaded("apothic_spawners");
        test.assertTrue(registry.index().contains("apoth_spawner") == apothic, "Apothic Spawners discovery");
        test.assertTrue(registry.device(Blocks.SPAWNER) == apothic, "Spawner endpoint");
        if (!ModList.get().isLoaded("thermal_expansion"))
            test.assertTrue(!registry.index().contains("thermal"), "Missing Thermal Expansion");
        var pos = test.absolutePos(new BlockPos(47, 2, 46));
        var level = test.getLevel();
        test.assertTrue(level.isEmptyBlock(pos), "Industrial test location occupied");
        try {
            ThermalChecks.verify(test, pos);
            if (apothic) {
                level.setBlockAndUpdate(pos, Blocks.SPAWNER.defaultBlockState());
                var spawner = (SpawnerBlockEntity) level.getBlockEntity(pos);
                spawner.setEntityId(EntityType.ZOMBIE, level.random);
                var tag = spawner.saveWithoutMetadata(level.registryAccess());
                tag.putShort("Delay", (short) 83);
                tag.putShort("SpawnCount", (short) 7);
                var stats = new CompoundTag();
                stats.putBoolean("apothic_spawners:ignore_players", true);
                stats.putFloat("apothic_spawners:initial_health", 0.65f);
                tag.put("stats", stats);
                spawner.loadCustomOnly(tag, level.registryAccess());
                var before = spawner.saveWithoutMetadata(level.registryAccess());
                test.assertTrue(read(spawner, "entity").equals("minecraft:zombie") && read(spawner, "delay").equals(83L),
                        "Apothic spawn target and countdown");
                test.assertTrue(read(spawner, "stat", "spawn_count").equals(7L)
                        && read(spawner, "stat", "initial_health").equals(65L)
                        && read(spawner, "stat", "ignore_players").equals(true)
                        && read(spawner, "stat", "redstone_control").equals(false), "Apothic stat types");
                try {
                    read(spawner, "stat", "spawn_potentials");
                    test.fail("Unsupported spawner stat accepted");
                } catch (IOException expected) {
                    test.assertTrue(expected.getMessage().equals("E_SPAWNER_STAT"), "Unknown spawner stat error");
                }
                test.assertTrue(before.equals(spawner.saveWithoutMetadata(level.registryAccess())), "Read-only spawner queries");
            }
        } finally {
            level.removeBlock(pos, false);
        }
        System.out.println("IFN_MPM_INDUSTRIAL_OK apothic=" + apothic + " thermal=capability_fixture");
    }

    private static Object read(SpawnerBlockEntity spawner, String function, String... key) throws IOException {
        var tool = MpmRegistry.current().tools().get("apoth_spawner." + function);
        return MpmRegistry.invoke(tool, false, ip -> spawner,
                key.length == 0 ? List.of("192.168.0.43") : List.of("192.168.0.43", key[0]));
    }
}
