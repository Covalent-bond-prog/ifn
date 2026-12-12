package com.covalent.ifn.compat;

import com.covalent.ifn.api.mpm.*;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = "ifn")
public final class FissionMpm {
    private static Adapter api;

    @SubscribeEvent public static void register(RegisterMpmPackagesEvent event) {
        if (!ModList.get().isLoaded("mekanismgenerators")) return;
        try {
            api = new Adapter();
        } catch (ReflectiveOperationException | LinkageError e) {
            com.mojang.logging.LogUtils.getLogger().warn("Incompatible Mekanism Generators fission API", e);
            return;
        }
        event.device(ResourceLocation.parse("mekanismgenerators:fission_reactor_port"));
        event.device(ResourceLocation.parse("mekanismgenerators:fission_reactor_logic_adapter"));
        event.register(new MpmPackage("mek_fission", "1.0.0", "Mekanism Generators · 裂变反应堆 / Fission reactor",
                Map.of("UNIT", "K"), List.of(
                function("start", "<ip> 启动 / Start", 1, true),
                function("stop", "<ip> 停堆 / Scram", 1, true),
                function("active", "<ip> 运行状态 / Active", 1, false),
                function("temperature", "<ip> 当前温度 / Temperature (K)", 1, false),
                function("target", "<ip> <K> <mB/t> 目标温度与最高燃烧率 / Set temperature and burn ceiling", 3, true),
                function("setpoint", "<ip> 目标温度 / Target (K), 0 = off", 1, false),
                function("manual", "<ip> 退出温控 / Release temperature control", 1, true))));
    }

    private static MpmPackage.Function function(String name, String help, int arity, boolean root) {
        return new MpmPackage.Function(name, help, arity, root ? 16 : 4, root, true,
                (ctx, args) -> operate(name, ctx.device(args.getFirst()), args));
    }

    private static Object operate(String op, BlockEntity tile, List<String> args) throws IOException {
        try {
            Object reactor = api.formed(tile);
            if (reactor == null) throw new IOException("E_FISSION_UNFORMED");
            if (op.equals("active")) return api.active.invoke(reactor);
            if (op.equals("temperature")) return Math.round(api.temperature(reactor));
            if (op.equals("start") || op.equals("stop")) {
                boolean start = op.equals("start");
                if (start && (boolean)api.locked.invoke(reactor)) throw new IOException("E_FISSION_LOCKED");
                api.setActive.invoke(reactor, start);
                return api.active.invoke(reactor);
            }
            var level = (ServerLevel)tile.getLevel();
            var settings = level.getDataStorage().computeIfAbsent(Controls.FACTORY, Controls.KEY);
            var id = (UUID)api.id.get(reactor);
            if (id == null) throw new IOException("E_FISSION_UNFORMED");
            var old = settings.targets.get(id);
            if (op.equals("setpoint")) return old == null ? 0L : Math.round(old.kelvin());
            if (op.equals("manual")) {
                if (old != null) {
                    api.rate.invoke(reactor, old.previous());
                    settings.targets.remove(id);
                    settings.setDirty();
                }
                return true;
            }
            double k = positive(args.get(1)), cap = positive(args.get(2));
            if (k < 1 || k != Math.rint(k) || k >= 0x1p63) throw new IOException("E_FISSION_TARGET · whole kelvin");
            if (cap > (long)api.max.invoke(reactor)) throw new IOException("E_FISSION_RATE · max " + api.max.invoke(reactor) + " mB/t");
            var policy = new Target(tile.getBlockPos(), k, cap, old == null ? api.limit.getDouble(reactor) : old.previous());
            apply(reactor, policy);
            settings.targets.put(id, policy);
            settings.setDirty();
            return true;
        } catch (ReflectiveOperationException e) { throw new IOException("E_FISSION_API", e); }
    }

    private static double positive(String s) throws IOException {
        try {
            double v = Double.parseDouble(s);
            if (Double.isFinite(v) && v > 0) return v;
        } catch (NumberFormatException ignored) {}
        throw new IOException("E_FISSION_RANGE");
    }

    private static void apply(Object reactor, Target target) throws ReflectiveOperationException {
        double fraction = Math.clamp((target.kelvin() - api.temperature(reactor)) / 25.0, 0.0, 1.0);
        api.rate.invoke(reactor, target.cap() * fraction);
    }

    @SubscribeEvent public static void tick(LevelTickEvent.Post event) {
        if (api == null || !(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 10 != 0) return;
        var settings = level.getDataStorage().get(Controls.FACTORY, Controls.KEY);
        if (settings == null) return;
        var it = settings.targets.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            var pos = entry.getValue().port();
            if (!level.isLoaded(pos)) continue;
            var tile = level.getBlockEntity(pos);
            try {
                if (tile != null && api.casing.isInstance(tile)) {
                    Object reactor = api.formed(tile);
                    if (reactor == null) continue;
                    if (entry.getKey().equals(api.id.get(reactor))) {
                        apply(reactor, entry.getValue());
                        continue;
                    }
                }
            } catch (ReflectiveOperationException | IOException e) {
                com.mojang.logging.LogUtils.getLogger().warn("Fission temperature control at {}", pos, e);
            }
            it.remove();
            settings.setDirty();
        }
    }

    record Target(BlockPos port, double kelvin, double cap, double previous) {}
    static final class Controls extends SavedData {
        static final String KEY = "ifn_mpm_fission";
        static final Factory<Controls> FACTORY = new Factory<>(Controls::new, Controls::read);
        final Map<UUID,Target> targets = new HashMap<>();
        static Controls read(CompoundTag root, HolderLookup.Provider provider) {
            var data = new Controls();
            for (var t : root.getList("targets", Tag.TAG_COMPOUND)) {
                var n = (CompoundTag)t;
                data.targets.put(n.getUUID("id"), new Target(BlockPos.of(n.getLong("port")), n.getDouble("k"),
                        n.getDouble("cap"), n.getDouble("previous")));
            }
            return data;
        }
        @Override public CompoundTag save(CompoundTag root, HolderLookup.Provider provider) {
            var list = new ListTag();
            targets.forEach((id, target) -> {
                var n = new CompoundTag();
                n.putUUID("id", id);
                n.putLong("port", target.port().asLong());
                n.putDouble("k", target.kelvin());
                n.putDouble("cap", target.cap());
                n.putDouble("previous", target.previous());
                list.add(n);
            });
            root.put("targets", list);
            return root;
        }
    }

    private static final class Adapter {
        final Class<?> casing = Class.forName("mekanism.generators.common.tile.fission.TileEntityFissionReactorCasing");
        final Class<?> data = Class.forName("mekanism.generators.common.content.fission.FissionReactorMultiblockData");
        final Method multiblock = casing.getMethod("getMultiblock"), formed = data.getMethod("isFormed"),
                active = data.getMethod("isActive"), locked = data.getMethod("isForceDisabled"),
                setActive = data.getMethod("setActive", boolean.class), rate = data.getMethod("setRateLimit", double.class),
                max = data.getMethod("getMaxBurnRate");
        final Field id = data.getField("inventoryID"), limit = data.getField("rateLimit"), heat = data.getField("heatCapacitor");
        final Method temperature = heat.getType().getMethod("getTemperature");
        Adapter() throws ReflectiveOperationException {}
        Object formed(BlockEntity tile) throws ReflectiveOperationException, IOException {
            if (!casing.isInstance(tile)) throw new IOException("E_FISSION_DEVICE");
            var reactor = multiblock.invoke(tile);
            return reactor != null && (boolean)formed.invoke(reactor) ? reactor : null;
        }
        double temperature(Object reactor) throws ReflectiveOperationException {
            return (double)temperature.invoke(heat.get(reactor));
        }
    }
}
