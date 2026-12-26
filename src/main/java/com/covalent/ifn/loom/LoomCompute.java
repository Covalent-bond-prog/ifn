package com.covalent.ifn.loom;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.me.cluster.IAEMultiBlock;
import appeng.me.cluster.IAECluster;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import com.covalent.ifn.api.compute.ComputeProvider;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.*;

public final class LoomCompute {
    private static final String ECO = "cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster";
    private static final String QUANTUM = "net.pedroksl.advanced_ae.common.cluster.AdvCraftingCPUCluster";
    private static final List<String> KINDS = List.of("pool","neoeco","quantum","ae2");

    public record Policy(List<String> order, boolean fallback) {
        public static Policy parse(String text) throws IOException {
            try {
                var json = JsonParser.parseString(text).getAsJsonObject();
                if (!"main".equals(json.get("network").getAsString())) throw new IllegalArgumentException();
                var order = new ArrayList<String>();
                for (var x : json.getAsJsonArray("priority")) {
                    var key = x.getAsString();
                    if (!KINDS.contains(key) || order.contains(key)) throw new IllegalArgumentException();
                    order.add(key);
                }
                var fallback = json.getAsJsonPrimitive("fallback");
                if (order.isEmpty() || !fallback.isBoolean()) throw new IllegalArgumentException();
                return new Policy(List.copyOf(order), fallback.getAsBoolean());
            } catch (RuntimeException ex) { throw new IOException("E_COMPUTE_CONFIG"); }
        }
    }

    public record Source(Object hardware, String route, String kind, long bytes, long totalBytes, int parallel,
                         long cuPerTick, long totalCuPerTick) {
        public Source(Object hardware, String route, String kind, long bytes, long totalBytes, int parallel) {
            this(hardware, route, kind, bytes, totalBytes, parallel, capacity(bytes, parallel), capacity(totalBytes, parallel));
        }

        private static long capacity(long storage, int parallel) {
            if (storage <= 0) return 0;
            long kib = Math.min(65536, 1 + (storage - 1) / 1024);
            return Math.min(65536, kib * Math.min(64L, 1L + parallel));
        }
    }

    public record Inventory(List<Source> sources, Set<String> unavailable) {
        public List<Source> select(Policy policy) {
            for (String entry : policy.order()) {
                var available = sources.stream().filter(s -> entry.equals(s.route()) && s.cuPerTick() > 0).toList();
                if (!available.isEmpty() || !policy.fallback()) return available;
            }
            return List.of();
        }
    }

    public record Meter(long capacity, long reserved, long scripts) {
        public long used() { return reserved + scripts; }
    }

    public static Meter meter(net.minecraft.server.MinecraftServer server, List<Source> sources) {
        long capacity = 0, available = 0;
        for (var source : sources) {
            capacity += source.totalCuPerTick();
            available += source.cuPerTick();
        }
        return new Meter(capacity, capacity - available, LoomBudget.peak(server, sources));
    }

    public static List<Source> pooledSources(Iterable<com.covalent.ifn.pool.PoolConnectorBlockEntity> connectors) {
        var sources = new ArrayList<Source>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());
        var issues = new TreeSet<String>();
        for (var connector : connectors) {
            if (connector.onlineInPool()) scan(connector.subnet(), connector, seen, sources, issues);
        }
        return sources;
    }

    public static Inventory discover(IGrid main) {
        var sources = new ArrayList<Source>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());
        var issues = new TreeSet<String>();
        if (main != null) {
            var network = com.covalent.ifn.net.NetworkTopology.reachable(main);
            boolean aggregate = network.stream().anyMatch(segment -> segment.getMachines(
                    com.covalent.ifn.block.RootControllerUnitBlockEntity.class).stream().anyMatch(root -> root.globalActive()));
            for (var segment : aggregate ? network : Set.of(main))
            for (var head : segment.getMachines(PoolControllerBlockEntity.class)) {
                for (var remote : head.loadedConnectors()) {
                    if (remote.onlineInPool()) scan(remote.subnet(), remote, seen, sources, issues);
                }
            }
            scan(main, null, seen, sources, issues);
        }
        return new Inventory(List.copyOf(sources),Set.copyOf(issues));
    }

    private static void scan(IGrid grid, com.covalent.ifn.pool.PoolConnectorBlockEntity remote,
                             Set<Object> seen, List<Source> sources, Set<String> issues) {
        var checked = Collections.newSetFromMap(new IdentityHashMap<IAECluster,Boolean>());
        for (var n : grid.getNodes()) {
            if (remote != null) {
                var provider = n.getService(ComputeProvider.class);
                if (provider != null && allowed(n, grid, remote)) {
                    addExternal(provider, seen, sources, issues);
                    continue;
                }
            }
            if (!(n.getOwner() instanceof IAEMultiBlock<?> part)) continue;
            var cluster = part.getCluster();
            if (cluster == null || cluster.isDestroyed() || !checked.add(cluster)) continue;
            String type = cluster.getClass().getName();
            try {
                String kind;
                long bytes, totalBytes;
                int parallel;
                IGridNode anchor;
                if (cluster instanceof CraftingCPUCluster cpu) {
                    kind = "ae2";
                    anchor = cpu.getNode();
                    totalBytes = cpu.getAvailableStorage();
                    bytes = cpu.isBusy() ? 0 : totalBytes;
                    parallel = cpu.getCoProcessors();
                } else if (type.equals(ECO) || type.equals(QUANTUM)) {
                    boolean eco = type.equals(ECO);
                    kind = eco ? "neoeco" : "quantum";
                    anchor = (IGridNode) call(cluster,"getNode");
                    if (eco && !(boolean) call(cluster,"isNetworkRepresentative")) continue;
                    Object network = eco ? call(cluster,"getNetworkCluster") : null;
                    if (network != null) {
                        boolean reachable = true;
                        for (Object peer : (List<?>)call(network,"getMembers")) {
                            if (!allowed((IGridNode)call(peer,"getNode"),grid,remote)) { reachable = false; break; }
                        }
                        if (!reachable) continue;
                    }
                    bytes = (long) call(cluster,"getAvailableStorage");
                    totalBytes = eco ? (long) call(cluster,"getPooledTotalStorage") : quantumCapacity(cluster);
                    parallel = (int) call(cluster,eco ? "getPooledParallelism" : "getCoProcessors");
                } else continue;
                if (allowed(anchor,grid,remote) && seen.add(cluster))
                    sources.add(new Source(cluster,remote == null ? kind : "pool",kind,Math.max(0,bytes),Math.max(Math.max(0,bytes),totalBytes),Math.max(0,parallel)));
            } catch (ReflectiveOperationException | ClassCastException | LinkageError ex) {
                issues.add(type + " " + ex.getClass().getSimpleName());
            }
        }
    }

    static void addExternal(ComputeProvider provider, Set<Object> seen, List<Source> sources, Set<String> issues) {
        if (!seen.add(provider)) return;
        try {
            int cu = provider.offeredCuPerTick();
            if (cu > 0) sources.add(new Source(provider, "pool", "external", 0, 0, 0, cu, cu));
            if (cu < 0) issues.add(provider.getClass().getName() + " negative CU/t");
        } catch (RuntimeException | LinkageError ex) {
            issues.add(provider.getClass().getName() + " " + ex.getClass().getSimpleName());
        }
    }

    private static final Map<IAECluster, Long> QUANTUM_CAPACITY = new WeakHashMap<>();

    private static long quantumCapacity(IAECluster cluster) throws ReflectiveOperationException {
        Long cached = QUANTUM_CAPACITY.get(cluster);
        if (cached != null) return cached;
        long bytes = 0, multiplier = 0;
        var parts = cluster.getBlockEntities();
        while (parts.hasNext()) {
            var part = parts.next();
            bytes += Math.max(0L, (long) call(part, "getStorageBytes"));
            multiplier += Math.max(0, (int) call(part, "getStorageMultiplier"));
        }
        long capacity = bytes * Math.max(1L, multiplier);
        QUANTUM_CAPACITY.put(cluster, capacity);
        return capacity;
    }

    private static boolean allowed(IGridNode n, IGrid grid, com.covalent.ifn.pool.PoolConnectorBlockEntity remote) {
        return n != null && n.getGrid() == grid && n.isActive() && (remote == null || remote.admits(n));
    }

    private static Object call(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    private LoomCompute() {}
}
