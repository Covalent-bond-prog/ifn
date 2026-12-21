package com.covalent.ifn.api.network;

import com.covalent.ifn.block.FactoryCableBlock;
import com.covalent.ifn.registry.IfnBlocks;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModLoader;

public final class NetworkRegistry {
    private static volatile NetworkRegistry active = new NetworkRegistry(new RegisterNetworksEvent());
    private final Map<Block, NetworkProvider> providers;
    private final Map<Block, NetworkTransmitter> transmitters;
    private final boolean plain;
    private NetworkRegistry(RegisterNetworksEvent event) {
        providers = Map.copyOf(event.providers);
        transmitters = Map.copyOf(event.transmitters);
        plain = java.util.stream.Stream.concat(providers.keySet().stream(), transmitters.keySet().stream())
                .anyMatch(b -> b.getStateDefinition().getPossibleStates().stream().anyMatch(s -> !s.hasBlockEntity()));
    }
    public static synchronized void initialize() {
        if (!active.transmitters.isEmpty()) throw new IllegalStateException("Networks already registered");
        var event = new RegisterNetworksEvent();
        for (var cable : IfnBlocks.FACTORY_CABLES) event.transmitter(cable.get(), FactoryCableBlock::connected);
        ModLoader.postEvent(event);
        active = new NetworkRegistry(event);
    }
    public static NetworkProvider provider(Block block) { return active.providers.get(block); }
    public static NetworkTransmitter transmitter(Block block) { return active.transmitters.get(block); }
    public static boolean registered(Block block) { return transmitter(block) != null || provider(block) != null; }
    public record Connection(net.minecraft.core.BlockPos panel, long routes, int usedRoutes, int channels, int usedChannels) {}
    public static java.util.Optional<Connection> connection(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        var owner = com.covalent.ifn.factory.FactoryBus.networkOwner(level, pos);
        if (owner == null) return java.util.Optional.empty();
        var bus = owner.bus();
        return java.util.Optional.of(new Connection(owner.getBlockPos(), bus.routerSlots(), bus.slotsUsed(),
                bus.channelLimit(), bus.channelsUsed()));
    }
    public static boolean hasPlainBlocks() { return active.plain; }
    public static boolean accepts(BlockState state, Direction side) {
        var wire = transmitter(state.getBlock());
        return provider(state.getBlock()) != null || wire != null && wire.connects(state, side);
    }
}
