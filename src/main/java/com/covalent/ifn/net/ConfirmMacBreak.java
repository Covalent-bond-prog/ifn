package com.covalent.ifn.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ConfirmMacBreak(BlockPos pos, boolean held) implements CustomPacketPayload {
    public static final Type<ConfirmMacBreak> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("ifn", "mac_break_gesture"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ConfirmMacBreak> CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, ConfirmMacBreak::pos, ByteBufCodecs.BOOL, ConfirmMacBreak::held, ConfirmMacBreak::new);
    @Override public Type<ConfirmMacBreak> type() { return TYPE; }
}
