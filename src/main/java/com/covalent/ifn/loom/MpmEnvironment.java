package com.covalent.ifn.loom;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

public final class MpmEnvironment {
    public static final String FILE = "/os/etc/environment.json";
    private static final Pattern VARIABLE = Pattern.compile("(?<!\\S)\\$([A-Z][A-Z0-9_]*)(?=\\s|$)");
    private final LoomMachine.Mount mount;
    private final Map<String,String> custom = new TreeMap<>();

    public MpmEnvironment(LoomMachine host) throws IOException {
        mount = host.mount(FILE);
        custom.putAll(parse(mount.volume().read(mount.name())));
    }

    public static Map<String,String> parse(String text) throws IOException {
        var result = new TreeMap<String,String>();
        if (text == null) return result;
        try {
            var object = JsonParser.parseString(text).getAsJsonObject();
            for (var e : object.entrySet()) {
                if (!valid(e.getKey()) || !e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isString())
                    throw new IllegalArgumentException();
                result.put(e.getKey(), e.getValue().getAsString());
            }
            return result;
        } catch (RuntimeException e) { throw new IOException("E_ENV_FORMAT " + FILE); }
    }

    private static boolean valid(String key) { return key.matches("[A-Z][A-Z0-9_]*"); }

    public String command(String args, boolean root) throws IOException {
        var parts = args.strip().split("\\s+", 3);
        var all = new TreeMap<>(custom);
        all.putAll(MpmRegistry.current().environment());
        if (args.isBlank() || args.equalsIgnoreCase("list"))
            return String.join("\n", all.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList());
        if (parts.length == 2 && parts[0].equalsIgnoreCase("get")) return lookup(all, parts[1]);
        if (parts.length < 2 || !valid(parts[1]) || !(parts[0].equalsIgnoreCase("set") && parts.length == 3
                || parts[0].equalsIgnoreCase("unset") && parts.length == 2))
            throw new IOException("env list | get NAME | set NAME value | unset NAME");
        if (!root) throw new IOException("E_PERM");
        if (MpmRegistry.current().environment().containsKey(parts[1])) throw new IOException("E_ENV_MANAGED " + parts[1]);
        if (parts.length == 3) custom.put(parts[1], parts[2]);
        else custom.remove(parts[1]);
        var json = new JsonObject();
        custom.forEach(json::addProperty);
        mount.volume().save(mount.name(), json.toString());
        return "OK";
    }

    private static String lookup(Map<String,String> values, String key) throws IOException {
        String value = values.get(key);
        if (value == null) throw new IOException("E_ENV_UNKNOWN " + key);
        return value;
    }

    public String get(String key) throws IOException {
        String managed = MpmRegistry.current().environment().get(key);
        return managed == null ? lookup(custom, key) : managed;
    }

    public String expand(String text) throws IOException {
        var matcher = VARIABLE.matcher(text);
        var result = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = get(key);
            matcher.appendReplacement(result, java.util.regex.Matcher.quoteReplacement(value));
        }
        return matcher.appendTail(result).toString();
    }
}
