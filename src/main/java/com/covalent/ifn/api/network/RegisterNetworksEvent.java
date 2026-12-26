package com.covalent.ifn.api.network;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.Event;

public final class RegisterNetworksEvent extends Event implements net.neoforged.fml.event.IModBusEvent {
    final Map<Block, NetworkProvider> providers = new IdentityHashMap<>();
    final Map<Block, NetworkTransmitter> transmitters = new IdentityHashMap<>();

    public void provider(Block block, NetworkProvider provider) {
        register(providers, block, provider);
    }
    public void transmitter(Block block, NetworkTransmitter transmitter) {
        register(transmitters, block, transmitter);
    }
    private static <T> void register(Map<Block,T> entries, Block block, T entry) {
        if (entries.putIfAbsent(Objects.requireNonNull(block), Objects.requireNonNull(entry)) != null)
            throw new IllegalArgumentException("Duplicate factory network registration for " + block);
    }
}
