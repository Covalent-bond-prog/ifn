package com.covalent.ifn.net;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record FactoryTerminalModePayload(BlockPos pos, int mode, boolean wireless) implements CustomPacketPayload {

    public FactoryTerminalModePayload(BlockPos pos,int mode){this(pos,mode,false);}

    public static final CustomPacketPayload.Type<FactoryTerminalModePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "terminal_mode"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FactoryTerminalModePayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, FactoryTerminalModePayload::pos,
                    ByteBufCodecs.VAR_INT, FactoryTerminalModePayload::mode,
                    ByteBufCodecs.BOOL, FactoryTerminalModePayload::wireless,
                    FactoryTerminalModePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
