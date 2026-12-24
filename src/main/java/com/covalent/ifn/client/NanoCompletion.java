package com.covalent.ifn.client;

import com.covalent.ifn.loom.EditorDeviceInfo;
import com.covalent.ifn.loom.LoomBuiltins;

import java.util.*;
import java.util.regex.*;

final class NanoCompletion {
    record Choice(String value, String help, String detail) {}

    enum Mode {
        NONE,
        CODE,
        DEVICE,
        FACE,
        SLOT,
        RESOURCE,
        PATH
    }

    record Context(
            Mode mode,
            String selector,
            String face,
            String prefix,
            String resource,
            int start,
            int end) {}

    private record Def(String kind, String type, String selector, String face, String signature) {}

    private record Lex(String value, int start, int end) {}

    private static final String IDENT = "[A-Za-z_$][A-Za-z_$0-9]*";
    private static final String QUOTE = "['\"]";
    private static final Pattern TOKENS =
            Pattern.compile(
                    "//[^\\n]*|/\\*[\\s\\S]*?(?:\\*/|\\z)|\"(?:\\\\.|[^\"\\\\\\n])*+(?:\"|$)"
                            + "|'(?:\\\\.|[^'\\\\\\n])*+(?:'|$)|"
                            + IDENT
                            + "|\\d+|\\S",
                    Pattern.MULTILINE);
    private static final Pattern ROOT = Pattern.compile("^(" + IDENT + ")");
    private static final Pattern BIND =
            Pattern.compile("\\bbind(?:All)?\\s*\\(\\s*" + QUOTE + "([^'\"\\n]*)" + QUOTE);
    private static final Pattern SELECT =
            Pattern.compile("\\bbind(?:All)?\\s*\\(\\s*" + QUOTE + "([^'\"\\n]*)$");
    private static final Pattern ACCESS =
            Pattern.compile("\\.(side|slot)\\s*\\(\\s*(['\"]?)([a-z0-9]*)$");
    private static final Pattern FACE =
            Pattern.compile(
                    "\\.side\\s*\\(\\s*" + QUOTE + "(north|south|east|west|up|down)" + QUOTE);
    private static final Map<String, List<String>> MEMBERS =
            Map.ofEntries(
                    Map.entry(
                            "device",
                            List.of(
                                    "ip", "name", "type", "online", "cap", "process", "input",
                                    "output")),
                    Map.entry("devices", List.of("one", "at", "count", "empty", "length")),
                    Map.entry("port", List.of("side", "slot", "count", "free", "capacity")),
                    Map.entry("process", List.of("busy", "done")),
                    Map.entry("me", List.of("count", "has")),
                    Map.entry("vm", List.of("alloc", "address", "free", "readU8", "writeU8")),
                    Map.entry("net", List.of("listen", "connect", "send", "receive", "sender", "request")),
                    Map.entry("fs", List.of("read", "exists", "list", "entries", "write", "isDir", "size", "mkdir", "copy", "move", "remove")),
                    Map.entry("lines", List.of("endOfLine", "nextLine", "put", "prefix", "row", "flush")),
                    Map.entry("system_time", List.of("tick", "day")),
                    Map.entry("system_process", List.of("pid", "list", "send", "receive", "sender", "argc", "argv", "cwd", "stdin", "write", "resolve")),
                    Map.entry("system_device", List.of("bind", "bindAll", "name", "type", "count", "size", "at", "one", "online", "cap", "free", "capacity", "busy", "done")),
                    Map.entry("ae2", List.of("count", "has", "orders", "craft", "poll")),
                    Map.entry("env", List.of("get")),
                    Map.entry("server", List.of("handle", "serve")),
                    Map.entry("session", List.of("request", "close")),
                    Map.entry("transfer", List.of("item", "fluid", "chemical", "energy")),
                    Map.entry("sequence", List.of("faces", "physical", "available", "put", "take")),
                    Map.entry("pattern_provider", List.of("provide", "requires", "held", "Order")),
                    Map.entry("Order", List.of("id", "target", "input", "output")));
    private static final List<String> LIBS =
            List.of("std/net", "std/env", "std/transfer", "std/sequence", "std/pattern_provider",
                    "std/fs", "std/lines", "std/time", "std/process", "std/device", "std/ae2");
    private final LinkedHashMap<String, Def> symbols = new LinkedHashMap<>();
    private final Map<String, List<String>> classes = new HashMap<>();
    private final Map<String, Def> methods = new HashMap<>();
    private final Set<Integer> methodDeclarations = new HashSet<>();
    private final List<Lex> tokens = new ArrayList<>();
    private final List<Lex> comments = new ArrayList<>();
    private final String text;
    private final int caret;
    final Context context;
    final Context preview;

    NanoCompletion(String text, int caret) {
        this.text = text;
        this.caret = EditorText.boundary(text, caret, false);
        var m = TOKENS.matcher(text);
        while (m.find()) {
            var token = new Lex(m.group(), m.start(), m.end());
            if (token.value.startsWith("//") || token.value.startsWith("/*")) comments.add(token);
            else tokens.add(token);
        }
        index();
        context = context();
        preview = previewContext();
    }

    private String t(int i) {
        return i >= 0 && i < tokens.size() ? tokens.get(i).value : "";
    }

    private static boolean quoted(String token) {
        return !token.isEmpty() && (token.charAt(0) == '\'' || token.charAt(0) == '"');
    }

    private boolean identifier(String value) {
        return !value.isEmpty() && Character.isJavaIdentifierStart(value.charAt(0));
    }

    private int closing(int i, String left, String right) {
        int depth = 0;
        for (int j = i; j < tokens.size(); j++) {
            if (t(j).equals(left)) depth++;
            if (t(j).equals(right) && --depth == 0) return j;
        }
        return tokens.size();
    }

    private int expressionEnd(int i) {
        int limit = i;
        while (limit < tokens.size()
                && !Set.of(";", "}", "let", "const", "return").contains(t(limit))
                && (limit == i
                        || text.indexOf('\n', tokens.get(limit - 1).end, tokens.get(limit).start)
                                < 0)) limit++;
        return limit == i ? tokens.get(i).start : tokens.get(limit - 1).end;
    }

    private Def functionHelp(int nameIndex, int lastParam) {
        String signature = text.substring(tokens.get(nameIndex).start, tokens.get(lastParam).end);
        int start = Set.of("function", "fn").contains(t(nameIndex - 1)) ? nameIndex - 1 : nameIndex;
        for (var comment : comments.reversed()) {
            if (comment.end > tokens.get(start).start) continue;
            if (text.substring(comment.end, tokens.get(start).start).isBlank()) {
                String doc =
                        comment.value
                                .replaceFirst("^/[/\\*]+", "")
                                .replaceFirst("\\*/$", "")
                                .replaceAll("(?m)^\\s*\\* ?", "")
                                .strip();
                if (!doc.isEmpty())
                    return new Def(
                            "documented",
                            "",
                            "",
                            "",
                            signature + "\n" + EditorText.prefix(doc, 320));
            }
            break;
        }
        int body = lastParam + 1;
        if (t(body).equals("-") && t(body + 1).equals(">")) body += 3;
        if (t(body).equals("{") && t(body + 1).equals("return") && body + 2 < tokens.size()) {
            String expression = text.substring(tokens.get(body + 2).start, expressionEnd(body + 2));
            if (!expression.isBlank()) {
                String key =
                        t(body + 3).equals("+")
                                        && (t(body + 5).equals(";") || t(body + 5).equals("}"))
                                ? "addition"
                                : "returns";
                return new Def(
                        key,
                        "",
                        "",
                        "",
                        signature
                                + "\nreturn "
                                + EditorText.prefix(expression, 200));
            }
        }
        return new Def("function", "", "", "", signature);
    }

    private void index() {
        var scopes = new ArrayDeque<Map<String, Def>>();
        scopes.push(new LinkedHashMap<>());
        var parameters = new HashMap<Integer, Map<String, Def>>();
        for (int i = 0; i < tokens.size() && tokens.get(i).start < caret; i++) {
            String word = t(i), name = t(i + 1);
            if (word.equals("{")) {
                scopes.push(new LinkedHashMap<>(parameters.getOrDefault(i, Map.of())));
                continue;
            }
            if (word.equals("}")) {
                if (scopes.size() > 1) scopes.pop();
                continue;
            }
            if (word.equals("import")
                    && quoted(name)
                    && name.charAt(name.length() - 1) == name.charAt(0)
                    && name.length() > 1) {
                String path = name.substring(1, name.length() - 1);
                String type = path.substring(path.lastIndexOf('/') + 1);
                String alias = t(i + 2).equals("as") ? t(i + 3) : type.split("\\.", 2)[0];
                if (Set.of("std/process", "std/device", "std/time").contains(path)) type = "system_" + type;
                scopes.peek().put(alias, new Def("library", type, "", "", ""));
                continue;
            }
            if (word.equals("class") && identifier(name)) {
                int start = i + 2;
                if (!t(start).equals("{")) continue;
                int end = closing(start, "{", "}");
                var members = new ArrayList<String>();
                for (int j = start + 1; j < end; j++) {
                    if (identifier(t(j)) && t(j + 1).equals("(")) {
                        members.add(t(j));
                        methodDeclarations.add(j);
                        int lastParam = closing(j + 1, "(", ")");
                        if (lastParam < end)
                            methods.put(name + "." + t(j), functionHelp(j, lastParam));
                    }
                    if (t(j).equals("{")) {
                        int stop = closing(j, "{", "}");
                        for (int k = j + 1; k < stop; k++)
                            if (t(k).equals("this") && t(k + 1).equals(".") && identifier(t(k + 2)))
                                members.add(t(k + 2));
                        j = stop;
                    }
                }
                classes.put(name, members);
                scopes.peek().put(name, new Def("class", name, "", "", name));
                parameters.put(start, Map.of("this", new Def("object", name, "", "", name)));
                continue;
            }
            if (word.equals("catch")
                    && t(i + 1).equals("(")
                    && identifier(t(i + 2))
                    && t(i + 4).equals("{"))
                parameters.put(i + 4, Map.of(t(i + 2), new Def("parameter", "", "", "", "catch")));
            if (identifier(word)
                    && t(i + 1).equals("(")
                    && (Set.of("function", "fn").contains(t(i - 1))
                            || methodDeclarations.contains(i))) {
                int end = closing(i + 1, "(", ")");
                if (end >= tokens.size()) continue;
                String sig = text.substring(tokens.get(i).start, tokens.get(end).end);
                if (Set.of("function", "fn").contains(t(i - 1)))
                    scopes.peek().put(word, functionHelp(i, end));
                var params = new LinkedHashMap<String, Def>();
                for (int j = i + 2; j < end; j++)
                    if ((j == i + 2 || t(j - 1).equals(",")) && identifier(t(j)))
                        params.put(
                                t(j),
                                new Def(
                                        "parameter",
                                        t(j + 1).equals(":") && t(j + 4).equals("Order")
                                                ? "Order"
                                                : "",
                                        "",
                                        "",
                                        sig));
                int body = end + 1;
                while (body < tokens.size() && !Set.of("{", ";", "}").contains(t(body))) body++;
                if (t(body).equals("{")) parameters.put(body, params);
            }
            if ((word.equals("let") || word.equals("const") || word.equals("param"))
                    && identifier(name)
                    && tokens.get(i + 1).end <= caret) {
                String expr = "";
                if (t(i + 2).equals("=") && i + 3 < tokens.size())
                    expr = text.substring(tokens.get(i + 3).start, expressionEnd(i + 3));
                var visible = new LinkedHashMap<String, Def>();
                scopes.descendingIterator().forEachRemaining(visible::putAll);
                Def def = infer(expr, visible);
                if (t(i + 3).equals("{")) {
                    var fields = new ArrayList<String>();
                    int end = closing(i + 3, "{", "}");
                    for (int j = i + 4; j < end; j++) {
                        if (identifier(t(j)) && t(j + 1).equals(":")) fields.add(t(j));
                        if (t(j).equals("{")) j = closing(j, "{", "}");
                        else if (t(j).equals("[")) j = closing(j, "[", "]");
                    }
                    String type = name + "@" + i;
                    classes.put(type, fields);
                    def = new Def("object", type, "", "", "");
                }
                scopes.peek().put(name, def);
            }
        }
        scopes.descendingIterator().forEachRemaining(symbols::putAll);
    }

    private static Def infer(String expression, Map<String, Def> visible) {
        var bind = BIND.matcher(expression);
        String selector = bind.find() ? bind.group(1) : "";
        var root = ROOT.matcher(expression);
        Def base = root.find() ? visible.get(root.group(1)) : null;
        String type = base == null ? "" : base.type, face = base == null ? "up" : base.face;
        if (selector.isEmpty() && base != null) selector = base.selector;
        if (expression.startsWith("new "))
            type = expression.substring(4).strip().split("[^A-Za-z_0-9]", 2)[0];
        else if (expression.contains(".input")
                || expression.contains(".output")
                || expression.contains(".side(")
                || expression.contains(".slot(")) type = "port";
        else if (expression.contains(".one(") || expression.contains(".at(")) type = "device";
        else if (expression.startsWith("bind(") || expression.startsWith("bindAll("))
            type = "devices";
        else if (expression.contains(".listen(")) type = "server";
        else if (expression.contains(".connect(")) type = "session";
        if (expression.contains(".output")) face = "down";
        else if (expression.contains(".input")) face = "up";
        var direction = FACE.matcher(expression);
        while (direction.find()) face = direction.group(1);
        if (expression.stripTrailing().endsWith(".process")) type = "process";
        return new Def(
                "variable",
                type,
                selector,
                face,
                EditorText.prefix(expression, 160));
    }

    private int previousToken(int offset) {
        int i = tokens.size() - 1;
        while (i >= 0 && tokens.get(i).end > offset) i--;
        return i;
    }

    private String receiverAt(int offset) {
        int last = previousToken(offset);
        int first = last;
        while (first >= 0) {
            if (t(first).equals(")")) {
                int depth = 1;
                while (--first >= 0 && depth > 0) {
                    if (t(first).equals(")")) depth++;
                    if (t(first).equals("(")) depth--;
                    if (depth == 0) break;
                }
                first--;
            }
            if (!identifier(t(first))) return "";
            if (!t(first - 1).equals(".")) break;
            first -= 2;
        }
        return first < 0 ? "" : text.substring(tokens.get(first).start, tokens.get(last).end);
    }

    private Context previewContext() {
        if (context.mode != Mode.CODE) return context;
        int end = previousToken(caret);
        if (!t(end).equals(")") || text.substring(tokens.get(end).end, caret).contains("\n"))
            return context;
        String method = t(end - 3), literal = t(end - 1);
        if (!t(end - 2).equals("(")
                || !quoted(literal)
                || literal.charAt(literal.length() - 1) != literal.charAt(0)
                || literal.length() < 2) return context;
        String value = literal.substring(1, literal.length() - 1);
        if (method.equals("bind") || method.equals("bindAll"))
            return new Context(Mode.DEVICE, value, "", value, "", caret, caret);
        if (method.equals("side") && t(end - 4).equals(".")) {
            var ref = infer(receiverAt(tokens.get(end - 4).start), symbols);
            return new Context(Mode.FACE, ref.selector, value, value, "", caret, caret);
        }
        return context;
    }

    private Context context() {
        for (var comment : comments)
            if (comment.start < caret
                    && caret <= comment.end
                    && !(caret == comment.end && comment.value.endsWith("*/")))
                return range(Mode.NONE, "", "", "", "", caret, false);
        String before = text.substring(0, caret);
        int previous = previousToken(caret);
        if (t(previous).equals("(")
                && Set.of("bind", "bindAll").contains(t(previous - 1))
                && before.substring(tokens.get(previous).end).isBlank())
            return range(Mode.DEVICE, "", "", "", "", caret, false);
        var device = SELECT.matcher(before);
        if (device.find())
            return range(Mode.DEVICE, "", "", device.group(1), "", device.start(1), true);
        var access = ACCESS.matcher(before);
        if (access.find()) {
            boolean slot = access.group(1).equals("slot");
            Def ref = infer(receiverAt(access.start()), symbols);
            return range(
                    slot ? Mode.SLOT : Mode.FACE,
                    ref.selector,
                    ref.face,
                    access.group(3),
                    "",
                    access.start(3),
                    false);
        }
        int s = caret;
        while (s > 0 && Character.isJavaIdentifierPart(text.codePointBefore(s))) s = text.offsetByCodePoints(s, -1);
        int token = tokens.size() - 1;
        while (token >= 0 && tokens.get(token).start >= caret) token--;
        if (token >= 0 && quoted(t(token)) && tokens.get(token).end >= caret) {
            var literal = tokens.get(token);
            String partial = text.substring(literal.start + 1, caret);
            if (t(token - 1).equals("import")) {
                char quote = literal.value.charAt(0);
                StringBuilder prefix = new StringBuilder();
                int end = literal.start + 1;
                while (end < text.length() && text.charAt(end) != quote && text.charAt(end) != '\n') {
                    if (text.charAt(end) == '\\' && end + 1 < text.length() && text.charAt(end + 1) != '\n') end++;
                    if (end < caret) prefix.append(text.charAt(end));
                    end++;
                }
                if (caret <= end) return new Context(Mode.PATH, "", "", prefix.toString(), "", literal.start + 1, end);
            }
            if (partial.indexOf(literal.value.charAt(0)) < 0) {
                int depth = 0, argument = 0;
                for (int i = token - 1; i >= 0; i--) {
                    String w = t(i);
                    if (w.equals("with") || w.equals("craft"))
                        return range(
                                Mode.RESOURCE, "", "", partial, "item", literal.start + 1, true);
                    if (w.equals(")") || w.equals("]") || w.equals("}")) depth++;
                    if (w.equals("(") || w.equals("[") || w.equals("{")) {
                        if (depth > 0) {
                            depth--;
                            continue;
                        }
                        if (!w.equals("(")) break;
                        String method = t(i - 1);
                        if (method.equals("physical") && argument == 1) {
                            var dev = symbols.get(t(i + 1));
                            return range(
                                    Mode.FACE,
                                    dev == null ? "" : dev.selector,
                                    "",
                                    partial,
                                    "",
                                    literal.start + 1,
                                    true);
                        }
                        boolean id =
                                switch (method) {
                                    case "item", "chemical", "fluid", "put", "take" ->
                                            argument == 2;
                                    case "requires" -> argument == 1;
                                    case "count",
                                            "has",
                                            "classOf",
                                            "tags",
                                            "kind",
                                            "provide",
                                            "held" ->
                                            argument == 0;
                                    default -> false;
                                };
                        if (id)
                            return range(
                                    Mode.RESOURCE,
                                    "",
                                    "",
                                    partial,
                                    method,
                                    literal.start + 1,
                                    true);
                        break;
                    }
                    if (w.equals(";") && depth == 0) break;
                    if (w.equals(",") && depth == 0) argument++;
                }
                return range(Mode.NONE, "", "", partial, "", literal.start + 1, true);
            }
        }
        return range(Mode.CODE, "", "", text.substring(s, caret), "", s, false);
    }

    private Context range(
            Mode mode,
            String selector,
            String face,
            String prefix,
            String resource,
            int start,
            boolean string) {
        int end = caret;
        while (end < text.length()
                && (string
                        ? text.charAt(end) != text.charAt(start - 1)
                                && "\n)".indexOf(text.charAt(end)) < 0
                        : Character.isJavaIdentifierPart(text.codePointAt(end)))) end = text.offsetByCodePoints(end, 1);
        return new Context(mode, selector, face, prefix, resource, start, end);
    }

    private static void add(Map<String, Choice> result, String value, String key, String detail) {
        result.putIfAbsent(value, new Choice(value, key, detail));
    }

    List<Choice> choices(
            List<String> keywords, List<String> paths, EditorDeviceInfo info, boolean explicit) {
        return choices(keywords, paths, info, explicit, Map.of());
    }

    List<Choice> choices(List<String> keywords, List<String> paths, EditorDeviceInfo info, boolean explicit,
                         Map<String,Map<String,String>> extensions) {
        var choices = new LinkedHashMap<String, Choice>();
        String prefix = context.prefix;
        switch (context.mode) {
            case DEVICE -> {
                if (prefix.isEmpty() || prefix.indexOf(':') < 0)
                    for (String kind : List.of("ip:", "type:", "name:", "pos:", "cap:"))
                        add(choices, kind, "selector." + kind.substring(0, kind.length() - 1), "");
                for (var d : info.devices()) {
                    String v =
                            prefix.startsWith("pos:")
                                    ? "pos:" + d.pos()
                                    : prefix.startsWith("type:")
                                            ? "type:" + d.type()
                                            : prefix.startsWith("name:")
                                                    ? "name:" + d.name()
                                                    : "ip:" + d.ip();
                    add(choices, v, "device", d.name() + " · " + d.ip());
                }
                if (prefix.startsWith("cap:"))
                    for (String cap : List.of("item_input", "item_output", "process"))
                        add(choices, "cap:" + cap, "selector.cap", "");
            }
            case FACE -> {
                for (String side : List.of("north", "south", "east", "west", "up", "down"))
                    add(choices, side, "direction." + side, "");
            }
            case SLOT -> {
                for (var cell : info.cells())
                    add(
                            choices,
                            Integer.toString(cell.index()),
                            "slot",
                            cell.item() + " ×" + cell.count());
            }
            case PATH -> {
                for (String lib : LIBS) add(choices, lib, "library." + lib.substring(4), "");
                for (String path : paths) add(choices, path, "path", "");
            }
            case RESOURCE -> {
                var ids =
                        switch (context.resource) {
                            case "fluid" ->
                                    net.minecraft.core.registries.BuiltInRegistries.FLUID.keySet();
                            case "chemical" ->
                                    net.minecraft.client.Minecraft.getInstance()
                                            .level
                                            .registryAccess()
                                            .registry(
                                                    net.minecraft.resources.ResourceKey
                                                            .createRegistryKey(
                                                                    net.minecraft.resources
                                                                            .ResourceLocation.parse(
                                                                            "mekanism:chemical")))
                                            .map(net.minecraft.core.Registry::keySet)
                                            .orElse(Set.of());
                            default ->
                                    net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet();
                        };
                ids.stream()
                        .map(Object::toString)
                        .filter(id -> id.startsWith(prefix))
                        .sorted()
                        .limit(128)
                        .forEach(id -> add(choices, id, "resource_id", ""));
            }
            case CODE -> {
                String before = text.substring(0, context.start);
                if (before.stripTrailing().endsWith(".")) {
                    int dot = previousToken(context.start);
                    String expr = receiverAt(tokens.get(dot).start);
                    String type = infer(expr, symbols).type;
                    if (type.isEmpty()
                            && List.of("me", "vm", "math", "time", "item", "resource", "log")
                                    .contains(expr)) type = expr;
                    if (type.endsWith(".mpm") || type.startsWith("@")) {
                        String pkg = type;
                        if (type.endsWith(".mpm")) pkg = type.substring(0, type.length() - 4);
                        else {
                            try {
                                int i = Integer.parseInt(type.substring(1)) - 1;
                                var ids = extensions.keySet().stream().sorted().toList();
                                pkg = i >= 0 && i < ids.size() ? ids.get(i) : "";
                            } catch (NumberFormatException ignored) { pkg = ""; }
                        }
                        extensions.getOrDefault(pkg, Map.of()).forEach((name, doc) -> add(choices, name, "mpm_function", doc));
                    }
                    for (String method : MEMBERS.getOrDefault(type, List.of()))
                        add(choices, method, type + "." + method, "");
                    for (String member : classes.getOrDefault(type, List.of())) {
                        var help = methods.get(type + "." + member);
                        add(
                                choices,
                                member,
                                help == null ? "member" : help.kind,
                                help == null ? expr + "." + member : help.signature);
                    }
                    for (String builtin : LoomBuiltins.NAMES)
                        if (builtin.startsWith(type + "."))
                            add(choices, builtin.substring(type.length() + 1), builtin, "");
                } else {
                    boolean value =
                            before.matches(
                                    "(?s).*(?:[=(,+*/<>!-]|\\breturn|\\bwith|\\bprint)\\s*$");
                    if (t(previousToken(context.start)).equals("new")) {
                        symbols.forEach(
                                (n, d) -> {
                                    if (d.kind.equals("class"))
                                        add(choices, n, d.kind, d.signature);
                                });
                        break;
                    }
                    if (!value) for (String kw : keywords) add(choices, kw, "kw." + kw, "");
                    symbols.forEach((n, d) -> add(choices, n, d.kind, d.signature));
                    for (String n :
                            List.of(
                                    "bind",
                                    "bindAll",
                                    "me",
                                    "vm",
                                    "math",
                                    "time",
                                    "item",
                                    "resource",
                                    "log")) add(choices, n, n, "");
                    if (value)
                        for (String kw : List.of("new", "this", "true", "false", "null"))
                            add(choices, kw, "kw." + kw, "");
                    if (prefix.isEmpty() && !explicit && !value) return List.of();
                }
            }
        }
        return choices.values().stream()
                .filter(c -> c.value.startsWith(prefix))
                .limit(128)
                .toList();
    }
}
