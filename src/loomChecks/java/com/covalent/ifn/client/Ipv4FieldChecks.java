package com.covalent.ifn.client;

import appeng.client.gui.style.ScreenStyle;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.network.chat.Component;

public final class Ipv4FieldChecks {
    public static void run() throws Exception {
        try (var stream = Ipv4FieldChecks.class.getResourceAsStream("/assets/ae2/screens/ifn_router.json");
             var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            var style = ScreenStyle.GSON.fromJson(reader, ScreenStyle.class);
            var field = new Ipv4Field(style, null, 0, 0, 104, Component.literal("IPv4"), "", s -> {});
            field.setFocused(true);
            type(field, "192.168.1.25");
            expect(field.complete() && field.getValue().equals("192.168.1.25"));
            var next = new Ipv4Field(style, null, 0, 0, 104, Component.literal("IPv4"), "", s -> {});
            next.setFocused(true);
            type(next, "256x");
            expect(next.getValue().equals("25...") && !next.complete());
            type(next, "5.0.1.255");
            expect(next.getValue().equals("255.0.1.255"));
            next.setValue("10..2.");
            expect(!next.complete() && next.getValue().equals("10..2."));
            var existing = new Ipv4Field(style, null, 0, 0, 104, Component.literal("IPv4"), "1.2.3.4", s -> {});
            existing.setFocused(true);
            existing.charTyped('.', 0);
            type(existing, "255.199.0");
            expect(existing.getValue().equals("1.255.199.0"));
        }
    }

    private static void type(Ipv4Field field, String text) {
        for (char c : text.toCharArray()) field.charTyped(c, 0);
    }

    private static void expect(boolean ok) { if (!ok) throw new AssertionError("IPv4 field editing"); }
}
