package com.covalent.ifn.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

public record DhcpConfig(List<DhcpPool> pools, List<DhcpReservation> reservations, List<Integer> excluded) {

    public static final DhcpConfig EMPTY = new DhcpConfig(List.of(), List.of(), List.of());

    public static final StreamCodec<RegistryFriendlyByteBuf, DhcpConfig> STREAM_CODEC =
            StreamCodec.composite(
                    NetCodecs.listOf(DhcpPool.STREAM_CODEC), DhcpConfig::pools,
                    NetCodecs.listOf(DhcpReservation.STREAM_CODEC), DhcpConfig::reservations,
                    NetCodecs.listOf(ByteBufCodecs.VAR_INT), DhcpConfig::excluded,
                    DhcpConfig::new);

    public DhcpConfig {
        pools = List.copyOf(pools);
        reservations = List.copyOf(reservations);
        excluded = List.copyOf(excluded);
    }

    public boolean isEmpty() {
        return pools.isEmpty() && reservations.isEmpty() && excluded.isEmpty();
    }

    public java.util.Set<Integer> reservedIps() {
        java.util.Set<Integer> result = new java.util.HashSet<>();
        for (DhcpReservation reservation : reservations) {
            if (reservation.ip() != 0) {
                result.add(reservation.ip());
            }
        }
        return result;
    }

    public java.util.Map<Long, Integer> reservedByMac() {
        java.util.Map<Long, Integer> result = new java.util.HashMap<>();
        for (DhcpReservation reservation : reservations) {
            if (reservation.mac() != 0L && reservation.ip() != 0) {
                result.put(reservation.mac(), reservation.ip());
            }
        }
        return result;
    }
}
