package com.covalent.ifn.net;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.me.pathfinding.IPathItem;
import java.util.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "ifn")
public final class BridgeChannels {
    private static final Map<IGrid, Map<IPathItem, Integer>> borrowed = new IdentityHashMap<>();

    public static boolean acquire(IGridNode start, boolean simulate) {
        var path = new LinkedHashMap<IPathItem,Integer>();
        IPathItem item = (IPathItem)start;
        while (item != null && !path.containsKey(item)) {
            if (item instanceof IGridNode node && node.getOwner() instanceof appeng.blockentity.networking.ControllerBlockEntity) break;
            int used = item instanceof IGridNode node ? node.getUsedChannels()
                    : ((appeng.api.networking.IGridConnection)item).getUsedChannels();
            if (used >= item.getMaxChannels()) return false;
            path.put(item, used);
            if (item instanceof IGridNode node && node.getConnections().isEmpty()) break;
            item = item.getControllerRoute();
        }
        if (!simulate) path.forEach((part, count) -> {
            borrowed.computeIfAbsent(start.getGrid(), grid -> new IdentityHashMap<>()).merge(part, 1, Integer::sum);
            part.setAdHocChannels(count + 1);
            part.finalizeChannels();
        });
        return true;
    }

    public static void forget(IGrid grid) {
        borrowed.remove(grid);
    }

    @SubscribeEvent
    public static void reset(ServerTickEvent.Post event) {
        if (borrowed.isEmpty()) return;
        var pending = List.copyOf(borrowed.values());
        borrowed.clear();
        for (var path : pending) path.forEach((part, count) -> {
            int used = part instanceof IGridNode node ? node.getUsedChannels()
                    : ((appeng.api.networking.IGridConnection)part).getUsedChannels();
            if (used <= count) return;
            part.setAdHocChannels(used - count);
            part.finalizeChannels();
        });
    }
    private BridgeChannels() {}
}
