package com.covalent.ifn.loom;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

public final class LoomEncoding {
    private LoomEncoding() {}

    public static boolean valid(CharSequence text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isHighSurrogate(ch)) {
                if (++i == text.length() || !Character.isLowSurrogate(text.charAt(i))) return false;
            } else if (Character.isLowSurrogate(ch)) return false;
        }
        return true;
    }

    public static void require(CharSequence text) throws IOException {
        if (!valid(text)) throw new IOException("E_ENCODING");
    }

    static String decode(byte[] bytes) throws IOException {
        try { return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString(); }
        catch (CharacterCodingException malformed) { throw new IOException("E_ENCODING", malformed); }
    }

    public static String source(String text) {
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    public static String prefix(String text, int limit) {
        if (text.length() <= limit) return text;
        if (limit > 0 && Character.isHighSurrogate(text.charAt(limit - 1))) limit--;
        return text.substring(0, limit);
    }

    public static String suffix(String text, int limit) {
        if (text.length() <= limit) return text;
        int start = text.length() - limit;
        if (limit > 0 && Character.isLowSurrogate(text.charAt(start))) start++;
        return text.substring(start);
    }
}
