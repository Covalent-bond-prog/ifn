package com.covalent.ifn.pool;

import appeng.api.ids.AEComponents;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.core.definitions.AEItems;
import com.covalent.ifn.IfnMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@EventBusSubscriber(modid = IfnMod.MODID)
public final class PoolQuantumLink {
    public enum State { EMPTY, INCOMPLETE, NO_FREQUENCY, WAITING, LINKED, CONFLICT, WIRED }

    private static final Map<MinecraftServer, Registry> SERVERS = new HashMap<>();
    private static final class Registry {
        final Map<Long, Frequency> frequencies = new HashMap<>();
        final Set<Frequency> pending = new HashSet<>();
        final Set<Frequency> waitingOnWire = new HashSet<>();
    }

    private final AENetworkedBlockEntity host;
    private Frequency frequency;

    PoolQuantumLink(AENetworkedBlockEntity host) {
        this.host = host;
    }

    void update(ItemStack card, ItemStack singularity) {
        if (!(host.getLevel() instanceof ServerLevel level) || host.isRemoved() || !host.getMainNode().isReady()) return;
        long id = idOf(card, singularity);
        if (frequency != null && frequency.id == id) return;
        remove();
        if (id == 0) return;
        Registry registry = SERVERS.computeIfAbsent(level.getServer(), ignored -> new Registry());
        frequency = registry.frequencies.computeIfAbsent(id, key -> new Frequency(registry, key));
        frequency.disconnect();
        frequency.ends.add(this);
        registry.pending.add(frequency);
    }

    private static long idOf(ItemStack card, ItemStack singularity) {
        return PoolControllerBlockEntity.detectModePublic(card) == PoolControllerBlockEntity.SlotMode.QUANTUM
                && singularity.is(AEItems.QUANTUM_ENTANGLED_SINGULARITY.asItem())
                ? singularity.getOrDefault(AEComponents.ENTANGLED_SINGULARITY_ID, 0L) : 0;
    }

    void remove() {
        if (frequency == null) return;
        var old = frequency;
        old.disconnect();
        frequency = null;
        old.ends.remove(this);
        if (old.ends.isEmpty()) {
            old.registry.frequencies.remove(old.id);
            old.registry.pending.remove(old);
            old.registry.waitingOnWire.remove(old);
        } else {
            old.registry.pending.add(old);
        }
    }

    void reconsider() {
        if (frequency != null) {
            frequency.disconnect();
            frequency.registry.pending.add(frequency);
        }
    }

    State state(ItemStack card, ItemStack singularity) {
        if (frequency == null) {
            if (PoolControllerBlockEntity.detectModePublic(card) != PoolControllerBlockEntity.SlotMode.QUANTUM)
                return singularity.isEmpty() ? State.EMPTY : State.INCOMPLETE;
            return singularity.isEmpty() ? State.INCOMPLETE : State.NO_FREQUENCY;
        }
        if (frequency.conflicted()) return State.CONFLICT;
        if (frequency.connection != null) return State.LINKED;
        for (var end : frequency.ends) {
            if (end.host instanceof PoolConnectorBlockEntity c && c.wiredControllerPos() != null) return State.WIRED;
        }
        return State.WAITING;
    }

    PoolConnectorBlockEntity connector() {
        return frequency == null ? null : frequency.connector;
    }

    PoolControllerBlockEntity controller() {
        return frequency == null ? null : frequency.controller;
    }

    private static final class Frequency {
        final Registry registry;
        final long id;
        final Set<PoolQuantumLink> ends = new HashSet<>();
        IGridConnection connection;
        boolean ownsConnection;
        PoolConnectorBlockEntity connector;
        PoolControllerBlockEntity controller;

        Frequency(Registry registry, long id) {
            this.registry = registry;
            this.id = id;
        }

        boolean conflicted() {
            if (ends.size() < 2) return false;
            if (ends.size() > 2) return true;
            var pair = ends.iterator();
            return (pair.next().host instanceof PoolConnectorBlockEntity)
                    == (pair.next().host instanceof PoolConnectorBlockEntity);
        }

        void connect() {
            registry.waitingOnWire.remove(this);
            if (connection != null || ends.size() != 2 || conflicted()) return;
            var pair = ends.iterator();
            var first = pair.next().host;
            var second = pair.next().host;
            var remote = first instanceof PoolConnectorBlockEntity c ? c : (PoolConnectorBlockEntity) second;
            var head = first instanceof PoolControllerBlockEntity h ? h : (PoolControllerBlockEntity) second;
            var a = remote.getMainNode().getNode();
            var b = head.getMainNode().getNode();
            if (a == null || b == null) return;
            if (remote.hasWiredClaim()) {
                registry.waitingOnWire.add(this);
                return;
            }
            IGridConnection edge = null;
            for (var existing : a.getConnections()) {
                if (existing.getOtherSide(a) == b) {
                    edge = existing;
                    break;
                }
            }
            ownsConnection = edge == null;
            connection = ownsConnection ? GridHelper.createConnection(a, b) : edge;
            controller = head;
            connector = remote;
            remote.getMainNode().setIdlePowerUsage(PoolConnectorBlockEntity.IDLE_POWER + 22);
            a.getGrid().getPathingService().repath();
        }

        void disconnect() {
            if (connection == null) return;
            var edge = connection;
            var node = connector.getMainNode();
            connection = null;
            connector = null;
            controller = null;
            if (node.isReady()) node.setIdlePowerUsage(PoolConnectorBlockEntity.IDLE_POWER);
            if (ownsConnection && edge.a().getConnections().contains(edge)) edge.destroy();
            else if (node.isReady()) node.getGrid().getPathingService().repath();
        }
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        var registry = SERVERS.get(event.getServer());
        if (registry == null) return;
        if (event.getServer().getTickCount() % 40 == 0) registry.pending.addAll(registry.waitingOnWire);
        if (registry.pending.isEmpty()) return;
        var pending = Set.copyOf(registry.pending);
        registry.pending.clear();
        for (var frequency : pending) frequency.connect();
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var registry = SERVERS.get(level.getServer());
        if (registry == null) return;
        for (var frequency : Set.copyOf(registry.frequencies.values())) {
            for (var end : Set.copyOf(frequency.ends)) {
                if (end.host.getLevel() == level) end.remove();
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        SERVERS.remove(event.getServer());
    }
}
