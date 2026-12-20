package com.covalent.ifn.compat;

import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "ifn")
public final class ApothSpawnerMpm {
    private static final String MOD = "apothic_spawners";
    private static final String BASE = "dev.shadowsoffire.apothic_spawners.";

    private ApothSpawnerMpm() {}

    @SubscribeEvent
    public static void register(RegisterMpmPackagesEvent event) {
        if (!ModList.get().isLoaded(MOD)) return;
        try {
            var api = new Adapter();
            var devices = new DeviceMpm.Devices("apoth_spawner", Set.of(ResourceLocation.parse("minecraft:spawner")));
            devices.register(event, List.of(
                    devices.query("entity", (tile, args) -> api.entity(tile)),
                    devices.query("delay", (tile, args) -> api.delay(tile)),
                    devices.query("stat", 2, (tile, args) -> api.stat(tile, args.get(1)))));
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Incompatible Apothic Spawners API", e);
        }
    }

    private static final class Adapter {
        private final Class<? extends SpawnerBlockEntity> type =
                Class.forName(BASE + "block.ApothSpawnerTile").asSubclass(SpawnerBlockEntity.class);
        private final Method getValue = Class.forName(BASE + "stats.SpawnerStat").getMethod("getValue", type);
        private final Field next = BaseSpawner.class.getField("nextSpawnData");
        private final Field delay = BaseSpawner.class.getField("spawnDelay");
        private final Map<String, Object> stats = new HashMap<>();

        Adapter() throws ReflectiveOperationException {
            var registry = (Registry<?>) Class.forName(BASE + "stats.SpawnerStats").getField("REGISTRY").get(null);
            for (String name : List.of("min_delay", "max_delay", "spawn_count", "max_nearby_entities",
                    "req_player_range", "spawn_range", "initial_health", "ignore_players", "ignore_conditions",
                    "redstone_control", "ignore_light", "no_ai", "silent", "youthful", "burning", "echoing")) {
                registry.getOptional(ResourceLocation.fromNamespaceAndPath(MOD, name))
                        .ifPresent(stat -> stats.put(name, stat));
            }
        }

        private SpawnerBlockEntity spawner(BlockEntity tile) throws IOException {
            if (!type.isInstance(tile)) throw new IOException("E_MPM_DEVICE apoth_spawner");
            return type.cast(tile);
        }

        String entity(BlockEntity tile) throws IOException {
            try {
                var data = (SpawnData) next.get(spawner(tile).getSpawner());
                return data == null ? "" : data.getEntityToSpawn().getString("id");
            } catch (IllegalAccessException e) {
                throw new IOException("E_MPM_API entity", e);
            }
        }

        long delay(BlockEntity tile) throws IOException {
            try {
                return delay.getInt(spawner(tile).getSpawner());
            } catch (IllegalAccessException e) {
                throw new IOException("E_MPM_API delay", e);
            }
        }

        Object stat(BlockEntity tile, String name) throws IOException {
            var stat = stats.get(name);
            if (stat == null) throw new IOException("E_SPAWNER_STAT");
            try {
                return switch (getValue.invoke(stat, spawner(tile))) {
                    case Boolean value -> value;
                    case Integer value -> value.longValue();
                    case Float fraction -> Math.round(fraction.doubleValue() * 100);
                    case null, default -> throw new IOException("E_MPM_API stat");
                };
            } catch (ReflectiveOperationException | LinkageError e) {
                throw new IOException("E_MPM_API stat", e);
            }
        }
    }
}
