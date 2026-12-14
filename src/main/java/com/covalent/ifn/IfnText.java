package com.covalent.ifn;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class IfnText {
    private static final JsonObject ENGLISH = load("en_us");
    private static final JsonObject CHINESE = load("zh_cn");

    private static JsonObject load(String locale) {
        String path = "/assets/ifn/lang/" + locale + ".json";
        try (var stream = IfnText.class.getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException(path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    public static String text(Player viewer, String key) {
        if (viewer != null && viewer.level().isClientSide)
            return net.minecraft.network.chat.Component.translatable(key).getString();
        boolean chinese = viewer instanceof ServerPlayer player && player.clientInformation().language().startsWith("zh");
        var value = (chinese ? CHINESE : ENGLISH).get(key);
        return value == null ? key : value.getAsString();
    }

    private IfnText() {}
}
