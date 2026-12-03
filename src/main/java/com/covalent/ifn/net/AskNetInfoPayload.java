package com.covalent.ifn.net;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record AskNetInfoPayload(BlockPos pos, int part) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<AskNetInfoPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "ask_net_info"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AskNetInfoPayload> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, AskNetInfoPayload::pos,
                    net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AskNetInfoPayload::part, AskNetInfoPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
