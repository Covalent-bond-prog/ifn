package com.covalent.ifn.loom;

import com.covalent.ifn.storage.FactoryVolumes;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

public final class LoomVolume {
    private static final int MAGIC = 0x4c465331;
    public static final int MAX_TEXT = 16384;
    private static final int MAX_VOLUME = 1 << 20;
    private static final Map<String,String> ROM = new TreeMap<>();
    private static final Set<String> DIRS = new TreeSet<>();

    static {
        try {
            JsonObject index = JsonParser.parseString(resource("manifest.json")).getAsJsonObject();
            index.getAsJsonArray("directories").forEach(p -> DIRS.add(p.getAsString()));
            for (var file : index.getAsJsonArray("files")) {
                String path = file.getAsString();
                ROM.put(path, resource(path.substring(1)));
            }
        } catch (IOException e) { throw new ExceptionInInitializerError(e); }
    }

    private static String resource(String name) throws IOException {
        try (var stream = LoomVolume.class.getResourceAsStream("/data/ifn/loomos/rom/" + name)) {
            if (stream == null) throw new IOException("ROM missing " + name);
            return LoomEncoding.decode(stream.readAllBytes());
        }
    }

    public static String resolve(String directory, String path) throws IOException {
        if (path.isBlank() || path.indexOf('\\')>=0 || path.chars().anyMatch(Character::isISOControl))
            throw new IOException("E_PATH");
        String absolute=path.startsWith("/") ? path : directory+"/"+path;
        var parts=new ArrayDeque<String>();
        for (String part:absolute.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) parts.pollLast();
            else parts.addLast(part);
        }
        return LoomVolume.path("/"+String.join("/",parts));
    }

    public static String path(String raw) throws IOException {
        LoomEncoding.require(raw);
        if (!raw.startsWith("/") || raw.length() > 256 || raw.indexOf('\\') >= 0
                || raw.chars().anyMatch(Character::isISOControl)) throw new IOException("E_PATH");
        if (raw.equals("/")) return raw;
        for (String part : raw.substring(1).split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IOException("E_PATH");
        return raw;
    }

    private static String readPath(DataInputStream in) throws IOException {
        int before = in.available();
        String name = in.readUTF();
        int encoded = before - in.available() - Short.BYTES;
        if (name.length() > 256) throw new IOException("E_PATH");
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            encoded -= c >= 1 && c <= 127 ? 1 : c <= 2047 ? 2 : 3;
        }
        if (encoded != 0) throw new IOException("E_ENCODING");
        return path(name);
    }

    private static final int MAGIC_V2 = 0x4c465332;
    private static final int DIRECTORY = -1, TIMED_FILE = -2, MAX_ENTRIES = 16384;
    private record Entry(String text, long modified) {
        boolean directory() { return text == null; }
    }
    private final Path image;
    private final long capacity;
    private final boolean boot;
    private NavigableMap<String,Entry> entries = new TreeMap<>();
    private Map<String,List<String>> children;
    private byte[] snapshot;

    public LoomVolume(Path image, long capacity, boolean boot) throws IOException {
        this.image = image;
        this.capacity = capacity;
        this.boot = boot;
        if (!Files.isRegularFile(image)) throw new IOException("NO VOLUME");
        long size = Files.size(image);
        if (size < 16 || size > capacity || size > MAX_VOLUME) throw new IOException("E_VOLUME_SIZE");
        snapshot = Files.readAllBytes(image);
        if (size != snapshot.length) throw new IOException("E_FILE_CHANGED");
        var bytes = ByteBuffer.wrap(snapshot);
        if (bytes.getInt() != 0x49464e56 || bytes.getInt() != 1 || bytes.getLong() != capacity)
            throw new IOException("E_VOLUME_FORMAT");
        if (size == 16) return;
        if (size < 28) throw new IOException("E_VOLUME_FORMAT");
        CRC32 checksum = new CRC32();
        checksum.update(snapshot, 16, snapshot.length - 20);
        if ((int)checksum.getValue() != bytes.getInt(snapshot.length - 4)) throw new IOException("E_VOLUME_CRC");
        try (var in = new DataInputStream(new ByteArrayInputStream(snapshot, 16, snapshot.length - 20))) {
            int format = in.readInt();
            if (format != MAGIC && format != MAGIC_V2) throw new IOException("E_VOLUME_FORMAT");
            int count = in.readInt();
            if (count < 0 || count > MAX_ENTRIES) throw new IOException("E_VOLUME_FORMAT");
            for (int i = 0; i < count; i++) {
                String key = readPath(in);
                int tag = in.readInt();
                if (key.equals("/") || tag < (format == MAGIC ? 0 : TIMED_FILE)) throw new IOException("E_VOLUME_FORMAT");
                long modified = tag < 0 ? in.readLong() : 0;
                if (modified < 0) throw new IOException("E_VOLUME_FORMAT");
                String text = null;
                if (tag != DIRECTORY) {
                    int len = tag == TIMED_FILE ? in.readInt() : tag;
                    if (len < 0 || len > MAX_TEXT || len > in.available()) throw new IOException("E_VOLUME_FORMAT");
                    text = LoomEncoding.decode(in.readNBytes(len));
                }
                if (entries.put(key, new Entry(text, modified)) != null) throw new IOException("E_VOLUME_FORMAT");
            }
            if (in.available() != 0) throw new IOException("E_VOLUME_FORMAT");
        } catch (UTFDataFormatException malformed) { throw new IOException("E_ENCODING", malformed); }
        catch (EOFException malformed) { throw new IOException("E_VOLUME_FORMAT", malformed); }
    }

    long capacity() { return capacity; }
    long used() { return snapshot.length; }
    long reserved() { return capacity / 20; }
    long modified(String name) {
        Entry entry = entries.get(name);
        return entry == null ? 0 : entry.modified;
    }

    public static boolean utility(String name) {
        return name.startsWith("/os/bin/") && name.endsWith(".exl") && ROM.containsKey(name);
    }

    public static String utilitySource(String name) {
        return utility(name) ? ROM.get(name) : null;
    }

    public static String solverResource(String name) {
        return switch (name) {
            case "/os/lib/greedy.ls", "/os/lib/descent.ls", "/os/lib/std/solver.ls" -> ROM.get(name);
            default -> null;
        };
    }

    private static boolean protectedFile(String name) {
        return solverResource(name) != null || name.startsWith("/os/lib/std/") || name.startsWith("/os/src/loomutils/") || utility(name);
    }

    public String read(String name) throws IOException {
        path(name);
        if (boot) {
            String managed = MpmRegistry.current().files().get(name);
            if (managed != null) return managed;
            if (protectedFile(name) && ROM.containsKey(name)) return ROM.get(name);
        }
        var entry = entries.get(name);
        return entry != null ? entry.text : boot ? ROM.get(name) : null;
    }

    private boolean fixedDirectory(String name) {
        if (name.equals("/")) return true;
        if (!DIRS.contains(name) && !MpmRegistry.DIRECTORIES.contains(name)) return false;
        if (boot) return true;
        if (entries.containsKey(name)) return false;
        String prefix = name + "/";
        String first = entries.ceilingKey(prefix);
        return first != null && first.startsWith(prefix);
    }

    public boolean isDirectory(String name) {
        Entry e = entries.get(name);
        return fixedDirectory(name) || e != null && e.directory();
    }

    private static String parent(String path) {
        int split = path.lastIndexOf('/');
        return split == 0 ? "/" : path.substring(0, split);
    }

    static String join(String dir, String name) { return dir.equals("/") ? "/" + name : dir + "/" + name; }

    public List<String> list(String dir) throws IOException {
        path(dir);
        if (!isDirectory(dir)) throw new IOException(read(dir) == null ? "E_NOENT" : "E_NOTDIR");
        if (children == null) {
            var names = new TreeSet<>(entries.keySet());
            if (boot) {
                names.addAll(MpmRegistry.current().files().keySet());
                names.addAll(MpmRegistry.DIRECTORIES);
                names.addAll(ROM.keySet());
                names.addAll(DIRS);
            } else {
                for (String name : DIRS) if (fixedDirectory(name)) names.add(name);
                for (String name : MpmRegistry.DIRECTORIES) if (fixedDirectory(name)) names.add(name);
            }
            names.remove("/");
            children = new HashMap<>();
            for (String child : names) {
                children.computeIfAbsent(parent(child), k -> new ArrayList<>()).add(child.substring(child.lastIndexOf('/') + 1));
            }
            children.replaceAll((k, v) -> List.copyOf(v));
        }
        return children.getOrDefault(dir, List.of());
    }

    private void writable(String name, boolean directory) throws IOException {
        path(name);
        if (fixedDirectory(name)) throw new IOException("E_ROFS");
        if (!boot) {
            if (name.length() + "/data".length() > 256) throw new IOException("E_PATH");
            return;
        }
        if (name.startsWith(MpmRegistry.BIN) && (directory || !name.endsWith(".exl"))
                || MpmRegistry.current().files().containsKey(name) || name.startsWith(MpmRegistry.LIB)
                || protectedFile(name) || name.startsWith("/data/")) throw new IOException("E_ROFS");
    }

    private void requireParent(String name) throws IOException {
        String dir = parent(name);
        if (!isDirectory(dir)) throw new IOException(read(dir) == null ? "E_NOENT" : "E_NOTDIR");
    }

    public static void requireTextTarget(String path) throws IOException {
        if (path.startsWith("/os/") || path.endsWith(".exl") || path.endsWith(".lvm")) throw new IOException("E_READONLY");
    }

    private static void changedParent(NavigableMap<String, Entry> next, String name) {
        next.computeIfPresent(parent(name), (dir, old) -> old.directory() ? new Entry(null, System.currentTimeMillis()) : old);
    }

    public void save(String name, String content) throws IOException {
        writable(name, false);
        if (isDirectory(name)) throw new IOException("E_ISDIR");
        requireParent(name);
        LoomEncoding.require(content);
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT) throw new IOException("E_FILE_SIZE");
        var next = new TreeMap<>(entries);
        if (boot && content.equals(ROM.get(name))) next.remove(name);
        else next.put(name, new Entry(content, System.currentTimeMillis()));
        if (!entries.containsKey(name)) changedParent(next, name);
        commit(next);
    }

    public void mkdir(String name, boolean parents) throws IOException {
        path(name);
        if (isDirectory(name)) {
            if (parents) return;
            throw new IOException("E_EXIST");
        }
        var next = new TreeMap<>(entries);
        long now = System.currentTimeMillis();
        for (String dir = name; !isDirectory(dir); dir = parent(dir)) {
            if (read(dir) != null) throw new IOException(dir.equals(name) ? "E_EXIST" : "E_NOTDIR");
            writable(dir, true);
            if (!parents) requireParent(dir);
            next.put(dir, new Entry(null, now));
            if (isDirectory(parent(dir))) changedParent(next, dir);
        }
        commit(next);
    }

    public void touch(String name) throws IOException {
        writable(name, false);
        if (boot && ROM.containsKey(name)) throw new IOException("E_ROFS");
        var entry = entries.get(name);
        if (entry == null) save(name, "");
        else {
            var next = new TreeMap<>(entries);
            next.put(name, new Entry(entry.text, System.currentTimeMillis()));
            commit(next);
        }
    }

    private void requireRemovable(String name) throws IOException {
        writable(name, isDirectory(name));
        if (boot && ROM.containsKey(name)) throw new IOException("E_ROFS");
        if (!entries.containsKey(name)) throw new IOException("E_NOENT");
    }

    private void removeFrom(NavigableMap<String,Entry> next, String name) throws IOException {
        requireRemovable(name);
        next.remove(name);
        changedParent(next, name);
        if (isDirectory(name)) {
            String prefix = name + "/";
            var it = next.tailMap(prefix, true).keySet().iterator();
            while (it.hasNext()) {
                String key = it.next();
                if (!key.startsWith(prefix)) break;
                requireRemovable(key);
                it.remove();
            }
        }
    }

    public void remove(String name, boolean directoryOnly, boolean recursive) throws IOException {
        requireRemovable(name);
        if (directoryOnly && !isDirectory(name)) throw new IOException("E_NOTDIR");
        if (isDirectory(name) && !recursive) {
            if (!directoryOnly) throw new IOException("E_ISDIR");
            if (!list(name).isEmpty()) throw new IOException("E_NOTEMPTY");
        }
        var next = new TreeMap<>(entries);
        removeFrom(next, name);
        commit(next);
    }

    public void transfer(String from, LoomVolume target, String to, boolean move, boolean recursive) throws IOException {
        path(from);
        path(to);
        boolean same = image.equals(target.image);
        if (same && boot != target.boot) throw new IOException("E_DUP_VOLUME");
        if (same) target = this;
        if (move) requireRemovable(from);
        boolean dir = isDirectory(from);
        if (!dir && read(from) == null) throw new IOException("E_NOENT");
        if (dir && !move && !recursive) throw new IOException("E_ISDIR");
        if (same && (from.equals(to) || to.startsWith(from + "/") || from.equals("/"))) throw new IOException("E_PATH");
        target.requireParent(to);
        var next = new TreeMap<>(target.entries);
        var queue = new ArrayDeque<String>();
        queue.add(from);
        long now = System.currentTimeMillis();
        while (!queue.isEmpty()) {
            String source = queue.removeFirst();
            String dest = source.equals(from) ? to : join(to, source.substring(from.equals("/") ? 1 : from.length() + 1));
            boolean folder = isDirectory(source);
            target.writable(dest, folder);
            if (target.isDirectory(dest) || target.read(dest) != null) throw new IOException("E_EXIST");
            if (move) requireRemovable(source);
            if (folder) {
                for (String child : list(source)) {
                    String item = join(source, child);
                    if (!boot || !item.equals("/data")) queue.add(item);
                }
            }
            String content = folder ? null : read(source);
            if (!folder && content == null) throw new IOException("E_NOENT");
            if (content != null && content.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT) throw new IOException("E_FILE_SIZE");
            next.put(dest, new Entry(content, move ? modified(source) : now));
        }
        changedParent(next, to);
        if (move && same) removeFrom(next, from);
        target.commit(next);
        if (move && !same) remove(from, false, true);
    }

    private void commit(NavigableMap<String,Entry> next) throws IOException {
        if (next.size() > MAX_ENTRIES) throw new IOException("ENOSPC");
        var encoded = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(encoded)) {
            out.write(snapshot, 0, FactoryVolumes.HEADER_BYTES);
            out.writeInt(MAGIC_V2);
            out.writeInt(next.size());
            for (var item : next.entrySet()) {
                out.writeUTF(item.getKey());
                Entry entry = item.getValue();
                if (entry.directory() || entry.modified != 0) {
                    out.writeInt(entry.directory() ? DIRECTORY : TIMED_FILE);
                    out.writeLong(entry.modified);
                }
                if (!entry.directory()) {
                    byte[] value = entry.text.getBytes(StandardCharsets.UTF_8);
                    out.writeInt(value.length);
                    out.write(value);
                }
                if (encoded.size() + 4 > capacity - reserved()) throw new IOException("ENOSPC");
            }
            var crc = new CRC32();
            crc.update(encoded.toByteArray(), FactoryVolumes.HEADER_BYTES, encoded.size() - FactoryVolumes.HEADER_BYTES);
            out.writeInt((int)crc.getValue());
        }
        byte[] result = encoded.toByteArray();
        if (!Arrays.equals(snapshot, Files.readAllBytes(image))) throw new IOException("E_FILE_CHANGED");
        Path temp = Files.createTempFile(image.getParent(), ".loom-", ".tmp");
        try {
            try (var out = new FileOutputStream(temp.toFile())) {
                out.write(result);
                out.getFD().sync();
            }
            Files.move(temp, image, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            entries = next;
            snapshot = result;
            children = null;
        } finally { Files.deleteIfExists(temp); }
    }
}
