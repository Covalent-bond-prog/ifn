package com.covalent.ifn.pool;

import appeng.api.networking.IGrid;
import appeng.api.networking.pathing.ControllerState;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

final class PoolEthernet {
    static List<PoolConnectorBlockEntity> members(IGrid grid) {
        if (grid == null || grid.getPathingService().getControllerState() != ControllerState.NO_CONTROLLER)
            return List.of();
        var ports = grid.getMachines(PoolConnectorBlockEntity.class);
        if (ports.isEmpty() || ports.size() > PoolControllerBlockEntity.SLOT_COUNT) return List.of();
        var ordered = ports.stream().sorted(Comparator.comparing(PoolConnectorBlockEntity::getBlockPos)).toList();
        if (!ordered.stream().allMatch(port -> port.subnet() == grid && port.getMainNode().getGrid() != grid))
            return List.of();
        if (ordered.size() == 1) return ordered;
        var head = ordered.getFirst().controller();
        if (head == null || !ordered.stream().allMatch(port -> port.controller() == head && port.inPool()))
            return List.of();
        return contiguous(ordered, PoolEthernet::adjacentPorts) ? ordered : List.of();
    }

    private static List<PoolConnectorBlockEntity> adjacentPorts(PoolConnectorBlockEntity port) {
        var node = port.localNode();
        return node.getConnections().stream().filter(edge -> edge.isInWorld())
                .map(edge -> edge.getOtherSide(node))
                .filter(other -> other.getOwner() instanceof PoolConnectorBlockEntity peer
                        && other == peer.localNode() && port.getBlockPos().distManhattan(peer.getBlockPos()) == 1)
                .map(other -> (PoolConnectorBlockEntity) other.getOwner()).toList();
    }

    static <T> boolean contiguous(List<T> ports, java.util.function.Function<T, List<T>> adjacent) {
        if (ports.size() < 2 || ports.size() > PoolControllerBlockEntity.SLOT_COUNT) return false;
        var candidates = new HashSet<>(ports);
        var visited = new HashSet<T>();
        var queue = new ArrayDeque<T>();
        queue.add(ports.getFirst());
        while (!queue.isEmpty()) {
            T port = queue.remove();
            if (!visited.add(port)) continue;
            for (T peer : adjacent.apply(port)) if (candidates.contains(peer) && !visited.contains(peer)) queue.add(peer);
        }
        return visited.size() == ports.size();
    }
}
