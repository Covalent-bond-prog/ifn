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
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public static String path(String raw) throws IOException {
        if (!raw.startsWith("/") || raw.length() > 256 || raw.indexOf('\\') >= 0
                || raw.chars().anyMatch(Character::isISOControl)) throw new IOException("E_PATH");
        if (raw.equals("/")) return raw;
        for (String part : raw.substring(1).split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IOException("E_PATH");
        return raw;
    }

    private final Path image;
    private final long capacity;
    private final boolean boot;
    private final Map<String,String> files = new TreeMap<>();
    private final byte[] header;

    public LoomVolume(Path image, long capacity, boolean boot) throws IOException {
        this.image = image;
        this.capacity = capacity;
        this.boot = boot;
        if (!Files.isRegularFile(image)) throw new IOException("NO VOLUME");
        long size = Files.size(image);
        if (size < 16 || size > capacity || size > MAX_VOLUME) throw new IOException("E_VOLUME_SIZE");
        byte[] data = Files.readAllBytes(image);
        header = Arrays.copyOf(data, FactoryVolumes.HEADER_BYTES);
        var bytes = ByteBuffer.wrap(header);
        if (bytes.getInt() != 0x49464e56 || bytes.getInt() != 1 || bytes.getLong() != capacity)
            throw new IOException("E_VOLUME_FORMAT");
        if (size == 16) return;
        if (size < 28) throw new IOException("E_VOLUME_FORMAT");
        CRC32 checksum = new CRC32();
        checksum.update(data, 16, data.length - 20);
        if ((int)checksum.getValue() != ByteBuffer.wrap(data, data.length-4, 4).getInt()) throw new IOException("E_VOLUME_CRC");
        try (var in = new DataInputStream(new ByteArrayInputStream(data, 16, data.length-20))) {
            if (in.readInt() != MAGIC) throw new IOException("E_VOLUME_FORMAT");
            int count = in.readInt();
            if (count < 0 || count > 16384) throw new IOException("E_VOLUME_FORMAT");
            for (int i = 0; i < count; i++) {
                String key = path(in.readUTF());
                int len = in.readInt();
                if (len < 0 || len > MAX_TEXT || len > in.available()) throw new IOException("E_VOLUME_FORMAT");
                if (files.put(key, new String(in.readNBytes(len), StandardCharsets.UTF_8)) != null)
                    throw new IOException("E_VOLUME_FORMAT");
            }
            if (in.available() != 0) throw new IOException("E_VOLUME_FORMAT");
        }
    }

    public String read(String name) throws IOException {
        path(name);
        if (boot && MpmRegistry.current().files().containsKey(name)) return MpmRegistry.current().files().get(name);
        if (boot && name.startsWith("/os/lib/std/")) return ROM.get(name);
        return files.getOrDefault(name, boot ? ROM.get(name) : null);
    }

    public boolean isDirectory(String name) { return name.equals("/") || boot && (DIRS.contains(name) || MpmRegistry.DIRECTORIES.contains(name)); }

    public List<String> list(String dir) throws IOException {
        path(dir);
        var entries = new TreeSet<>(files.keySet());
        if (boot) {
            entries.addAll(MpmRegistry.current().files().keySet());
            entries.addAll(MpmRegistry.DIRECTORIES);
            entries.addAll(ROM.keySet());
            entries.addAll(DIRS);
        }
        String prefix = dir.equals("/") ? "/" : dir + "/";
        var names = new TreeSet<String>();
        for (String entry : entries) {
            if (entry.startsWith(prefix) && entry.length() > prefix.length()) {
                String child = entry.substring(prefix.length());
                int slash = child.indexOf('/');
                names.add(slash < 0 ? child : child.substring(0,slash));
            }
        }
        if (names.isEmpty() && !isDirectory(dir)) throw new IOException("E_NOENT");
        return List.copyOf(names);
    }

    public void save(String name, String content) throws IOException {
        path(name);
        boolean command = boot && name.startsWith(MpmRegistry.BIN) && name.endsWith(".exl")
                && !MpmRegistry.current().files().containsKey(name);
        if (boot && (name.startsWith(MpmRegistry.BIN) && !command || name.startsWith(MpmRegistry.LIB) || name.startsWith("/os/lib/std/"))) throw new IOException("E_ROFS");
        if (isDirectory(name)) throw new IOException("E_ISDIR");
        int slash = name.lastIndexOf('/');
        String parent = slash == 0 ? "/" : name.substring(0, slash);
        if (!parent.equals("/") && !(boot && (DIRS.contains(parent) || command && parent.equals("/os/bin")))) throw new IOException("E_NOENT");
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT) throw new IOException("E_FILE_SIZE");
        var next = new TreeMap<>(files);
        if (boot && content.equals(ROM.get(name))) next.remove(name);
        else next.put(name, content);
        var encoded = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(encoded)) {
            out.write(header);
            out.writeInt(MAGIC);
            out.writeInt(next.size());
            for (var entry : next.entrySet()) {
                out.writeUTF(entry.getKey());
                byte[] value = entry.getValue().getBytes(StandardCharsets.UTF_8);
                out.writeInt(value.length);
                out.write(value);
            }
            var crc = new CRC32();
            crc.update(encoded.toByteArray(), header.length, encoded.size()-header.length);
            out.writeInt((int)crc.getValue());
        }
        if (encoded.size() > capacity - capacity / 20) throw new IOException("ENOSPC");
        Path temp = Files.createTempFile(image.getParent(), ".loom-", ".tmp");
        try {
            try (var out = new FileOutputStream(temp.toFile())) {
                encoded.writeTo(out);
                out.getFD().sync();
            }
            Files.move(temp,image,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            files.clear();
            files.putAll(next);
        } finally { Files.deleteIfExists(temp); }
    }
}
