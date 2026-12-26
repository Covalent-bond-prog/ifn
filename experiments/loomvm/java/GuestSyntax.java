import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class GuestSyntax {
    enum Language { LS, JS, SFM }
    private record Token(String text, int line) {}
    private static final Pattern IDENTIFIER = Pattern.compile("[a-zA-Z_$][a-zA-Z_$0-9]*");
    private static final Set<String> TWO = Set.of("==", "!=", "<=", ">=", "++", "--", "+=", "-=", "*=", "/=", "&&", "||");
    private final List<Token> tokens = new ArrayList<>();
    private final Language language;
    private int position, depth;

    GuestSyntax(String source, Language language) {
        this(source, language, false);
    }

    GuestSyntax(String source, Language language, boolean development) {
        this.language = language;
        boolean sfm = language == Language.SFM;
        int line = 1;
        if (source.length() > (development ? 163_864 : 16_384)) throw error(line, "source too long");
        if (source.startsWith("\ufeff")) source = source.substring(1);
        source = source.replace("\r\n", "\n").replace('\r', '\n');
        for (int i = 0; i < source.length();) {
            int start = i;
            char c = source.charAt(i++);
            if (c == '\n') line++;
            if (Character.isWhitespace(c)) continue;
            if (source.startsWith(sfm ? "--" : "//", start)) {
                while (i < source.length() && source.charAt(i) != '\n') i++;
                continue;
            }
            if (!sfm && c == '/' && i < source.length() && source.charAt(i) == '*') {
                i++;
                while (i < source.length() && !source.startsWith("*/", i)) {
                    if (source.charAt(i++) == '\n') line++;
                }
                if (i == source.length()) throw error(line, "unfinished comment");
                i += 2;
                continue;
            }
            if (c == '"' || (!sfm && c == '\'')) {
                while (i < source.length() && source.charAt(i) != c) {
                    if (source.charAt(i) == '\\') i++;
                    if (i >= source.length() || source.charAt(i++) == '\n') throw error(line, "unfinished string");
                }
                if (i >= source.length()) throw error(line, "unfinished string");
                i++;
            } else if (identifierPart(c) && !digit(c)) {
                while (i < source.length() && identifierPart(source.charAt(i))) i++;
            } else if (digit(c)) {
                while (i < source.length() && digit(source.charAt(i))) i++;
                if (language == Language.JS) {
                    if (i < source.length() && source.charAt(i) == '.') {
                        i++;
                        while (i < source.length() && digit(source.charAt(i))) i++;
                    }
                    if (i < source.length() && (source.charAt(i) == 'e' || source.charAt(i) == 'E')) {
                        i++;
                        if (i < source.length() && "+-".indexOf(source.charAt(i)) >= 0) i++;
                        if (i == source.length() || !digit(source.charAt(i))) throw error(line, "bad exponent");
                        while (i < source.length() && digit(source.charAt(i))) i++;
                    }
                }
            } else if (language == Language.LS && (c == '<' || c == '>') && i < source.length() && source.charAt(i) == c) {
                i++;
                if (c == '>' && i < source.length() && source.charAt(i) == c) i++;
            } else if (language == Language.LS && (c == '-' || c == '=') && i < source.length() && source.charAt(i) == '>') {
                i++;
            } else if (i < source.length() && TWO.contains(source.substring(start, i + 1))) {
                i++;
                if ((c == '=' || c == '!') && i < source.length() && source.charAt(i) == '=') i++;
            }
            if (tokens.size() >= (development ? 49_152 : 2048)) throw error(line, "too many tokens");
            tokens.add(new Token(source.substring(start, i), line));
        }
        tokens.add(new Token("", line));
    }

    static boolean digit(char c) { return c >= '0' && c <= '9'; }
    private static boolean identifierPart(char c) {
        return digit(c) || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c == '_' || c == '$';
    }

    int line() { return tokens.get(position).line(); }
    String text() { return tokens.get(position).text(); }
    String ahead(int n) { return tokens.get(Math.min(position + n, tokens.size() - 1)).text(); }
    String key() { return language == Language.SFM ? text().toLowerCase(Locale.ROOT) : text(); }
    boolean ended() { return text().isEmpty(); }
    boolean quoted() { return text().startsWith("\"") || text().startsWith("'"); }
    boolean number() { return !ended() && digit(text().charAt(0)); }
    boolean newline() { return position > 0 && tokens.get(position - 1).line() < line(); }
    String pop() {
        if (ended()) throw bad("unexpected end");
        return tokens.get(position++).text();
    }
    boolean take(String token) {
        if (!key().equals(token)) return false;
        pop();
        return true;
    }
    void need(String token) {
        if (!take(token)) throw bad("expected " + token);
    }
    String identifier() {
        if (!IDENTIFIER.matcher(text()).matches()) throw bad("expected identifier");
        return pop();
    }
    String string() {
        if (!quoted()) throw bad("expected string");
        String value = text();
        try {
            String result = value.substring(1, value.length() - 1).translateEscapes();
            pop();
            return result;
        } catch (IllegalArgumentException invalid) {
            throw bad("string escape");
        }
    }
    void enter() {
        if (++depth > 32) throw bad("nesting limit");
    }
    void leave() { depth--; }
    IllegalArgumentException bad(String message) { return error(line(), message); }
    private IllegalArgumentException error(int line, String message) {
        return new IllegalArgumentException("E_" + language + " line " + line + " " + message);
    }
}
