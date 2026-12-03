package com.covalent.ifn.net;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public record RouterConfigPayload(BlockPos pos, int subnet, int prefix, int capacity,
                                  List<RouterLease> leases, String notice)
        implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RouterConfigPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "router_config"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RouterConfigPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, RouterConfigPayload::pos,
                    ByteBufCodecs.VAR_INT, RouterConfigPayload::subnet,
                    ByteBufCodecs.VAR_INT, RouterConfigPayload::prefix,
                    ByteBufCodecs.VAR_INT, RouterConfigPayload::capacity,
                    NetCodecs.listOf(RouterLease.STREAM_CODEC), RouterConfigPayload::leases,
                    ByteBufCodecs.STRING_UTF8, RouterConfigPayload::notice,
                    RouterConfigPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
