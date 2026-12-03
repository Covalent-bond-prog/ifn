package com.covalent.ifn.net;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record AskDhcpPayload(BlockPos pos) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<AskDhcpPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "ask_dhcp"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AskDhcpPayload> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, AskDhcpPayload::pos, AskDhcpPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
