package com.covalent.ifn.loom;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class LoomTextCommands {
    public static final int LIMIT = 65536;
    public static final List<String> FILTERS = List.of("grep", "head", "tail", "wc", "sort", "uniq");
    public static final List<String> UTILITIES = List.of("head.exl", "tail.exl", "wc.exl", "tree.exl",
            "cat.exl", "grep.exl", "sort.exl", "uniq.exl");
    public static final List<String> SOURCES = List.of("echo", "which", "cat", "pwd", "ps", "devices", "orders", "dmesg", "kernel");
    private LoomTextCommands() {}

    public static boolean supports(String command) {
        return SOURCES.contains(command) || FILTERS.contains(command) || LoomFileCommands.READ.contains(command);
    }

    public sealed interface Stage permits Program, Filter {}
    public record Program(String path, List<String> arguments) implements Stage {
        public Program { arguments = List.copyOf(arguments); }
    }
    public record Filter(String name, String args) implements Stage {
        public String apply(String input) throws IOException {
            if (input.length() > LIMIT) throw new IOException("E_OUTPUT_LIMIT");
            return filter(name, args, input, null);
        }
    }
    public record Pipeline(List<Stage> stages, String target, boolean append) {
        public Pipeline { stages = List.copyOf(stages); }
    }
    public static boolean program(String name) {
        return name.equals("run") || name.equals("js") || name.equals("sfm") || name.endsWith(".exl");
    }

    @FunctionalInterface public interface Reader { String read(String path) throws IOException; }
    public record Plan(String args, List<String> filters, String target, boolean append) {
        public boolean hasProgram() {
            return filters.stream().anyMatch(step -> !FILTERS.contains(step.split("\\s+", 2)[0].toLowerCase(Locale.ROOT)));
        }
        public boolean composed() { return target != null || !filters.isEmpty(); }
        public String apply(String data, MpmEnvironment env) throws IOException {
            for (String step : filters) {
                if (data.length() > LIMIT) throw new IOException("E_OUTPUT_LIMIT");
                var pair = step.split("\\s+", 2);
                String name = pair[0].toLowerCase(Locale.ROOT);
                String args = pair.length == 1 ? "" : pair[1];
                data = filter(name, env == null ? args : env.expandArguments(args), data, null);
            }
            if (data.length() > LIMIT) throw new IOException("E_OUTPUT_LIMIT");
            return data;
        }
    }

    private static int operator(String args, int start) {
        char quote = 0;
        for (int i = start; i < args.length(); i++) {
            char c = args.charAt(i);
            if (quote != 0) {
                if (quote == c) quote = 0;
            } else if (c == '\'' || c == '"') quote = c;
            else if (c == '|' || c == '>') return i;
        }
        return quote == 0 ? -1 : -2;
    }

    public record Completion(char operator, String stage) {}
    public static Completion completion(String before) {
        int last = -1, pos;
        while ((pos = operator(before, last + 1)) >= 0) last = pos;
        if (last < 0) return new Completion('\0', before);
        if (before.charAt(last) == '>') return new Completion('>', before);
        String stage = before.substring(last + 1).strip();
        return new Completion(stage.isEmpty() ? '|' : '\0', stage);
    }

    public static boolean suggestPublish(String before) {
        try {
            var words = MpmRegistry.arguments(before);
            return words.size() == 2 && words.getFirst().equalsIgnoreCase("run")
                    && (words.getLast().endsWith(".ls") || words.getLast().endsWith(".loom"));
        } catch (IOException incomplete) {
            return false;
        }
    }

    public static Plan parse(String args) throws IOException {
        return parse(args, name -> false);
    }

    public static Plan parse(String args, java.util.function.Predicate<String> command) throws IOException {
        if (args.indexOf('|') < 0 && args.indexOf('>') < 0) return new Plan(args, List.of(), null, false);
        var parts = new ArrayList<String>();
        boolean redirect = false, append = false;
        int start = 0, i;
        while ((i = operator(args, start)) >= 0) {
            if (redirect || parts.size() >= 8) throw new IOException("E_PIPE");
            parts.add(args.substring(start, i).strip());
            if (args.charAt(i) == '>') {
                redirect = true;
                append = i + 1 < args.length() && args.charAt(i + 1) == '>';
                if (append) i++;
            }
            start = i + 1;
        }
        if (i == -2) throw new IOException("E_MPM_QUOTE");
        String last = args.substring(start).strip();
        String target = null;
        if (redirect) {
            var words = MpmRegistry.arguments(last);
            if (words.size() != 1 || words.getFirst().isBlank()) throw new IOException("E_PIPE");
            target = last;
        } else parts.add(last);
        String first = parts.removeFirst();
        if (parts.size() > 7) throw new IOException("E_PIPE");
        for (String step : parts) {
            String name = step.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
            if (!FILTERS.contains(name) && !program(name) && !command.test(name)) throw new IOException("E_PIPE");
        }
        return new Plan(first, List.copyOf(parts), target, append);
    }

    private static IOException usage(String name) {
        return new IOException("E_ARITY " + switch (name) {
            case "grep" -> "grep [-invcF] <text> [file]";
            case "head", "tail" -> name + " [-n count] [file]";
            case "wc" -> "wc [-lwcm] [file]";
            case "sort" -> "sort [-ru] [file]";
            case "uniq" -> "uniq [-c] [file]";
            default -> name;
        });
    }

    public static String echo(String arg) throws IOException {
        var words = MpmRegistry.arguments(arg);
        boolean noNewline = !words.isEmpty() && words.getFirst().equals("-n");
        return String.join(" ", words.subList(noNewline ? 1 : 0, words.size())) + (noNewline ? "" : "\n");
    }

    public static String filter(String name, String args, String data, Reader reader) throws IOException {
        String allowed = switch (name) {
            case "wc" -> "lwcm";
            case "grep" -> "invcF";
            case "sort" -> "ru";
            case "uniq" -> "c";
            case "head", "tail" -> "";
            default -> throw new IOException("E_PIPE");
        };
        int count = 10, i = 0;
        var words = MpmRegistry.arguments(args);
        var flags = new HashSet<Character>();
        while (i < words.size() && words.get(i).startsWith("-") && !words.get(i).equals("-")) {
            String word = words.get(i++);
            if (word.equals("--")) break;
            if (word.equals("-n") && (name.equals("head") || name.equals("tail"))) {
                if (i == words.size()) throw usage(name);
                try { count = Integer.parseInt(words.get(i++)); }
                catch (NumberFormatException e) { throw usage(name); }
                if (count < 0) throw usage(name);
            } else for (int j = 1; j < word.length(); j++) {
                char c = word.charAt(j);
                if (allowed.indexOf(c) < 0) throw usage(name);
                flags.add(c);
            }
        }
        boolean grep = name.equals("grep");
        if (words.size() - i != (grep ? 1 : 0) + (data == null ? 1 : 0)) throw usage(name);
        if (data == null) data = reader.read(words.getLast());
        if (data.length() > LIMIT) throw new IOException("E_OUTPUT_LIMIT");
        if (name.equals("head") || name.equals("tail")) return slice(data, count, name.equals("head"));
        if (name.equals("wc")) {
            var result = new StringJoiner(" ");
            if (flags.isEmpty() || flags.contains('l')) result.add(Long.toString(data.chars().filter(c -> c == '\n').count()));
            if (flags.isEmpty() || flags.contains('w')) {
                int wordsFound = 0;
                boolean space = true;
                for (int j = 0; j < data.length(); j++) {
                    boolean next = Character.isWhitespace(data.charAt(j));
                    if (space && !next) wordsFound++;
                    space = next;
                }
                result.add(Integer.toString(wordsFound));
            }
            if (flags.contains('m')) result.add(Integer.toString(data.codePointCount(0, data.length())));
            if (flags.isEmpty() || flags.contains('c')) result.add(Integer.toString(data.getBytes(StandardCharsets.UTF_8).length));
            return result + "\n";
        }
        StringBuilder result = new StringBuilder();
        if (grep) {
            String pattern = words.get(i);
            boolean fold = flags.contains('i');
            if (fold) pattern = pattern.toLowerCase(Locale.ROOT);
            int line = 0, found = 0;
            for (var it = data.lines().iterator(); it.hasNext();) {
                String s = it.next();
                line++;
                if ((fold ? s.toLowerCase(Locale.ROOT) : s).contains(pattern) == flags.contains('v')) continue;
                found++;
                if (!flags.contains('c')) {
                    if (flags.contains('n')) result.append(line).append(':');
                    result.append(s).append('\n');
                    if (result.length() > LIMIT) throw new IOException("E_OUTPUT_LIMIT");
                }
            }
            return flags.contains('c') ? found + "\n" : result.toString();
        }
        var lines = data.lines();
        if (name.equals("sort")) lines = lines.sorted(flags.contains('r') ? Comparator.reverseOrder() : Comparator.naturalOrder());
        boolean group = name.equals("uniq") || flags.contains('u');
        var rows = lines.toList();
        for (int j = 0; j < rows.size();) {
            int first = j++;
            String row = rows.get(first);
            if (group) while (j < rows.size() && row.equals(rows.get(j))) j++;
            if (flags.contains('c')) result.append(j - first).append(' ');
            result.append(row).append('\n');
            if (result.length() > LIMIT) throw new IOException("E_OUTPUT_LIMIT");
        }
        return result.toString();
    }

    private static String slice(String data, int count, boolean head) {
        if (count == 0 || data.isEmpty()) return "";
        int pos = head ? -1 : data.length() - (data.endsWith("\n") ? 1 : 0);
        while (count-- > 0) {
            pos = head ? data.indexOf('\n', pos + 1) : data.lastIndexOf('\n', pos - 1);
            if (pos < 0) return data;
        }
        return head ? data.substring(0, pos + 1) : data.substring(pos + 1);
    }
}
