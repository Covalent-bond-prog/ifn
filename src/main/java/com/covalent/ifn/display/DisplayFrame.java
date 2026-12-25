package com.covalent.ifn.display;

import com.covalent.ifn.workshop.WorkshopController;
import com.covalent.ifn.workshop.WorkshopTelemetry;
import net.minecraft.network.RegistryFriendlyByteBuf;

public record DisplayFrame(String type, String item, String state, long batch, long baseline, long cost,
                           long residual, int ticks, long started, String text) {
    public static final int VRAM = 36 * 1024;
    public static final DisplayFrame EMPTY = new DisplayFrame("", "", "", 0, 0, 0, 0, 0, 0, "");

    public static DisplayFrame of(WorkshopController c) {
        return c == null || !(c.kind().simulated() || c.kind()==com.covalent.ifn.workshop.WorkshopBlock.Kind.EQUIPMENT) ? EMPTY : WorkshopTelemetry.current(c);
    }
    public boolean processing() {
        return type.equals("PROCESSING") || type.equals("PETROCHEMICAL") || type.equals("PANDORA");
    }
    public static DisplayFrame text(String text) {
        if (text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > VRAM)
            throw new IllegalArgumentException("Display exceeds 36 KiB");
        return new DisplayFrame("terminal", "", "", 0, 0, 0, 0, 0, 0, text);
    }
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(type, 20).writeUtf(item, 512).writeUtf(state, 64);
        buf.writeVarLong(batch).writeVarLong(baseline).writeVarLong(cost).writeVarLong(residual);
        buf.writeVarInt(ticks).writeVarLong(started).writeUtf(text, VRAM);
    }
    public static DisplayFrame read(RegistryFriendlyByteBuf buf) {
        return new DisplayFrame(buf.readUtf(20), buf.readUtf(512), buf.readUtf(64),
                buf.readVarLong(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(),
                buf.readVarInt(), buf.readVarLong(), buf.readUtf(VRAM));
    }
}
