package com.covalent.ifn.net;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record AskRouterPayload(BlockPos pos) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<AskRouterPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "ask_router"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AskRouterPayload> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, AskRouterPayload::pos, AskRouterPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
