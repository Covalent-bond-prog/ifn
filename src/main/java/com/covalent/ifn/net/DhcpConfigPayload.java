package com.covalent.ifn.net;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DhcpConfigPayload(BlockPos pos, DhcpConfig config, String subnet, int leases, String notice,
                                boolean refresh) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<DhcpConfigPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "dhcp_config"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DhcpConfigPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, DhcpConfigPayload::pos,
                    DhcpConfig.STREAM_CODEC, DhcpConfigPayload::config,
                    ByteBufCodecs.STRING_UTF8, DhcpConfigPayload::subnet,
                    ByteBufCodecs.VAR_INT, DhcpConfigPayload::leases,
                    ByteBufCodecs.STRING_UTF8, DhcpConfigPayload::notice,
                    ByteBufCodecs.BOOL, DhcpConfigPayload::refresh,
                    DhcpConfigPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
