package com.covalent.ifn.net;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SetDhcpPayload(BlockPos pos, DhcpConfig config) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SetDhcpPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "set_dhcp"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SetDhcpPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, SetDhcpPayload::pos,
                    DhcpConfig.STREAM_CODEC, SetDhcpPayload::config,
                    SetDhcpPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
