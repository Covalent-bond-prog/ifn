package com.covalent.ifn.net;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RouterActionPayload(BlockPos pos, int subnet, int action, long mac, int prefix) implements CustomPacketPayload {
    public static final int ACTION_SET_SUBNET = 0;
    public static final int ACTION_CLEAR_ALL = 1;
    public static final int ACTION_RELEASE = 2;
    public static final int ACTION_AUTO_SUBNET = 3;

    public static final CustomPacketPayload.Type<RouterActionPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "router_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RouterActionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, RouterActionPayload::pos,
                    ByteBufCodecs.VAR_INT, RouterActionPayload::subnet,
                    ByteBufCodecs.VAR_INT, RouterActionPayload::action,
                    ByteBufCodecs.VAR_LONG, RouterActionPayload::mac,
                    ByteBufCodecs.VAR_INT, RouterActionPayload::prefix,
                    RouterActionPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
