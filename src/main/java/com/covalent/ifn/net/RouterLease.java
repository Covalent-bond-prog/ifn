package com.covalent.ifn.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record RouterLease(int ip, long mac) {

    public static final StreamCodec<RegistryFriendlyByteBuf, RouterLease> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, RouterLease::ip,
                    ByteBufCodecs.VAR_LONG, RouterLease::mac,
                    RouterLease::new);

    public String ipText() {
        return DeviceAddress.text(ip);
    }

    public String macText() {
        return DeviceAddress.macText(mac);
    }
}
