package com.covalent.ifn.client;

final class EditorText {
    private EditorText() {}

    static int boundary(String text, int pos, boolean forward) {
        int i = Math.clamp(pos, 0, text.length());
        if (i > 0 && i < text.length() && Character.isSurrogatePair(text.charAt(i - 1), text.charAt(i)))
            return forward ? i + 1 : i - 1;
        return i;
    }

    static String prefix(String text, int limit) {
        return text.substring(0, boundary(text, limit, false));
    }

    static boolean valid(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isSurrogate(c) && (++i == text.length() || !Character.isSurrogatePair(c, text.charAt(i))))
                return false;
        }
        return true;
    }

    static boolean fits(int length, int selected, String value, int limit) {
        return value.length() <= limit - length + selected && valid(value);
    }

    static final class Typed {
        private char high;

        void clear() { high = 0; }

        String accept(char c) {
            char saved = high;
            high = 0;
            if (Character.isHighSurrogate(c)) {
                high = c;
                return "";
            }
            if (Character.isLowSurrogate(c)) return saved == 0 ? "" : new String(new char[] {saved, c});
            return String.valueOf(c);
        }
    }

    record Word(int start, int end, String prefix) {}

    static Word word(String text, int cursor) {
        cursor = boundary(text, cursor, false);
        int start = 0, end = text.length();
        char quote = 0;
        var prefix = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
                else if (i < cursor) prefix.append(c);
            } else if (c == '"' || c == '\'') quote = c;
            else if (Character.isWhitespace(c) || c == '|' || c == '>') {
                if (i >= cursor) {
                    end = i;
                    break;
                }
                start = i + 1;
                prefix.setLength(0);
            } else if (i < cursor) prefix.append(c);
        }
        return new Word(start, end, prefix.toString());
    }

    static String shellPath(String value) {
        if (value.chars().noneMatch(c -> Character.isWhitespace(c) || "|>'\"$".indexOf(c) >= 0))
            return value;
        return "\"" + value.replace("\"", "\"'\"'\"") + "\"";
    }

    static String literal(String value, char quote) {
        return value.replace("\\", "\\\\").replace(String.valueOf(quote), "\\" + quote);
    }
}
