package com.covalent.ifn.net;

import com.covalent.ifn.menu.FactoryLoomShellMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ShellViewPayload(int menu, String page, String file, String input, String draft,
                               int caret, int topLine, int scroll) implements CustomPacketPayload {
    public static final Type<ShellViewPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("ifn", "shell_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShellViewPayload> CODEC = StreamCodec.of(
            (buf, v) -> {
                buf.writeVarInt(v.menu); buf.writeUtf(v.page, 36); buf.writeUtf(v.file, 256);
                buf.writeUtf(v.input, 512); buf.writeUtf(v.draft, 12000);
                buf.writeVarInt(v.caret); buf.writeVarInt(v.topLine); buf.writeVarInt(v.scroll);
            }, buf -> new ShellViewPayload(buf.readVarInt(), buf.readUtf(36), buf.readUtf(256), buf.readUtf(512),
                    buf.readUtf(12000), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

    public static void receive(ShellViewPayload view, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player().containerMenu instanceof FactoryLoomShellMenu shell && shell.containerId == view.menu)
                shell.rememberView(view);
        });
    }

    @Override public Type<ShellViewPayload> type() { return TYPE; }
}
