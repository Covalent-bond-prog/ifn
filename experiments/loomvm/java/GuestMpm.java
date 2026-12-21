import com.covalent.ifn.loom.mpm.GitHistory;
import com.covalent.ifn.loom.mpm.Html;
import com.covalent.ifn.loom.mpm.MpmCatalog;
import com.covalent.ifn.loom.mpm.MpmCatalog.Export;
import com.covalent.ifn.loom.mpm.MpmCatalog.Library;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import static java.nio.charset.StandardCharsets.UTF_8;

final class GuestMpm {
    private static final String BIN = "/os/bin/", LIB = "/os/lib/mpm/";
    private static final String HELP = "mpm index | list | tools | info <package|@n> | import <package|@n>";
    private static final int MAX_TEXT = 16_384;
    private final Map<String, Library> libraries = new TreeMap<>();
    private final Map<String, Export> functions = new TreeMap<>();
    private final Map<String, String> environment = new TreeMap<>();
    private final Map<String, String> descriptors = new TreeMap<>();
    private final List<String> index;

    static final GuestMpm LOCAL = new GuestMpm(standalone());

    private static MpmCatalog standalone() {
        var html = new ArrayList<Export>();
        for (String op : List.of("escape", "heading", "paragraph", "header", "cell", "row", "table", "page")) {
            String help = switch (op) {
                case "page" -> "<title> <body>";
                case "table" -> "<rows>";
                case "row" -> "<cells>";
                default -> "<text>";
            };
            html.add(new Export(op, help, op.equals("page") ? 2 : 1, 4, false, true,
                    (files, args) -> Html.run(op, args)));
        }
        var git = new ArrayList<Export>();
        for (String op : List.of("init", "commit", "log", "status", "show", "restore", "export")) {
            String help = switch (op) {
                case "init", "log", "export" -> "<dir>";
                case "commit" -> "<file> <message>";
                case "status" -> "<file>";
                default -> "<file> <revision>";
            };
            boolean write = List.of("init", "commit", "restore").contains(op);
            git.add(new Export(op, help, help.contains(" ") ? 2 : 1, write ? 64 : 16, write, true,
                    (files, args) -> GitHistory.run(files, op, args)));
        }
        return new MpmCatalog(List.of(new Library("git", "1.0.0", "Local history in /home", Map.of(), git),
                new Library("html", "1.0.0", "Escaped reports and tables", Map.of(), html)));
    }

    GuestMpm(MpmCatalog catalog) {
        environment.put("PATH", "/os/bin:/bin");
        environment.put("MPM", BIN + "mpm");
        descriptors.put(BIN + "mpm", HELP);
        for (var lib : catalog.libraries()) {
            if (!identifier(lib.id()) || libraries.putIfAbsent(lib.id(), lib) != null)
                throw new IllegalArgumentException("E_MPM_PACKAGE");
            String prefix = lib.id().toUpperCase(Locale.ROOT) + "__";
            lib.environment().forEach((key, value) -> environment.put(prefix + key, value));
            var wrappers = new StringBuilder();
            for (var f : lib.exports()) {
                String key = lib.id() + "." + f.name();
                if (!identifier(f.name()) || functions.putIfAbsent(key, f) != null)
                    throw new IllegalArgumentException("E_MPM_FUNCTION");
                if (f.tool()) {
                    descriptors.put(BIN + key, describe(key, f));
                    environment.put(prefix + f.name().toUpperCase(Locale.ROOT), BIN + key);
                }
                if (f.arity() > 4) continue;
                var params = new StringJoiner(",");
                for (int i = 0; i < f.arity(); i++) params.add("a" + i);
                wrappers.append("fn ").append(f.name()).append('(').append(params).append(") { return mpm.call(\"")
                        .append(key).append('"');
                if (f.arity() > 0) wrappers.append(',').append(params);
                wrappers.append("); }\n");
            }
            descriptors.put(LIB + lib.id() + ".mpm", wrappers.toString());
        }
        index = List.copyOf(libraries.keySet());
    }

    void bindSystem(Map<String, Export> system) {
        for (var entry : system.entrySet()) {
            if (!entry.getKey().startsWith("std/") || functions.putIfAbsent(entry.getKey(), entry.getValue()) != null)
                throw new IllegalArgumentException("E_MPM_FUNCTION");
        }
    }

    private static boolean identifier(String name) { return name.matches("[a-z][a-z0-9]*(_[a-z0-9]+)*"); }

    Map<String, String> descriptors() { return Map.copyOf(descriptors); }

    private GuestMpm(GuestMpm source) {
        index = source.index;
        descriptors.putAll(source.descriptors);
    }

    GuestMpm compilerView() { return new GuestMpm(this); }

    private String expand(String name) throws IOException {
        if (!name.startsWith("@")) return name;
        int dot = name.indexOf('.');
        try {
            int i = Integer.parseInt(name.substring(1, dot < 0 ? name.length() : dot));
            if (i > 0 && i <= index.size()) return index.get(i - 1) + (dot < 0 ? "" : name.substring(dot));
        } catch (NumberFormatException ignored) {}
        throw new IOException("E_MPM_INDEX");
    }

    String resolve(String path) {
        if (!path.startsWith(LIB + "@") || !path.endsWith(".mpm")) return path;
        try { return LIB + expand(path.substring(LIB.length(), path.length() - 4)) + ".mpm"; }
        catch (IOException error) { throw new IllegalArgumentException(error.getMessage()); }
    }

    private static String describe(String key, Export f) {
        return key + " " + f.help() + " · " + f.cost() + " CU" + (f.root() ? " · root" : "")
                + (f.arity() > 4 ? " · K0 LS max 4 args" : "");
    }

    private String manage(List<String> args) throws IOException {
        String op = args.isEmpty() ? "help" : args.getFirst();
        if (op.equals("info") || op.equals("import")) {
            if (args.size() != 2) return HELP;
            var lib = libraries.get(expand(args.get(1)));
            if (lib == null) throw new IOException("E_MPM_PACKAGE");
            if (op.equals("import")) return "import \"" + LIB + lib.id() + ".mpm\" as " + lib.id() + ";";
            var text = new StringJoiner("\n").add(summary(lib)).add(LIB + lib.id() + ".mpm");
            for (var f : lib.exports()) text.add(describe(f.name(), f));
            return text.toString();
        }
        if (args.size() > 1) return HELP;
        var text = new StringJoiner("\n");
        switch (op) {
            case "list" -> libraries.values().forEach(lib -> text.add(summary(lib)));
            case "tools" -> descriptors.keySet().stream().filter(k -> k.startsWith(BIN)).forEach(text::add);
            case "index" -> {
                for (int i = 0; i < index.size(); i++) text.add("@" + (i + 1) + "  " + index.get(i));
            }
            default -> { return HELP; }
        }
        return text.toString();
    }

    private static String summary(Library lib) { return lib.id() + " " + lib.version() + " · " + lib.description(); }

    @FunctionalInterface
    interface Action { String run(GuestDisk disk) throws IOException; }

    record Call(int cost, int reserve, Action action) {
        Call(int cost, Action action) { this(cost, 0, action); }
        String execute(GuestDisk disk) throws IOException {
            try {
                String result = action.run(disk);
                if (result == null || result.length() > MAX_TEXT || result.getBytes(UTF_8).length > MAX_TEXT
                        || !UTF_8.newEncoder().canEncode(result)) throw new IOException("E_MPM_RESULT");
                return result;
            } catch (RuntimeException failure) { throw new IOException("E_MPM_CALL", failure); }
        }
    }

    private static Call error(String code) { return new Call(4, disk -> { throw new IOException(code); }); }

    private Call call(String name, List<String> args, boolean shell) {
        if (!shell) {
            var wide = WideInteger.request(name, args);
            if (wide != null) return wide;
        }
        Export f = functions.get(name);
        if (f == null || shell && !f.tool()) return error("E_MPM_FUNCTION");
        if (args.size() != f.arity()) return error("E_ARITY " + name);
        return new Call(f.cost(), f.root() ? 56 : 0, disk -> f.handler().invoke(disk.volume(), args));
    }

    Call shell(byte[] request) {
        if (request.length < 2 || request[request.length - 1] != 0) return null;
        String line = new String(request, 0, request.length - 1, UTF_8);
        int split = line.indexOf(' ');
        String key = split < 0 ? line : line.substring(0, split);
        try {
            if (key.startsWith("$")) key = variable(key.substring(1));
            if (key.startsWith(BIN)) key = key.substring(BIN.length());
            key = expand(key);
            if (!key.equals("mpm") && !key.equals("env") && !functions.containsKey(key)) return null;
            var words = new ArrayList<>(MpmCatalog.arguments(split < 0 ? "" : line.substring(split + 1)));
            for (int i = 0; i < words.size(); i++) {
                String word = words.get(i);
                if (word.startsWith("$") && word.substring(1).matches("[A-Z][A-Z0-9_]*"))
                    words.set(i, variable(word.substring(1)));
            }
            var args = List.copyOf(words);
            if (key.equals("mpm")) return new Call(4, disk -> manage(args));
            if (key.equals("env")) return new Call(4, disk -> {
                if (args.size() == 2 && args.getFirst().equals("get")) return variable(args.get(1));
                if (!args.equals(List.of("list"))) return "env list | env get NAME";
                var output = new StringJoiner("\n");
                environment.forEach((k, v) -> output.add(k + "=" + v));
                return output.toString();
            });
            return call(key, args, true);
        } catch (IOException failure) { return error(failure.getMessage()); }
    }

    private String variable(String key) throws IOException {
        String result = environment.get(key);
        if (result == null) throw new IOException("E_ENV_UNKNOWN");
        return result;
    }

    Call interpreted(String name, List<String> args) {
        try { return call(expand(name), args, false); }
        catch (IOException invalid) { return error(invalid.getMessage()); }
    }

    Call user(Cpu cpu) {
        try {
            if (cpu.r[6] < 0 || cpu.r[6] > 4) return error("E_ARITY");
            String name = string(cpu, cpu.r[1], 128);
            var args = new ArrayList<String>();
            for (int i = 0; i < cpu.r[6]; i++) args.add(string(cpu, cpu.r[i + 2], MAX_TEXT));
            return call(expand(name), List.copyOf(args), false);
        } catch (IOException invalid) { return error(invalid.getMessage()); }
    }

    private static String string(Cpu cpu, long pointer, int max) throws IOException {
        if (pointer == 0) return "";
        if (pointer < cpu.base + 8 || pointer > cpu.base + cpu.ram.length) throw new IOException("E_MPM_POINTER");
        int start = (int) pointer - cpu.base;
        var memory = ByteBuffer.wrap(cpu.ram).order(ByteOrder.LITTLE_ENDIAN);
        int size = memory.getInt(start - 8);
        if (size < 0 || size > max || size > cpu.ram.length - start) throw new IOException("E_MPM_POINTER");
        return UTF_8.newDecoder().decode(memory.slice(start, size)).toString();
    }

    static long complete(Cpu cpu, GuestDisk disk, Call call) {
        long heap = cpu.r[7], limit = cpu.r[8];
        if (heap < cpu.base || (heap & 7) != 0 || limit > cpu.base + cpu.ram.length || heap > limit
                || limit - heap < call.reserve()) return -4;
        try {
            String value = call.execute(disk);
            if (value.isEmpty()) return 0;
            byte[] result = value.getBytes(UTF_8);
            int total = (result.length + 16) & ~7;
            if (total > limit - heap) return -4;
            var memory = ByteBuffer.wrap(cpu.ram).order(ByteOrder.LITTLE_ENDIAN);
            int start = (int) heap - cpu.base;
            memory.position(start).putInt(result.length).putInt(value.length()).put(result);
            while (memory.position() < start + total) memory.put((byte) 0);
            return heap + 8;
        } catch (IOException failure) {
            if ("E_RANGE".equals(failure.getMessage())) return -2;
            if ("E_DIV_ZERO".equals(failure.getMessage())) return -5;
            return -7;
        }
    }
}
