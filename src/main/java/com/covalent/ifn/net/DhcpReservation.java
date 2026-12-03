package com.covalent.ifn.net;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record DhcpReservation(int ip, long mac) {

    public static final Codec<DhcpReservation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("ip").forGetter(DhcpReservation::ip),
            Codec.LONG.fieldOf("mac").forGetter(DhcpReservation::mac)
    ).apply(instance, DhcpReservation::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, DhcpReservation> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, DhcpReservation::ip,
                    ByteBufCodecs.VAR_LONG, DhcpReservation::mac,
                    DhcpReservation::new);

    public boolean empty() {
        return ip == 0 && mac == 0L;
    }

    public String ipText() {
        return DeviceAddress.text(ip);
    }

    public String macText() {
        return DeviceAddress.macText(mac);
    }
}
