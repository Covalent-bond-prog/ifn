package com.covalent.ifn.net;

import appeng.api.networking.*;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnit;
import appeng.api.networking.energy.IAEPowerStorage;
import net.neoforged.neoforge.capabilities.Capabilities;
import com.covalent.ifn.block.NetworkRouterBlockEntity;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.*;

@EventBusSubscriber(modid = "ifn")
public final class WirelessLinks {
    private static final Set<BlockEntity> accessPoints = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<IGridNode> receivers = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<BlockEntity, Link> links = new HashMap<>();
    private static final Class<?> frequencyHost = frequencyHost();

    private static Class<?> frequencyHost() {
        if (!IfnBlocks.LIGHTNING) return null;
        try {
            return Class.forName("com.moakiee.ae2lt.api.frequency.FrequencyBindingHost");
        } catch (ClassNotFoundException absent) { return null; }
    }

    private static int frequency(Object device) {
        if (frequencyHost == null || !frequencyHost.isInstance(device)) return -1;
        try {
            return (int)frequencyHost.getMethod("getFrequencyId").invoke(device);
        } catch (ReflectiveOperationException absent) { return -1; }
    }

    private record Link(IGridNode receiver, IGridNode source, long ready, IGridConnection connection) {}
    private record Choice(BlockEntity accessPoint, IGridNode source, double distance, long delay) {}

    public static void register(BlockEntity ap) { accessPoints.add(ap); }

    public static boolean receiver(IGridNode node) {
        var be = ChannelGate.blockEntityOf(node.getOwner());
        return ChannelGate.addressEndpoint(node) && !(be instanceof NetworkRouterBlockEntity)
                && !(be instanceof appeng.blockentity.networking.ControllerBlockEntity)
                && !(be instanceof com.covalent.ifn.pool.PoolConnectorBlockEntity);
    }

    public static void track(IGridNode node) {
        if (!receiver(node)) return;
        var be = ChannelGate.blockEntityOf(node.getOwner());
        if (be.hasData(IfnAttachments.WIRELESS) && be.getData(IfnAttachments.WIRELESS)
                || frequencyHost != null && frequencyHost.isInstance(node.getOwner())) receivers.add(node);
    }

    public static boolean connected(BlockEntity be) {
        var link = links.get(be);
        return link != null && link.connection != null;
    }

    public static void disconnect(BlockEntity be) {
        var old = links.remove(be);
        if (old == null || old.connection == null) return;
        if (old.receiver.getConnections().contains(old.connection)) {
            var owner = NetworkTopology.authority(old.receiver.getGrid());
            if (!be.isRemoved() && be.getData(IfnAttachments.DHCP_LEASE)) {
                var address = be.getData(IfnAttachments.DEVICE_ADDRESS);
                if (owner != null && address.present()) owner.release(address.mac());
                be.removeData(IfnAttachments.DEVICE_ADDRESS);
                be.setChanged();
            }
            old.connection.destroy();
        }
    }

    public static void untrack(IGridNode node) {
        receivers.remove(node);
    }

    private static Choice select(IGridNode node, BlockEntity be, List<BlockEntity> online) {
        boolean card = be.hasData(IfnAttachments.WIRELESS) && be.getData(IfnAttachments.WIRELESS);
        int channel = frequency(node.getOwner());
        Choice nearest = null;
        for (var ap : online) {
            boolean sameLevel = ap.getLevel() == be.getLevel();
            double distance = sameLevel ? ap.getBlockPos().distSqr(be.getBlockPos()) : Double.MAX_VALUE;
            if (nearest != null && nearest.distance <= distance) continue;
            if (ap instanceof NetworkRouterBlockEntity router) {
                if (!sameLevel || distance > (double)router.radius() * router.radius()) continue;
                if (router.lightning() ? channel <= 0 || channel != router.frequency() : !card) continue;
                long delay = router.instant() ? 0 : 2L * (long)Math.ceil(Math.sqrt(distance));
                nearest = new Choice(ap,router.localNode(),distance,delay);
            } else if (card && ap instanceof RootControllerUnitBlockEntity root) {
                nearest = new Choice(ap,root.getMainNode().getNode(),distance,0);
            }
        }
        return nearest;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        long now = event.getServer().getTickCount();
        if (now % 10 == 0) {
            accessPoints.removeIf(BlockEntity::isRemoved);
            receivers.removeIf(n -> ChannelGate.blockEntityOf(n.getOwner()).isRemoved());
            var online = accessPoints.stream().filter(ap -> ap instanceof NetworkRouterBlockEntity router
                    ? router.localNode() != null && router.uplinkReady()
                    : ((RootControllerUnitBlockEntity)ap).globalActive())
                    .sorted(Comparator.comparing(BlockEntity::getBlockPos)).toList();
            for (var ap : online) {
                if (ap instanceof RootControllerUnitBlockEntity root) supplyPower(root);
            }
            var selected = new HashSet<BlockEntity>();
            var occupied = new HashMap<BlockEntity, Integer>();
            var candidates = new ArrayList<>(receivers);
            candidates.sort(Comparator.comparing((IGridNode n) -> !links.containsKey(ChannelGate.blockEntityOf(n.getOwner())))
                    .thenComparing(n -> ChannelGate.blockEntityOf(n.getOwner()).getBlockPos()));
            for (var node : candidates) {
                var be = ChannelGate.blockEntityOf(node.getOwner());
                if (be.isRemoved() || !node.getInWorldConnections().isEmpty()) continue;
                var old = links.get(be);
                if (node.getConnections().stream().anyMatch(c -> old == null || c != old.connection)) continue;
                var best = select(node, be, online);
                if (best == null || selected.contains(be)) continue;
                if (best.accessPoint instanceof NetworkRouterBlockEntity ap
                        && occupied.merge(ap, 1, Integer::sum) > ap.capacity()) continue;
                selected.add(be);
                if (old != null && old.source == best.source && old.receiver == node
                        && (old.connection == null || node.getConnections().contains(old.connection))) continue;
                disconnect(be);
                links.put(be,new Link(node,best.source,now + best.delay,null));
            }
            for (var be : List.copyOf(links.keySet())) if (!selected.contains(be)) disconnect(be);
        }
        for (var entry : links.entrySet()) {
            var link = entry.getValue();
            if (link.connection != null || link.ready > now || entry.getKey().isRemoved()) continue;
            if (!receivers.contains(link.receiver) || !link.receiver.getConnections().isEmpty()) continue;
            var source = ChannelGate.blockEntityOf(link.source.getOwner());
            if (source == null || source.isRemoved()) continue;
            if (source instanceof NetworkRouterBlockEntity ap && (ap.localNode() != link.source || !ap.uplinkReady())) continue;
            if (source instanceof RootControllerUnitBlockEntity root && (!root.globalActive() || root.getMainNode().getNode() != link.source)) continue;
            var connection = GridHelper.createConnection(link.source, link.receiver);
            entry.setValue(new Link(link.receiver, link.source, link.ready, connection));
        }
    }

    private static void supplyPower(RootControllerUnitBlockEntity root) {
        var main = root.getMainNode().getGrid();
        if (main == null || NetworkTopology.authority(main) != root) return;
        var energy = main.getEnergyService();
        var seen = new HashSet<BlockEntity>();
        for (var grid : NetworkTopology.reachable(main)) {
            var authority = NetworkTopology.authority(grid);
            for (var node : grid.getNodes()) {
                if (!(node instanceof appeng.me.GridNode n) || !ChannelGate.addressEndpoint(node)
                        || node.getService(IAEPowerStorage.class) != null || !node.isActive()) continue;
                var be = ChannelGate.blockEntityOf(node.getOwner());
                if (be.isRemoved() || !be.hasData(IfnAttachments.DEVICE_ADDRESS)
                        || !be.getData(IfnAttachments.DEVICE_ADDRESS).present() || !seen.add(be)
                        || ChannelGate.reason(n, authority) != ChannelGate.Deny.NONE) continue;
                var sink = be.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, be.getBlockPos(), null);
                if (sink == null || !sink.canReceive()) continue;
                int space = sink.getMaxEnergyStored() - sink.getEnergyStored();
                if (space <= 0) continue;
                int demand = sink.receiveEnergy(space, true);
                if (demand <= 0) continue;
                double drawn = energy.extractAEPower(PowerUnit.FE.convertTo(PowerUnit.AE, demand),
                        Actionable.MODULATE, PowerMultiplier.ONE);
                if (drawn <= 0) return;
                int offered = Math.min(demand, (int) PowerUnit.AE.convertTo(PowerUnit.FE, drawn));
                int received = sink.receiveEnergy(offered, false);
                double refund = drawn - PowerUnit.FE.convertTo(PowerUnit.AE, received);
                if (refund > 0) energy.injectPower(refund, Actionable.MODULATE);
            }
        }
    }

    @SubscribeEvent public static void stop(ServerStoppedEvent event) {
        accessPoints.clear();
        receivers.clear();
        links.clear();
    }
    private WirelessLinks() {}
}
