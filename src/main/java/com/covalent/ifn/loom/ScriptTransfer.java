package com.covalent.ifn.loom;

import static com.covalent.ifn.loom.LoomScript.*;
import appeng.api.behaviors.ExternalStorageStrategy;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import appeng.api.storage.MEStorage;
import appeng.parts.automation.StackWorldBehaviors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import java.io.IOException;
import java.util.*;

final class ScriptTransfer implements Obj {
    private final ScriptJobs.Job job;
    private final Obj me;
    private final Map<ScriptJobs.Job.Port, Map<AEKeyType, ExternalStorageStrategy>> adapters = new HashMap<>();

    ScriptTransfer(ScriptJobs.Job job, Obj me) {
        this.job = job;
        this.me = me;
    }

    public Object get(String kind) {
        if (kind.equals("energy")) return fn(3, args -> {
            check(job.privileged, "E_PERM");
            long limit = integer(args.get(2));
            check(limit > 0, "E_RANGE");
            return job.world(m -> {
                var a = port(m, args.get(0));
                var b = port(m, args.get(1));
                check(!a.pos().equals(b.pos()), "E_SAME_PORT");
                return ScriptEnergy.move(m.router().getLevel(), a, b, limit);
            });
        });
        if (!Set.of("item", "fluid", "chemical").contains(kind)) throw fault("E_METHOD " + kind);
        return fn(4, args -> {
            check(job.privileged, "E_PERM");
            var id = ResourceLocation.tryParse(string(args.get(2)));
            long limit = integer(args.get(3));
            check(id != null && limit > 0, "E_RANGE");
            Object from = args.get(0), to = args.get(1);
            check(!Objects.equals(from, to), "E_SAME_PORT");
            return job.world(m -> transfer(m, kind, from, to, id, limit));
        });
    }

    long transfer(LoomMachine m, String kind, Object from, Object to, ResourceLocation id, long limit) throws IOException {
        if (!job.privileged) throw new IOException("E_PERM");
        if (limit < 1 || id == null) throw new IOException("E_RANGE");
        if (Objects.equals(from, to)) throw new IOException("E_SAME_PORT");
        var key = key(m, kind, id);
        var source = storage(m, from, key);
        var dest = storage(m, to, key);
        var actor = IActionSource.ofMachine(m.router());
        var memory = m.memorySlot();
        if (memory == null) throw new IOException("E_NO_MEMORY");
        boolean items = key instanceof AEItemKey;
        long allowance = memory.transferAllowance(limit, items);
        if (allowance == 0) return 0L;
        long available = source.extract(key, allowance, Actionable.SIMULATE, actor);
        if (available == 0) return 0L;
        long fit = dest.insert(key, available, Actionable.SIMULATE, actor);
        if (fit == 0) return 0L;
        long taken = source.extract(key, fit, Actionable.MODULATE, actor);
        if (taken == 0) return 0L;
        long accepted = dest.insert(key, taken, Actionable.MODULATE, actor);
        memory.recordTransfer(accepted, items);
        if (accepted < taken) {
            long left = taken - accepted;
            left -= source.insert(key, left, Actionable.MODULATE, actor);
            var grid = m.mainGrid();
            if (left > 0 && grid != null)
                left -= grid.getStorageService().getInventory().insert(key, left, Actionable.MODULATE, actor);
            if (left > 0) {
                var stack = key instanceof AEItemKey item && left <= item.getMaxStackSize()
                        ? item.toStack((int) left) : GenericStack.wrapInItemStack(key, left);
                net.minecraft.world.level.block.Block.popResource(
                        m.router().getLevel(), m.router().getBlockPos().above(), stack);
            }
        }
        return accepted;
    }

    private AEKey key(LoomMachine m, String kind, ResourceLocation id) throws IOException {
        if (kind.equals("item")) return AEItemKey.of(BuiltInRegistries.ITEM.getOptional(id)
                .orElseThrow(() -> new IOException("E_ITEM " + id)));
        if (kind.equals("fluid")) return AEFluidKey.of(BuiltInRegistries.FLUID.getOptional(id)
                .orElseThrow(() -> new IOException("E_FLUID " + id)));
        var tag = new CompoundTag();
        tag.putString("#t", "appmek:chemical");
        tag.putString("id", id.toString());
        var key = AEKey.fromTagGeneric(m.router().getLevel().registryAccess(), tag);
        if (key == null || !id.equals(key.getId())) throw new IOException("E_CHEMICAL " + id);
        return key;
    }

    private MEStorage storage(LoomMachine m, Object endpoint, AEKey key) throws IOException {
        if (endpoint == me) {
            var grid = m.mainGrid();
            if (grid == null) throw new IOException("E_NO_NETWORK");
            return grid.getStorageService().getInventory();
        }
        var p = port(m, endpoint);
        var map = adapters.computeIfAbsent(p, port -> StackWorldBehaviors.createExternalStorageStrategies(
                (ServerLevel)m.router().getLevel(), port.pos(), port.side()));
        var strategy = map.get(key.getType());
        var storage = strategy == null ? null : strategy.createWrapper(false, () -> {});
        if (storage == null) throw new IOException("E_NO_PORT " + p.pos().toShortString() + " " + p.side() + " " + key.getType());
        return storage;
    }

    private ScriptJobs.Job.Port port(LoomMachine m, Object endpoint) throws IOException {
        if (!(endpoint instanceof ScriptJobs.Job.Port p) || p.slot() != -1) throw new IOException("E_PORT");
        if (!job.accessible(m, p.pos(), p.ip())) throw new IOException("E_DEVICE_OFFLINE");
        return p;
    }
}
