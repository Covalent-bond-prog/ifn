package com.covalent.ifn.net;

import appeng.api.networking.IGrid;
import appeng.api.networking.GridFlags;
import appeng.me.GridNode;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.display.DisplayHub;
import net.minecraft.world.level.block.entity.BlockEntity;
import appeng.api.networking.IGridNode;
import com.covalent.ifn.block.NetworkRouterBlockEntity;
import com.covalent.ifn.block.NetworkSwitchBlockEntity;
import com.covalent.ifn.factory.RootServerDetector;
import java.util.*;

public final class NetworkTopology {
    private static final List<Class<?>> PORT_TYPES = List.of(NetworkRouterBlockEntity.class, NetworkSwitchBlockEntity.class);

    private NetworkTopology() {}

    public static boolean localPort(IGridNode node) {
        return node.getOwner() instanceof NetworkRouterBlockEntity router && router.localNode() == node;
    }

    public static List<NetworkRouterBlockEntity> ports(IGrid grid) {
        var ports = new ArrayList<>(grid.getMachines(NetworkRouterBlockEntity.class));
        ports.addAll(grid.getMachines(NetworkSwitchBlockEntity.class));
        return ports;
    }

    public static NetworkRouterBlockEntity parent(IGrid grid) {
        NetworkRouterBlockEntity result = null;
        for (var type : PORT_TYPES) {
            for (var node : grid.getMachineNodes(type)) {
                var port = (NetworkRouterBlockEntity) node.getOwner();
                if (port.localNode() != node) continue;
                if (result != null || port.wan() == grid) return null;
                result = port;
            }
        }
        return result;
    }

    public static AddressAuthority authority(IGrid grid) {
        Set<IGrid> visited = null;
        while (grid != null) {
            var root = RootServerDetector.findRoot(grid);
            if (root != null) return root;
            var parent = parent(grid);
            if (parent == null) return null;
            if (parent.routing()) return parent;
            if (visited == null) visited = new HashSet<>();
            if (!visited.add(grid)) return null;
            grid = parent.wan();
        }
        return null;
    }

    public static boolean connected(IGrid grid) {
        var seen = new HashSet<IGrid>();
        while (grid != null && seen.add(grid)) {
            if (RootServerDetector.findRoot(grid) != null) return true;
            var parent = parent(grid);
            if (parent == null || !parent.getMainNode().isActive()) return false;
            grid = parent.wan();
        }
        return false;
    }

    public static Set<IGrid> domain(IGrid grid) {
        return traverse(grid, false);
    }

    public static Set<IGrid> reachable(IGrid grid) {
        return traverse(grid, true);
    }

    private static Set<IGrid> traverse(IGrid start, boolean routed) {
        Set<IGrid> result = new LinkedHashSet<>();
        if (start == null) return result;
        var queue = new ArrayDeque<IGrid>();
        queue.add(start);
        while (!queue.isEmpty()) {
            var grid = queue.removeFirst();
            if (!result.add(grid)) continue;
            for (var port : ports(grid)) {
                if (routed ? !port.uplinkReady() : port.routing()) continue;
                var lan = port.lan();
                if (lan == null || port.wan() == null || parent(lan) != port) continue;
                queue.add(grid == lan ? port.wan() : lan);
            }
        }
        return result;
    }

    public static Set<IGrid> downstream(NetworkRouterBlockEntity port) {
        var result = new LinkedHashSet<IGrid>();
        if (port.lan() == null || parent(port.lan()) != port) return result;
        var pending = new ArrayDeque<IGrid>();
        pending.add(port.lan());
        while (!pending.isEmpty()) {
            var segment = pending.removeFirst();
            if (!result.add(segment)) continue;
            for (var child : ports(segment)) {
                if (!child.routing() && child.wan() == segment && child.lan() != null && parent(child.lan()) == child)
                    pending.add(child.lan());
            }
        }
        return result;
    }

    public static void repath(IGrid grid) {
        for (var segment : domain(grid)) segment.getPathingService().repath();
    }

    public static List<IGridNode> admitted(NetworkRouterBlockEntity router) {
        if (!router.uplinkReady()) {
            router.setDownstreamChannels(0);
            return List.of();
        }
        var budgetOwner = router;
        var seen = new HashSet<IGrid>();
        while (budgetOwner.switching() && seen.add(budgetOwner.wan())) {
            var parent = parent(budgetOwner.wan());
            if (parent == null) break;
            budgetOwner = parent;
        }
        var result = new ArrayList<IGridNode>();
        var budget = new Budget(budgetOwner.capacity(), budgetOwner.wireless() ? 2 : 0);
        collect(budgetOwner, router, budget, new HashSet<>(), result);
        if (budgetOwner == router) router.setDownstreamChannels(budget.used);
        return result;
    }

    private static final class Budget {
        int available;
        int wired;
        int used;
        final boolean wireless;
        Budget(int available, int wired) {
            this.wireless = wired > 0;
            this.available = available;
            this.wired = wired;
        }
    }

    private static void collect(NetworkRouterBlockEntity owner, NetworkRouterBlockEntity target, Budget budget,
                                Set<IGrid> visited, List<IGridNode> result) {
        var grid = owner.lan();
        if (grid == null || !visited.add(grid)) return;
        var authority = authority(grid);
        var devices = new LinkedHashMap<BlockEntity, List<IGridNode>>();
        for (var node : grid.getNodes()) {
            if (localPort(node) || !node.hasFlag(GridFlags.REQUIRE_CHANNEL)) continue;
            var be = ChannelGate.blockEntityOf(node.getOwner());
            if (be == null || !(node instanceof GridNode n)
                    || ChannelGate.reason(n, authority) != ChannelGate.Deny.NONE) continue;
            devices.computeIfAbsent(NetworkIdentity.owner(be, node), key -> new ArrayList<>()).add(node);
        }
        var ordered = new ArrayList<>(devices.keySet());
        ordered.sort(Comparator.comparingLong(be -> be.getBlockPos().asLong()));
        for (var be : ordered) {
            if (be instanceof NetworkSwitchBlockEntity sw) {
                if (owner == target) result.addAll(devices.get(be));
                if (sw.uplinkReady()) collect(sw, target, budget, visited, result);
                continue;
            }
            int cost = be instanceof DisplayHub display ? display.factoryChannels() : 1;
            boolean wifi = WirelessLinks.connected(be);
            if (budget.wireless && !wifi && budget.wired >= cost) budget.wired -= cost;
            else if (budget.available >= cost && (!budget.wireless || wifi)) budget.available -= cost;
            else continue;
            budget.used += cost;
            if (owner == target) result.addAll(devices.get(be));
        }
        if (owner == target && owner.switching()) owner.setDownstreamChannels(result.size());
    }

    public static boolean forward(IGrid from, IGrid to, long mac, int ip) {
        if (from == to) return true;
        var paths = new LinkedHashMap<IGrid,List<NetworkRouterBlockEntity>>();
        var queue = new ArrayDeque<IGrid>();
        queue.add(from);
        paths.put(from, List.of());
        while (!queue.isEmpty()) {
            var grid = queue.removeFirst();
            for (var router : ports(grid)) {
                if (!router.uplinkReady()) continue;
                var next = router.lan() == grid ? router.wan() : router.lan();
                if (next == null || paths.containsKey(next)) continue;
                var path = new ArrayList<>(paths.get(grid));
                path.add(router);
                if (next == to) {
                    long probeMac = mac;
                    int probeIp = ip;
                    for (var hop : path) {
                        if (!hop.forward(probeMac, probeIp, true)) return false;
                        if (hop.routing()) {
                            probeMac = NetworkIdentity.mac(hop);
                            probeIp = hop.getData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS).address();
                        }
                    }
                    for (var hop : path) {
                        if (!hop.forward(mac, ip, false)) return false;
                        if (hop.routing()) {
                            ip = hop.upstreamIp();
                            mac = NetworkIdentity.mac(hop);
                        }
                    }
                    return true;
                }
                paths.put(next, path);
                queue.add(next);
            }
        }
        return false;
    }

    public static int freeSubnet(NetworkRouterBlockEntity router) {
        var segments = reachable(router.wan());
        var used = new HashSet<AddressAuthority>();
        for (var grid : segments) {
            var root = RootServerDetector.findRoot(grid);
            if (root != null) used.add(root);
            used.addAll(ports(grid));
        }
        used.remove(router);
        for (int octet = 1; octet < 256; octet++) {
            int base = (10 << 24) | (octet << 16);
            if (used.stream().noneMatch(a -> a.subnetRaw() != 0 &&
                    DeviceAddress.sameSubnet(a.subnetRaw(), base, Math.min(16, a.prefixLength())))) return base;
        }
        return 0;
    }
}
