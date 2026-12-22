package com.covalent.ifn.loom.k0;

import com.covalent.ifn.loom.LoomEncoding;
import com.covalent.ifn.loom.LoomVolume;
import java.io.IOException;
import java.util.*;

final class ShellProgram {
    private enum Gate { ALWAYS, SUCCESS, FAILURE }
    private sealed interface Instruction permits Command, Jump {}
    record Command(int line, Gate gate, List<List<String>> stages, String target, boolean append) implements Instruction {}
    private static final class Jump implements Instruction {
        final boolean conditional;
        int destination;
        boolean hasElse;
        Jump(boolean conditional) { this.conditional = conditional; }
    }

    private final List<Instruction> code = new ArrayList<>();
    private int pc;
    long status;

    ShellProgram(String source) throws IOException {
        var blocks = new ArrayDeque<Jump>();
        int line = 0;
        boolean expectThen = false;
        for (var it = LoomEncoding.source(source).lines().iterator(); it.hasNext();) {
            var tokens = tokenize(it.next(), ++line);
            if (tokens.isEmpty()) continue;
            String first = tokens.getFirst();
            if (expectThen) {
                if (!tokens.equals(List.of("then"))) throw syntax(line);
                expectThen = false;
                continue;
            }
            switch (first) {
                case "if" -> {
                    if (blocks.size() == 16) throw syntax(line);
                    int end = tokens.size();
                    if (end >= 3 && tokens.subList(end - 2, end).equals(List.of(";", "then"))) end -= 2;
                    else expectThen = true;
                    chain(tokens.subList(1, end), line);
                    var jump = new Jump(true);
                    blocks.push(jump);
                    code.add(jump);
                }
                case "else", "fi" -> {
                    if (tokens.size() != 1 || blocks.isEmpty() || code.getLast() == blocks.peek()) throw syntax(line);
                    var previous = blocks.pop();
                    if (first.equals("else")) {
                        if (!previous.conditional) throw syntax(line);
                        previous.hasElse = true;
                        var jump = new Jump(false);
                        blocks.push(jump);
                        code.add(jump);
                    }
                    previous.destination = code.size();
                }
                case "then" -> throw syntax(line);
                default -> chain(tokens, line);
            }
        }
        if (code.size() > 256 || expectThen || !blocks.isEmpty()) throw syntax(line);
    }

    private static IOException syntax(int line) { return new IOException("E_SH_SYNTAX line " + line); }

    private static List<String> tokenize(String line, int number) throws IOException {
        var tokens = new ArrayList<String>();
        int start = -1;
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
                continue;
            }
            if (start < 0 && c == '#') break;
            if (Character.isWhitespace(c) || "|&;><".indexOf(c) >= 0) {
                if (start >= 0) tokens.add(line.substring(start, i));
                start = -1;
                if (!Character.isWhitespace(c)) {
                    if (c == '<') throw syntax(number);
                    if (c != ';' && i + 1 < line.length() && line.charAt(i + 1) == c) {
                        tokens.add(line.substring(i, i + 2));
                        i++;
                    } else if (c == '&') throw syntax(number);
                    else tokens.add(String.valueOf(c));
                }
            } else {
                if (start < 0) start = i;
                if (c == '\'' || c == '"') quote = c;
            }
        }
        if (quote != 0) throw syntax(number);
        if (start >= 0) tokens.add(line.substring(start));
        return tokens;
    }

    private void chain(List<String> tokens, int line) throws IOException {
        Gate gate = Gate.ALWAYS;
        var stages = new ArrayList<List<String>>();
        var words = new ArrayList<String>();
        String target = null;
        boolean append = false;
        for (int i = 0; i <= tokens.size(); i++) {
            String token = i == tokens.size() ? "" : tokens.get(i);
            switch (token) {
                case "|", "&&", "||", "" -> {
                    if (words.isEmpty() || stages.size() >= 8 || token.equals("|") && target != null) throw syntax(line);
                    stages.add(List.copyOf(words));
                    words.clear();
                    if (!token.equals("|")) {
                        if (code.size() >= 256) throw syntax(line);
                        code.add(new Command(line, gate, List.copyOf(stages), target, append));
                        gate = token.equals("&&") ? Gate.SUCCESS : Gate.FAILURE;
                        stages.clear();
                        target = null;
                        append = false;
                    }
                }
                case ">", ">>" -> {
                    if (words.isEmpty() || target != null || ++i >= tokens.size()) throw syntax(line);
                    target = tokens.get(i);
                    if ("|&;>".indexOf(target.charAt(0)) >= 0) throw syntax(line);
                    append = token.equals(">>");
                }
                case ";" -> throw syntax(line);
                default -> {
                    if (target != null) throw syntax(line);
                    words.add(token);
                }
            }
        }
    }

    Command next() {
        while (pc < code.size()) {
            var op = code.get(pc++);
            if (op instanceof Jump jump) {
                if (!jump.conditional || status != 0) pc = jump.destination;
                if (jump.conditional && !jump.hasElse) status = 0;
            } else if (op instanceof Command command) {
                if (command.gate == Gate.ALWAYS || (command.gate == Gate.SUCCESS) == (status == 0)) return command;
            }
        }
        return null;
    }

    @FunctionalInterface interface Lookup { String get(String key) throws IOException; }

    static final class Expansion {
        private final Lookup lookup;
        private int remaining;
        Expansion(Lookup lookup, int limit) {
            this.lookup = lookup;
            remaining = Math.min(limit, LoomVolume.MAX_TEXT);
        }

        String word(String raw) throws IOException {
            var result = new StringBuilder();
            char quote = 0;
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                if (quote == 0 && (c == '\'' || c == '"')) quote = c;
                else if (quote == c) quote = 0;
                else if (c == '$' && quote != '\'' && i + 1 < raw.length()) {
                    int start = i + 1;
                    char key = raw.charAt(start);
                    if ("?#0123456789".indexOf(key) >= 0) i++;
                    else if (key >= 'A' && key <= 'Z') {
                        while (i + 1 < raw.length()) {
                            char ch = raw.charAt(i + 1);
                            if (!(ch >= 'A' && ch <= 'Z' || ch >= '0' && ch <= '9' || ch == '_')) break;
                            i++;
                        }
                    } else { result.append(c); continue; }
                    result.append(lookup.get(raw.substring(start, i + 1)));
                } else result.append(c);
                if (result.length() > remaining) throw new IOException("E_NO_MEMORY");
            }
            String value = result.toString();
            remaining -= value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length + 1;
            if (remaining < 0) throw new IOException("E_NO_MEMORY");
            return value;
        }
    }
}
