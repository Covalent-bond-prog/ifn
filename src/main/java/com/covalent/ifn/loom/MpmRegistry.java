package com.covalent.ifn.loom;

import com.covalent.ifn.api.mpm.*;
import com.google.gson.Gson;
import java.io.IOException;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import java.util.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.NeoForge;

@EventBusSubscriber(modid = "ifn")
public final class MpmRegistry {
    static final String BIN = "/os/bin/", LIB = "/os/lib/mpm/";
    static final Set<String> DIRECTORIES = Set.of("/os/bin", "/os/lib/mpm");
    private static final Gson JSON = new Gson();
    private static volatile MpmRegistry active = new MpmRegistry(List.of());
    private Set<net.minecraft.resources.ResourceLocation> endpoints = Set.of();
    public boolean device(net.minecraft.world.level.block.Block block) {
        return endpoints.contains(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block));
    }
    private static String localized(net.minecraft.world.entity.player.Player viewer, String text) {
        return text.startsWith("mpm.ifn.") ? com.covalent.ifn.IfnText.text(viewer, text) : text;
    }

    public String displayFile(String path, String data, net.minecraft.world.entity.player.Player viewer) {
        if (data == null || !files.containsKey(path)) return data;
        if (path.equals(BIN + "mpm")) return data;
        var metadata = com.google.gson.JsonParser.parseString(data).getAsJsonObject();
        if (path.startsWith(BIN)) {
            metadata.addProperty("help", localized(viewer, metadata.get("help").getAsString()));
        } else {
            metadata.addProperty("description", localized(viewer, metadata.get("description").getAsString()));
            for (var value : metadata.getAsJsonObject("exports").entrySet()) {
                var function = value.getValue().getAsJsonObject();
                function.addProperty("help", localized(viewer, function.get("help").getAsString()));
            }
        }
        return JSON.toJson(metadata);
    }

    public String functionHelp(net.minecraft.world.entity.player.Player viewer) {
        var result = new TreeMap<String,Map<String,String>>();
        for (var p : packages.values()) {
            var functions = new TreeMap<String,String>();
            for (var f : p.functions()) functions.put(f.name(), localized(viewer, f.help()));
            result.put(p.id(), functions);
        }
        return JSON.toJson(result);
    }
    public List<String> index() { return List.copyOf(packages.keySet()); }

    private final Map<String, MpmPackage> packages = new TreeMap<>();
    private final Map<String, MpmPackage.Function> commands = new TreeMap<>();
    private final Map<String, String> environment = new TreeMap<>();
    private final Map<String, String> files = new TreeMap<>();

    MpmRegistry(List<MpmPackage> definitions) {
        environment.put("MPM", BIN + "mpm");
        environment.put("PATH", "/os/bin");
        files.put(BIN + "mpm", "mpm index | mpm list | mpm info <package|@n> | mpm import <package|@n> | mpm tools");
        for (var pkg : definitions) {
            if (packages.putIfAbsent(pkg.id(), pkg) != null)
                throw new IllegalArgumentException("Duplicate MPM package " + pkg.id());
            String prefix = pkg.id().toUpperCase(Locale.ROOT) + "__";
            var exports = new TreeMap<String, Object>();
            for (var f : pkg.functions()) {
                var meta = Map.of("help", f.help(), "arity", f.arity(), "cu", f.cost(), "root", f.rootOnly(), "tool", f.shellTool());
                exports.put(f.name(), meta);
                if (f.shellTool()) {
                    String tool = pkg.id() + "." + f.name();
                    commands.put(tool, f);
                    files.put(BIN + tool, JSON.toJson(meta));
                    environment.put(prefix + f.name().toUpperCase(Locale.ROOT), BIN + tool);
                }
            }
            pkg.environment().forEach((key, value) -> {
                if (environment.putIfAbsent(prefix + key, value) != null)
                    throw new IllegalArgumentException("Duplicate MPM environment key " + prefix + key);
            });
            files.put(LIB + pkg.id() + ".mpm", JSON.toJson(Map.of("api", 1, "id", pkg.id(),
                    "version", pkg.version(), "description", pkg.description(), "exports", exports)));
        }
    }

    @SubscribeEvent
    public static void discover(ServerAboutToStartEvent event) {
        var registration = NeoForge.EVENT_BUS.post(new RegisterMpmPackagesEvent());
        var snapshot = new MpmRegistry(registration.packages());
        snapshot.endpoints = registration.devices();
        active = snapshot;
        com.mojang.logging.LogUtils.getLogger().info("LoomOS MPM packages: {}", snapshot.index());
    }

    public static MpmRegistry current() { return active; }
    Map<String,String> files() { return Collections.unmodifiableMap(files); }
    Map<String,String> environment() { return Collections.unmodifiableMap(environment); }
    public Map<String,MpmPackage.Function> tools() { return Collections.unmodifiableMap(commands); }

    public static String expandIndex(List<String> index, String name) throws IOException {
        if (!name.startsWith("@")) return name;
        int dot = name.indexOf('.');
        try {
            int n = Integer.parseInt(name.substring(1, dot < 0 ? name.length() : dot));
            if (n > 0 && n <= index.size()) return index.get(n - 1) + (dot < 0 ? "" : name.substring(dot));
        } catch (NumberFormatException ignored) {}
        throw new IOException("E_MPM_INDEX · mpm index");
    }

    public static List<String> arguments(String text) throws IOException {
        var result = new ArrayList<String>();
        var word = new StringBuilder();
        char quote = 0;
        boolean started = false;
        for (char c : text.toCharArray()) {
            if (quote != 0) {
                if (c == quote) quote = 0;
                else word.append(c);
            } else if (c == '"' || c == '\'') {
                quote = c;
                started = true;
            } else if (Character.isWhitespace(c)) {
                if (started) { result.add(word.toString()); word.setLength(0); started = false; }
            } else { word.append(c); started = true; }
        }
        if (quote != 0) throw new IOException("E_MPM_QUOTE");
        if (started) result.add(word.toString());
        return List.copyOf(result);
    }

    public String summary(String id, net.minecraft.world.entity.player.Player viewer) {
        var pkg = packages.get(id);
        return id + " " + pkg.version() + " · " + localized(viewer, pkg.description());
    }

    public String manage(net.minecraft.world.entity.player.Player viewer, String args) throws IOException {
        String[] parts = args.strip().split("\\s+", 2);
        return switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "", "help" -> files.get(BIN + "mpm");
            case "list" -> packages.isEmpty() ? com.covalent.ifn.IfnText.text(viewer, "shell.ifn.no_packages") :
                    String.join("\n", packages.keySet().stream().map(id -> summary(id, viewer)).toList());
            case "tools" -> String.join("\n", files.keySet().stream().filter(p -> p.startsWith(BIN)).toList());
            case "import" -> {
                if (parts.length != 2 || !packages.containsKey(parts[1])) throw new IOException("mpm import <package|@n>");
                yield "import \"" + LIB + parts[1] + ".mpm\" as " + parts[1] + ";";
            }
            case "info" -> {
                var p = parts.length == 2 ? packages.get(parts[1]) : null;
                if (p == null) throw new IOException("mpm info <package> · mpm list");
                var lines = new ArrayList<String>();
                lines.add(summary(p.id(), viewer));
                lines.add(LIB + p.id() + ".mpm");
                for (var f : p.functions()) lines.add(f.name() + " · " + localized(viewer, f.help()) + " · " + f.cost() + " CU" + (f.rootOnly() ? " · root" : ""));
                yield String.join("\n", lines);
            }
            default -> throw new IOException(files.get(BIN + "mpm"));
        };
    }

    LoomScript.Obj library(String path, java.util.function.Function<MpmPackage.Function,LoomScript.Native> bind) {
        if (!path.startsWith(LIB) || !files.containsKey(path)) throw LoomScript.fault("E_LIBRARY " + path);
        var pkg = packages.get(path.substring(LIB.length(), path.length() - 4));
        var members = new HashMap<String,LoomScript.Native>();
        for (var f : pkg.functions()) members.put(f.name(), bind.apply(f));
        return name -> {
            var function = members.get(name);
            if (function == null) throw LoomScript.fault("E_FUNCTION " + name);
            return function;
        };
    }

    public static Object invoke(MpmPackage.Function f, boolean root, MpmPackage.Context context, List<String> args) throws IOException {
        if (f.rootOnly() && !root) throw new IOException("E_PERM");
        if (args.size() != f.arity()) throw new IOException("E_ARITY " + localized(null, f.help()));
        try {
            Object result = f.handler().invoke(context, List.copyOf(args));
            if (result == null || result instanceof String || result instanceof Long || result instanceof Boolean) return result;
            throw new IOException("E_MPM_RESULT " + f.name());
        } catch (RuntimeException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("MPM function failed: {}", f.name(), ex);
            throw new IOException("E_MPM_CALL " + f.name());
        }
    }

    public static MpmPackage.Context context(LoomMachine machine) {
        return address -> {
            int ip = LoomPing.ipv4(address);
            var level = machine.router().getLevel();
            var bus = machine.panel().bus();
            BlockEntity found = null;
            for (var member : bus.members()) {
                if (member.address() != ip || !member.needsAddress() || !bus.locallyAddressable(member)) continue;
                if (found != null) throw new IOException("E_AMBIGUOUS");
                if (!level.isLoaded(member.pos()) || (found = level.getBlockEntity(member.pos())) == null)
                    throw new IOException("E_DEVICE_OFFLINE");
            }
            if (found == null) throw new IOException("E_NO_DEVICE");
            return found;
        };
    }
}
