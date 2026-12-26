package com.covalent.ifn.factory;

import com.covalent.ifn.api.network.NetworkRegistry;
import com.covalent.ifn.block.FactoryCableBlock;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.workshop.WorkshopLayout;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

final class FactoryNetwork {
    private static final Direction[] SIDES = Direction.values();
    private final Map<BlockPos, Integer> wires = new HashMap<>();
    final Map<BlockPos, Integer> live = new HashMap<>();
    final List<BlockPos> nativeCables = new ArrayList<>();
    long routes;
    int channels;

    static FactoryNetwork scan(Level level, FactoryShape shape, Set<BlockPos> core, long base) {
        var net = new FactoryNetwork();
        net.routes = base;
        net.channels = (int)Math.clamp(base, FactoryBus.CHANNELS, FactoryBus.MAX_CHANNELS);
        for (var entity : WorkshopLayout.entities(level, shape.floorMin(), shape.floorSide(), shape.height())) {
            var state = level.getBlockState(entity.getBlockPos());
            if (NetworkRegistry.registered(state.getBlock()) && !core.contains(entity.getBlockPos()))
                net.add(level, entity.getBlockPos(), state);
        }
        if (NetworkRegistry.hasPlainBlocks()) net.findPlainBlocks(level, shape);
        var queue = new ArrayDeque<>(net.live.keySet());
        for (var entry : net.wires.entrySet()) {
            var pos = entry.getKey();
            for (var side : SIDES) {
                if (!open(entry.getValue(), side)) continue;
                if ((side == Direction.DOWN && pos.getY() == shape.floorMin().getY()+1 && FactoryFloorScan.floor(level,pos.below()))
                        || core.contains(pos.relative(side))) {
                    net.activate(pos, queue);
                    break;
                }
            }
        }
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            int mask = net.live.get(pos);
            for (var side : SIDES) {
                if (!open(mask, side)) continue;
                var next = pos.relative(side);
                if (open(net.wires.getOrDefault(next, 0), side.getOpposite())) net.activate(next, queue);
            }
        }
        return net;
    }

    static boolean open(int mask, Direction side) { return (mask & (1 << side.ordinal())) != 0; }
    private void activate(BlockPos pos, Queue<BlockPos> queue) {
        int before = live.getOrDefault(pos, 0), after = before | wires.get(pos);
        if (before != after) { live.put(pos, after); queue.add(pos); }
    }
    private void add(Level level, BlockPos pos, BlockState state) {
        var block = state.getBlock();
        if (block instanceof FactoryCableBlock) nativeCables.add(pos);
        var wire = NetworkRegistry.transmitter(block);
        if (wire != null && wire.enabled(level, pos, state)) {
            int mask = 0;
            for (var side : SIDES) if (wire.connects(state, side)) mask |= 1 << side.ordinal();
            if (mask != 0) wires.put(pos, mask);
        }
        var provider = NetworkRegistry.provider(block);
        if (provider == null) return;
        var supply = provider.supply(level, pos, state);
        if (supply.outputs().isEmpty()) return;
        int mask = 0;
        for (var side : supply.outputs()) mask |= 1 << side.ordinal();
        live.put(pos, mask);
        routes += Math.min(WorkshopLayout.MAX_ROUTES - routes, supply.routes());
        channels += Math.min(FactoryBus.MAX_CHANNELS - channels, supply.channels());
    }

    private void findPlainBlocks(Level level, FactoryShape shape) {
        var min = shape.floorMin().above();
        var max = shape.floorMin().offset(shape.floorSide()-1, shape.height(), shape.floorSide()-1);
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                if (!(level.getChunk(cx, cz, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) continue;
                for (int cy = min.getY() >> 4; cy <= max.getY() >> 4; cy++) {
                    int i = chunk.getSectionIndexFromSectionY(cy);
                    if (i < 0 || i >= chunk.getSections().length) continue;
                    var section = chunk.getSection(i);
                    if (section.hasOnlyAir() || !section.maybeHas(FactoryNetwork::plain)) continue;
                    for (int y = Math.max(cy*16,min.getY()); y <= Math.min(cy*16+15,max.getY()); y++)
                        for (int z = Math.max(cz*16,min.getZ()); z <= Math.min(cz*16+15,max.getZ()); z++)
                            for (int x = Math.max(cx*16,min.getX()); x <= Math.min(cx*16+15,max.getX()); x++) {
                                var state = section.getBlockState(x & 15, y & 15, z & 15);
                                if (plain(state)) add(level, new BlockPos(x,y,z), state);
                            }
                }
            }
        }
    }
    private static boolean plain(BlockState state) {
        return !state.isAir() && !state.hasBlockEntity() && NetworkRegistry.registered(state.getBlock());
    }

    private static final Map<Level, Map<BlockPos, BlockPos>> OWNERS = Collections.synchronizedMap(new WeakHashMap<>());
    static void bind(Level level, BlockPos panel, Set<BlockPos> positions) {
        if (positions.isEmpty()) return;
        var owners = OWNERS.computeIfAbsent(level, k -> new HashMap<>());
        for (var pos : positions) owners.put(pos, panel);
    }
    static void clear(Level level, BlockPos panel, Set<BlockPos> positions) {
        var owners = OWNERS.get(level);
        if (owners != null) for (var pos : positions) owners.remove(pos, panel);
    }
    static FactoryControllerPanelBlockEntity owner(Level level, BlockPos pos) {
        var panel = OWNERS.getOrDefault(level, Map.of()).get(pos);
        if (panel == null || !level.isLoaded(panel) || !level.isLoaded(pos)
                || !NetworkRegistry.registered(level.getBlockState(pos).getBlock())
                || !(level.getBlockEntity(panel) instanceof FactoryControllerPanelBlockEntity master)) return null;
        var bus = master.bus();
        return bus != null && bus.connected(pos) ? master : null;
    }
}
