import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

final class GuestDisk {
    private static final int LIMIT = 16_384, PAGE = 127;
    private final Map<String, byte[]> files = new HashMap<>();
    private final Map<String, byte[]> listings = new HashMap<>();

    static GuestDisk mount(Path root) throws IOException {
        var source = new HashMap<String, String>();
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) throw new IOException("E_VOLUME");
        for (String path : new String[]{"os/kernel.lvm", "bin/answer.lvm", "bin/echo.lvm", "bin/loop.lvm", "etc/motd"}) {
            Path file = root.resolve(path);
            if (!Files.isDirectory(file.getParent(), LinkOption.NOFOLLOW_LINKS)
                    || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("E_VOLUME");
            try (var stream = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                byte[] value = stream.readNBytes(LIMIT + 1);
                if (value.length > LIMIT) throw new IOException("E_FILE_SIZE");
                source.put("/" + path, utf8(value, 0));
            }
        }
        return new GuestDisk(source, null);
    }

    GuestDisk(Map<String, String> boot, Map<String, String> data) {
        var directories = new HashMap<String, TreeSet<String>>();
        directories.put("/", new TreeSet<>());
        if (data != null) {
            directories.get("/").add("data/");
            directories.put("/data", new TreeSet<>());
            add(data, "/data", directories);
        }
        add(boot, "", directories);
        for (var dir : directories.entrySet()) {
            byte[] list = String.join("\n", dir.getValue()).getBytes(StandardCharsets.UTF_8);
            if (list.length > LIMIT) throw new IllegalArgumentException("E_FILE_SIZE");
            listings.put(dir.getKey(), list);
        }
    }

    private void add(Map<String, String> source, String prefix, Map<String, TreeSet<String>> directories) {
        int bytes = 0;
        if (source.size() > 1024) throw new IllegalArgumentException("E_VOLUME_SIZE");
        for (var entry : source.entrySet()) {
            String path = prefix + entry.getKey();
            int pathBytes = validate(path);
            if (!entry.getKey().startsWith("/") || path.equals("/") || directories.containsKey(path)
                    || (prefix.isEmpty() && (path.equals("/data") || path.startsWith("/data/"))))
                throw new IllegalArgumentException("E_PATH");
            String value = entry.getValue();
            if (value.length() > LIMIT || !StandardCharsets.UTF_8.newEncoder().canEncode(value))
                throw new IllegalArgumentException("E_FILE_SIZE");
            byte[] content = value.getBytes(StandardCharsets.UTF_8);
            if (content.length > LIMIT) throw new IllegalArgumentException("E_FILE_SIZE");
            bytes += pathBytes + content.length;
            if (bytes > 1 << 20) throw new IllegalArgumentException("E_VOLUME_SIZE");
            files.put(path, content);
            String parent = "/";
            for (int start = 1; ; ) {
                int slash = path.indexOf('/', start);
                if (slash < 0) {
                    directories.get(parent).add(path.substring(start));
                    break;
                }
                directories.get(parent).add(path.substring(start, slash + 1));
                parent = path.substring(0, slash);
                if (files.containsKey(parent)) throw new IllegalArgumentException("E_NOTDIR");
                directories.computeIfAbsent(parent, ignored -> new TreeSet<>());
                start = slash + 1;
            }
        }
    }

    private static int validate(String path) {
        if (path.equals("/")) return 1;
        if (!path.startsWith("/") || path.length() > 254 || path.indexOf('\\') >= 0
                || path.chars().anyMatch(Character::isISOControl) || !StandardCharsets.UTF_8.newEncoder().canEncode(path))
            throw new IllegalArgumentException("E_PATH");
        int bytes = path.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > 254) throw new IllegalArgumentException("E_PATH");
        for (String part : path.substring(1).split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IllegalArgumentException("E_PATH");
        return bytes;
    }

    private static String utf8(byte[] input, int start) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(input, start, input.length - start)).toString();
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("E_UTF8");
        }
    }

    private byte[] lookup(int op, String path) {
        validate(path);
        byte[] content = (op == 1 ? listings : files).get(path);
        if (content == null) {
            if (files.containsKey(path)) throw new IllegalArgumentException("E_NOTDIR");
            if (listings.containsKey(path)) throw new IllegalArgumentException("E_ISDIR");
            throw new IllegalArgumentException("E_NOENT");
        }
        return content;
    }

    L100Image kernel() {
        return L100Image.decode(utf8(lookup(2, "/os/kernel.lvm"), 0), true);
    }

    int launchCost(byte[] request) {
        try {
            int size = lookup(2, utf8(request, 0)).length;
            return 4 * Math.max(1, (size + PAGE - 1) / PAGE);
        } catch (IllegalArgumentException invalid) {
            return 4;
        }
    }

    L100Image program(byte[] request) {
        byte[] image = lookup(2, utf8(request, 0));
        try {
            return L100Image.decode(utf8(image, 0), false);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("IFN-1603");
        }
    }

    byte[] page(int op, byte[] request) {
        try {
            if (request.length < 3 || (op != 1 && op != 2)) throw new IllegalArgumentException("E_PATH");
            int start = (request[0] & 255) | (request[1] & 255) << 8;
            byte[] content = lookup(op, utf8(request, 2));
            if (start > content.length || (start < content.length && (content[start] & 192) == 128))
                throw new IllegalArgumentException("E_OFFSET");
            int end = Math.min(start + PAGE, content.length);
            while (end < content.length && (content[end] & 192) == 128) end--;
            byte[] result = new byte[1 + end - start];
            if (end < content.length) result[0] = 1;
            System.arraycopy(content, start, result, 1, end - start);
            return result;
        } catch (IllegalArgumentException e) {
            return ((char) 2 + e.getMessage()).getBytes(StandardCharsets.UTF_8);
        }
    }
}
