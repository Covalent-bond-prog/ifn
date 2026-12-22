package com.covalent.ifn.loom;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

public final class LoomFileCommands {
    public static final List<String> READ = List.of("ls", "tree", "find", "file", "stat", "df", "du");
    public static final List<String> WRITE = List.of("mkdir", "rmdir", "touch", "cp", "mv", "rm");
    @FunctionalInterface public interface Resolver { String resolve(String path) throws IOException; }
    @FunctionalInterface public interface Mounts { LoomMachine.Mount mount(String path) throws IOException; }
    public record Result(String text, List<String> paths, String warning) {
        Result(String text, List<String> paths) { this(text, paths, ""); }
    }

    private final Mounts mounts;
    private final Resolver resolve;
    private final String cwd;

    public LoomFileCommands(LoomMachine machine, Resolver resolve, String cwd) {
        this(machine::mount, resolve, cwd);
    }

    public LoomFileCommands(Mounts mounts, Resolver resolve, String cwd) {
        this.mounts = mounts;
        this.resolve = resolve;
        this.cwd = cwd;
    }

    public static String singlePath(String raw) throws IOException {
        if (!raw.startsWith("\"") && !raw.startsWith("'")) return raw;
        var words = MpmRegistry.arguments(raw);
        if (words.size() != 1) throw new IOException("E_PATH");
        return words.getFirst();
    }

    private static IOException usage(String command) {
        return new IOException("E_ARITY " + switch (command) {
            case "mkdir" -> "mkdir [-p] <dir>";
            case "rm" -> "rm [-r] <path>";
            case "cp" -> "cp [-r] <source> <target>";
            case "mv" -> "mv <source> <target>";
            case "ls" -> "ls [-1alhR] [dir]";
            case "tree" -> "tree [-adfh] [-L n] [dir]";
            case "find" -> "find [dir] [-name glob] [-type f|d]";
            case "du", "df" -> command + " [-h] [path]";
            default -> command + " <path>";
        });
    }

    private static final class Options {
        String flags = "", glob = "*", type = "";
        int depth = Integer.MAX_VALUE;
        final List<String> paths = new ArrayList<>();
        boolean has(char c) { return flags.indexOf(c) >= 0; }

        Options(String cmd, List<String> args) throws IOException {
            String allowed = switch (cmd) {
                case "mkdir" -> "p";
                case "rm", "cp" -> "rR";
                case "ls" -> "1alhR";
                case "tree" -> "adfh";
                case "df", "du" -> "h";
                default -> "";
            };
            boolean literal = false;
            for (int i = 0; i < args.size(); i++) {
                String word = args.get(i);
                if (literal || !word.startsWith("-") || word.equals("-")) paths.add(word);
                else if (word.equals("--")) literal = true;
                else if (cmd.equals("tree") && word.equals("-L")) {
                    if (++i == args.size()) throw usage(cmd);
                    try { depth = Integer.parseInt(args.get(i)); }
                    catch (NumberFormatException e) { throw usage(cmd); }
                    if (depth < 1) throw usage(cmd);
                } else if (cmd.equals("find") && word.equals("-name")) {
                    if (++i == args.size()) throw usage(cmd);
                    glob = args.get(i);
                } else if (cmd.equals("find") && word.equals("-type")) {
                    if (++i == args.size() || !List.of("d", "f").contains(args.get(i))) throw usage(cmd);
                    type = args.get(i);
                } else {
                    for (int k = 1; k < word.length(); k++) if (allowed.indexOf(word.charAt(k)) < 0) throw usage(cmd);
                    flags += word.substring(1);
                }
            }
            if (paths.stream().anyMatch(String::isBlank)) throw new IOException("E_PATH");
        }
    }

    public void redirect(String path, boolean append, String value, boolean root) throws IOException {
        if (!root) throw new IOException("E_PERM");
        String name = resolve.resolve(path);
        LoomVolume.requireTextTarget(name);
        var mount = mounts.mount(name);
        if (mount.volume().isDirectory(mount.name())) throw new IOException("E_ISDIR");
        String existing = mount.volume().read(mount.name());
        if (existing != null && !append) throw new IOException("E_EXIST");
        mount.volume().save(mount.name(), existing == null ? value : existing + value);
    }

    public Result run(String cmd, String arg, boolean root) throws IOException {
        return run(cmd, arg, root, false);
    }

    public Result run(String cmd, String arg, boolean root, boolean lines) throws IOException {
        List<String> words = cmd.equals("ls") && !arg.isEmpty() && !arg.startsWith("-")
                ? List.of("--", singlePath(arg)) : MpmRegistry.arguments(arg);
        return run(cmd, words, root, lines);
    }

    public Result run(String cmd, List<String> words, boolean root, boolean lines) throws IOException {
        if (WRITE.contains(cmd) && !root) throw new IOException("E_PERM");
        Options opts = new Options(cmd, words);
        if (lines && cmd.equals("ls")) opts.flags += "1";
        boolean pair = cmd.equals("cp") || cmd.equals("mv");
        boolean required = WRITE.contains(cmd) || cmd.equals("stat") || cmd.equals("file");
        if (opts.paths.size() > (pair ? 2 : 1) || required && opts.paths.size() != (pair ? 2 : 1)) throw usage(cmd);
        String path = opts.paths.isEmpty() ? cwd : resolve.resolve(opts.paths.getFirst());
        if (cmd.equals("df")) {
            StringJoiner text = new StringJoiner("\n");
            for (String p : opts.paths.isEmpty() ? List.of("/", "/data") : List.of(path)) {
                boolean data = p.equals("/data") || p.startsWith("/data/");
                StringBuilder row = new StringBuilder(data ? "B /data" : "A /");
                try {
                    var v = mounts.mount(p).volume();
                    for (long bytes : new long[]{v.used(), v.reserved(), Math.max(0, v.capacity() - v.used() - v.reserved()), v.capacity()})
                        row.append("  ").append(size(bytes, opts.has('h')));
                } catch (IOException e) {
                    if (!opts.paths.isEmpty()) throw e;
                    row.append("  ").append(e.getMessage());
                }
                text.add(row);
            }
            return new Result(text.toString(), null);
        }
        var source = mounts.mount(path);
        var volume = source.volume();
        String name = source.name();
        if (WRITE.contains(cmd)) {
            boolean recursive = opts.has('r') || opts.has('R');
            if ((cmd.equals("rm") || cmd.equals("rmdir") || cmd.equals("mv"))
                    && (path.equals(cwd) || cwd.startsWith(path + "/"))) throw new IOException("E_CWD");
            switch (cmd) {
                case "mkdir" -> volume.mkdir(name, opts.has('p'));
                case "touch" -> volume.touch(name);
                case "rm", "rmdir" -> volume.remove(name, cmd.equals("rmdir"), recursive);
                case "cp", "mv" -> {
                    String target = resolve.resolve(opts.paths.getLast());
                    var dest = mounts.mount(target);
                    String to = dest.name();
                    if (dest.volume().isDirectory(to)) {
                        String base = path.substring(path.lastIndexOf('/') + 1);
                        if (base.isEmpty()) throw new IOException("E_PATH");
                        LoomVolume.path(LoomVolume.join(target, base));
                        to = LoomVolume.join(to, base);
                    } else if (opts.paths.getLast().endsWith("/")) throw new IOException("E_NOTDIR");
                    volume.transfer(name, dest.volume(), to, cmd.equals("mv"), recursive);
                }
            }
            return new Result("OK", List.of());
        }
        Node node = new Node(volume, name, path);
        if (!node.directory() && volume.read(name) == null) throw new IOException("E_NOENT");
        if (cmd.equals("stat") || cmd.equals("file")) {
            String info = path + "  " + node.kind();
            if (cmd.equals("stat")) info += "  " + node.bytes() + " B  " + node.time();
            return new Result(info, null);
        }
        if (!node.directory() && (cmd.equals("tree") || cmd.equals("ls"))) throw new IOException("E_NOTDIR");
        var listing = new Listing(cmd, opts);
        if (cmd.equals("tree")) listing.line(path);
        if (cmd.equals("find")) listing.match(node);
        if (cmd.equals("du")) listing.line(size(listing.total(node), opts.has('h')) + "  " + path);
        else if (node.directory()) listing.walk(node, "", 1);
        return new Result(listing.text.toString(), listing.paths, listing.warning);
    }

    private static String size(long bytes, boolean human) {
        if (!human) return Long.toString(bytes);
        if (bytes < 1024) return bytes + " B";
        return String.format(Locale.ROOT, "%.1f KiB", bytes / 1024.0);
    }

    private record Node(LoomVolume volume, String local, String path) {
        String name() { return path.substring(path.lastIndexOf('/') + 1); }
        boolean directory() { return volume.isDirectory(local); }
        String time() {
            long t = volume.modified(local);
            return t == 0 ? "-" : Instant.ofEpochMilli(t).toString();
        }
        long bytes() throws IOException {
            if (directory()) return 0;
            String data = volume.read(local);
            return data == null ? 0 : data.getBytes(StandardCharsets.UTF_8).length;
        }
        String kind() {
            if (directory()) return "dir";
            return switch (path.substring(path.lastIndexOf('.') + 1)) {
                case "ls", "loom" -> "LoomScript";
                case "sh" -> "LoomShell";
                case "js" -> "JavaScript";
                case "sfm" -> "SFM";
                case "exl", "lvm" -> "L100";
                case "json" -> "JSON";
                case "mpm" -> "MPM";
                default -> "text";
            };
        }
        Node child(String leaf) {
            return new Node(volume, LoomVolume.join(local, leaf), LoomVolume.join(path, leaf));
        }
    }

    static boolean glob(String pattern, String value) {
        int i = 0, j = 0, star = -1, mark = 0;
        while (j < value.length()) {
            if (i < pattern.length() && pattern.charAt(i) == '*') { star = i++; mark = j; }
            else if (i < pattern.length() && (pattern.charAt(i) == '?' || pattern.codePointAt(i) == value.codePointAt(j))) {
                i = pattern.offsetByCodePoints(i, 1);
                j = value.offsetByCodePoints(j, 1);
            } else if (star >= 0) {
                i = star + 1;
                j = mark = value.offsetByCodePoints(mark, 1);
            } else return false;
        }
        while (i < pattern.length() && pattern.charAt(i) == '*') i++;
        return i == pattern.length();
    }

    private final class Listing {
        private static final int LIMIT = LoomTextCommands.LIMIT;
        final String cmd;
        final Options opts;
        final List<String> paths = new ArrayList<>();
        final StringBuilder text = new StringBuilder();
        String warning = "";
        Listing(String cmd, Options opts) { this.cmd = cmd; this.opts = opts; }
        void line(String value) {
            if (text.length() >= LIMIT) return;
            if (!text.isEmpty()) text.append('\n');
            text.append(value);
            if (text.length() >= LIMIT) text.append("\n… [E_OUTPUT_LIMIT]");
        }
        void match(Node node) {
            if ((opts.type.isEmpty() || opts.type.equals(node.directory() ? "d" : "f")) && glob(opts.glob, node.name())) {
                line(node.path);
                if (paths.size() < 80) paths.add(node.path);
            }
        }
        Node mounted(Node node) throws IOException {
            if (!node.path.equals("/data") || node.local.equals("/")) return node;
            var mount = mounts.mount("/data");
            return new Node(mount.volume(), mount.name(), node.path);
        }
        long total(Node node) throws IOException {
            if (!node.directory()) return node.bytes();
            long bytes = 0;
            for (String leaf : node.volume.list(node.local)) {
                Node child = node.child(leaf);
                if (!child.path.equals("/data")) bytes += total(child);
            }
            return bytes;
        }
        void walk(Node dir, String indent, int depth) throws IOException {
            boolean tree = cmd.equals("tree"), find = cmd.equals("find");
            boolean recurse = depth < opts.depth && (tree || find || opts.has('R'));
            var names = dir.volume.list(dir.local).stream()
                    .filter(leaf -> find || opts.has('a') || !leaf.startsWith("."))
                    .filter(leaf -> !opts.has('d') || dir.child(leaf).directory()).toList();
            for (int i = 0; i < names.size() && text.length() < LIMIT; i++) {
                Node child = dir.child(names.get(i));
                boolean last = i == names.size() - 1;
                if (!find && paths.size() < 80) paths.add(child.path);
                if (find) match(child);
                else {
                    String label = opts.has('f') || opts.has('R') ? child.path : child.name();
                    if (tree) {
                        if (opts.has('h') && !child.directory()) label += "  " + size(child.bytes(), true);
                        line(indent + (last ? "└── " : "├── ") + label);
                    } else if (opts.has('l') || opts.has('h')) {
                        line((child.directory() ? "d" : "-") + "  " + size(child.bytes(), opts.has('h'))
                                + "  " + (opts.has('l') ? child.time() + "  " : "") + label);
                    } else if (!opts.has('R') && !opts.has('1')) {
                        if (!text.isEmpty()) text.append("  ");
                        text.append(label);
                        if (text.length() >= LIMIT) text.append("\n… [E_OUTPUT_LIMIT]");
                    } else line(label);
                }
                if (recurse && child.directory()) {
                    try { child = mounted(child); }
                    catch (IOException offline) {
                        String message = "[" + child.path + "  " + offline.getMessage() + "]";
                        if (find || !tree) warning = message;
                        else line(indent + "    " + message);
                        continue;
                    }
                    walk(child, tree ? indent + (last ? "    " : "│   ") : "", depth + 1);
                }
            }
        }
    }
}
