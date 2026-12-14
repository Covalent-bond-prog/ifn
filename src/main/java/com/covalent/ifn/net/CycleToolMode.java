package com.covalent.ifn.net;

import com.covalent.ifn.item.NetworkToolItem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record CycleToolMode(int slot, boolean forward) implements CustomPacketPayload {
    public static final Type<CycleToolMode> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("ifn", "cycle_tool_mode"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CycleToolMode> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, CycleToolMode::slot,
                    ByteBufCodecs.BOOL, CycleToolMode::forward, CycleToolMode::new);

    @Override
    public Type<CycleToolMode> type() {
        return TYPE;
    }

    public static void receive(CycleToolMode packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            var tool = player.getMainHandItem();
            if (player.isSpectator() || player.getInventory().selected != packet.slot()
                    || !(tool.getItem() instanceof NetworkToolItem)) return;
            var mode = NetworkToolItem.cycle(tool, packet.forward());
            player.displayClientMessage(mode.label(), true);
        });
    }
}
