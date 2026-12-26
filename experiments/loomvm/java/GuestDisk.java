import com.covalent.ifn.loom.mpm.GitHistory;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

final class GuestDisk implements GitHistory.Files {
    final GuestMpm mpm;
    private GitHistory.Files mounted;

    static GuestDisk mounted(GuestMpm mpm, GitHistory.Files volume) {
        var disk = new GuestDisk(false, mpm);
        disk.mounted = volume;
        mpm.descriptors().forEach((name, body) -> disk.files.put(name, body.getBytes(StandardCharsets.UTF_8)));
        return disk;
    }

    private byte[] contents(String path) {
        if (mounted == null || files.containsKey(path)) return files.get(path);
        try {
            String value = mounted.read(path);
            return value == null ? null : encode(value);
        } catch (IOException error) { throw new IllegalArgumentException(error.getMessage(), error); }
    }
    static final List<String> DEMOS = List.of("hello.ls", "demo.js", "move.sfm");
    private static final List<String> COMMAND_PATH = List.of("/os/bin", "/bin");
    private static final Set<String> NEED_ARGUMENTS = Set.of("cat", "run", "kill", "send", "js", "sfm",
            "write", "append", "check", "lsc");
    private static final String UNKNOWN = "Unknown command. Try help.";
    private static final int MAX_FILES = 1024, MAX_BYTES = 1 << 20;
    private static final int LIMIT = L100Image.MAX_TEXT, PAGE = 127;
    private static final int DEVELOPMENT_LIMIT = 262_144;
    private final boolean development;
    private final int fileLimit, volumeLimit, countLimit;
    private final Map<String, byte[]> files = new HashMap<>();
    private final Map<String, byte[]> listings = new HashMap<>();
    private final Set<String> temporary = new HashSet<>();
    private final Map<Long, Stage> stages = new HashMap<>();
    private int stagedBytes;
    private int temporaryBytes;
    private long version;

    private GuestDisk(GuestDisk disk) {
        this(disk.development, disk.mpm);
        files.putAll(disk.files);
        listings.putAll(disk.listings);
    }

    GuestDisk session() { return new GuestDisk(this); }
    long version() { return version; }
    boolean development() { return development; }
    boolean installed() { return mounted != null; }
    GitHistory.Files volume() { return mounted == null ? this : mounted; }

    static GuestDisk development(Map<String, String> boot, Map<String, String> data) {
        return new GuestDisk(boot, data, true, GuestMpm.LOCAL);
    }

    private GuestDisk(boolean development, GuestMpm mpm) {
        this.mpm = mpm;
        this.development = development;
        fileLimit = development ? DEVELOPMENT_LIMIT : LIMIT;
        volumeLimit = development ? 1 << 20 : 65_536;
        countLimit = development ? 128 : 16;
    }

    static GuestDisk mount(Path root) throws IOException {
        return mount(root, null);
    }

    static GuestDisk mount(Path root, Path external) throws IOException {
        return mount(root, external, false);
    }

    static GuestDisk mountTerminal(Path root, Path external) throws IOException {
        return mount(root, external, true);
    }

    private static GuestDisk mount(Path root, Path external, boolean commands) throws IOException {
        var source = new HashMap<String, String>();
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) throw new IOException("E_VOLUME");
        var paths = new TreeSet<>(List.of("os/kernel.lvm", "bin/answer.lvm", "bin/echo.lvm", "bin/loop.lvm", "etc/motd"));
        for (String demo : DEMOS) paths.add("home/" + demo);
        if (commands) {
            for (String directory : COMMAND_PATH) {
                Path parent = root.resolve(directory.substring(1));
                if (!Files.isDirectory(parent.getParent(), LinkOption.NOFOLLOW_LINKS)) throw new IOException("E_VOLUME");
                if (Files.notExists(parent, LinkOption.NOFOLLOW_LINKS)) continue;
                if (!Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS)) throw new IOException("E_VOLUME");
                try (var entries = Files.newDirectoryStream(parent, "*.exl")) {
                    for (Path entry : entries) {
                        String name = entry.getFileName().toString();
                        if (!name.endsWith(".exl")) continue;
                        paths.add(directory.substring(1) + "/" + name);
                        if (paths.size() > MAX_FILES) throw new IOException("E_VOLUME_SIZE");
                    }
                }
            }
        }
        int bytes = 0;
        for (String path : paths) {
            Path file = root.resolve(path);
            if (!Files.isDirectory(file.getParent(), LinkOption.NOFOLLOW_LINKS)) throw new IOException("E_VOLUME");
            String text = snapshot(file);
            bytes += validate("/" + path, false) + text.getBytes(StandardCharsets.UTF_8).length;
            if (bytes > MAX_BYTES) throw new IOException("E_VOLUME_SIZE");
            source.put("/" + path, text);
        }
        if (external == null) return new GuestDisk(source, null);
        if (external.getFileName() == null) throw new IOException("E_PATH");
        String name = external.getFileName().toString();
        if (!script(name) && !executable(name)) throw new IOException("E_SUFFIX");
        if (validate("/data/" + name, false) > 108 || name.contains(" ")) throw new IOException("E_PATH");
        return new GuestDisk(source, Map.of("/" + name, snapshot(external)));
    }

    private static String snapshot(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("E_VOLUME");
        try (var stream = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] value = stream.readNBytes(LIMIT + 1);
            if (value.length > LIMIT) throw new IOException("E_FILE_SIZE");
            return utf8(value, 0);
        }
    }

    GuestDisk(Map<String, String> boot, Map<String, String> data) {
        this(boot, data, false, GuestMpm.LOCAL);
    }

    GuestDisk(Map<String, String> boot, Map<String, String> data, boolean development, GuestMpm mpm) {
        this(development, mpm);
        var directories = new HashMap<String, TreeSet<String>>();
        directories.put("/", new TreeSet<>());
        if (development) {
            for (String dir : List.of("bin", "home")) {
                directories.get("/").add(dir + "/");
                directories.put("/" + dir, new TreeSet<>());
            }
        }
        if (data != null) {
            directories.get("/").add("data/");
            directories.put("/data", new TreeSet<>());
            add(data, "/data", directories);
        }
        add(boot, "", directories);
        add(mpm.descriptors(), "", directories);
        for (var dir : directories.entrySet()) {
            byte[] list = String.join("\n", dir.getValue()).getBytes(StandardCharsets.UTF_8);
            if (list.length > fileLimit) throw new IllegalArgumentException("E_FILE_SIZE");
            listings.put(dir.getKey(), list);
        }
    }

    private void add(Map<String, String> source, String prefix, Map<String, TreeSet<String>> directories) {
        int bytes = 0;
        if (source.size() > MAX_FILES) throw new IllegalArgumentException("E_VOLUME_SIZE");
        for (var entry : source.entrySet()) {
            String path = prefix + entry.getKey();
            int pathBytes = validate(path);
            if (!entry.getKey().startsWith("/") || path.equals("/") || directories.containsKey(path)
                    || (prefix.isEmpty() && (path.equals("/data") || path.startsWith("/data/"))))
                throw new IllegalArgumentException("E_PATH");
            String value = entry.getValue();
            if (value.length() > fileLimit || !StandardCharsets.UTF_8.newEncoder().canEncode(value))
                throw new IllegalArgumentException("E_FILE_SIZE");
            byte[] content = value.getBytes(StandardCharsets.UTF_8);
            if (content.length > fileLimit) throw new IllegalArgumentException("E_FILE_SIZE");
            bytes += pathBytes + content.length;
            if (bytes > MAX_BYTES) throw new IllegalArgumentException("E_VOLUME_SIZE");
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

    private static byte[] encode(String text) {
        if (text.codePoints().anyMatch(c -> c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE))
            throw new IllegalArgumentException("E_ENCODING");
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private int validate(String path) { return validate(path, installed()); }

    private static int validate(String path, boolean installed) {
        if (path.equals("/")) return 1;
        if (!path.startsWith("/") || path.length() > (installed ? 256 : 254) || path.indexOf('\\') >= 0
                || path.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("E_PATH");
        if (!StandardCharsets.UTF_8.newEncoder().canEncode(path))
            throw new IllegalArgumentException(installed ? "E_ENCODING" : "E_PATH");
        int bytes = path.getBytes(StandardCharsets.UTF_8).length;
        if (!installed && bytes > 254) throw new IllegalArgumentException("E_PATH");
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
        path = mpm.resolve(path);
        byte[] content = op == 1 ? listings.get(path) : contents(path);
        if (content == null) {
            if (files.containsKey(path)) throw new IllegalArgumentException("E_NOTDIR");
            if (listings.containsKey(path)) throw new IllegalArgumentException("E_ISDIR");
            throw new IllegalArgumentException("E_NOENT");
        }
        return content;
    }

    L100Image kernel() {
        return L100Image.decode(utf8(lookup(2, "/os/kernel.lvm"), 0), true, development);
    }

    private static String first(byte[] request) {
        String text = utf8(request, 0);
        int split = text.indexOf(0);
        return split < 0 ? text : text.substring(0, split);
    }

    int launchCost(byte[] request) {
        return cost(3, request);
    }

    int cost(int op, byte[] request) {
        try {
            String path = op == 3 ? launchPath(request) : first(request);
            int size = op == 7 ? request.length : lookup(2, path).length;
            if (op == 8) size += request.length;
            int pages = Math.max(1, (size + PAGE - 1) / PAGE);
            return pages * (op == 4 || op == 5 || op == 6 || op == 9 || op == 3 && script(path) ? 12 : 4);
        } catch (IllegalArgumentException invalid) {
            return 4;
        }
    }

    static boolean script(String path) {
        return path.endsWith(".ls") || path.endsWith(".js") || path.endsWith(".sfm");
    }

    private static boolean executable(String path) {
        return path.endsWith(".exl") || path.endsWith(".lvm");
    }

    String source(String path) { return utf8(lookup(2, path), 0); }
    static String path(byte[] request) { return utf8(request, 0); }

    void edit(int op, byte[] request) {
        String text = utf8(request, 0);
        int split = text.indexOf(0);
        if (split <= 0 || text.indexOf(0, split + 1) >= 0) throw new IllegalArgumentException("E_ARGUMENTS");
        String path = text.substring(0, split), rest = text.substring(split + 1);
        if (op == 4) {
            if (!path.endsWith(".ls") || !executable(rest)) throw new IllegalArgumentException("E_SUFFIX");
            checkTarget(rest, "/bin");
            store(rest, L100Image.encode(LoomCompiler.compile(this, path), false, 0, development)
                    .getBytes(StandardCharsets.US_ASCII));
        } else {
            if (!script(path)) throw new IllegalArgumentException("E_SUFFIX");
            checkTarget(path, "/home");
            store(path, (op == 8 ? source(path) + "\n" + rest : rest).getBytes(StandardCharsets.UTF_8));
        }
    }

    private void checkTarget(String path, String parent) {
        validate(path);
        if (mounted != null) {
            if (path.startsWith("/os/") && !(path.startsWith("/os/bin/") && path.endsWith(".exl")))
                throw new IllegalArgumentException("E_READONLY");
            return;
        }
        if (!path.startsWith(parent + "/") || path.lastIndexOf('/') != parent.length() || path.contains(" ")
                || listings.containsKey(path) || files.containsKey(path) && !temporary.contains(path))
            throw new IllegalArgumentException("E_READONLY");
        if (!listings.containsKey(parent)) throw new IllegalArgumentException("E_NOENT");
    }

    @Override public boolean directory(String path) throws IOException {
        return mounted != null ? mounted.directory(path) : path.equals("/home") && listings.containsKey(path);
    }

    @Override public String read(String path) {
        validate(path);
        byte[] content = contents(path);
        return content == null ? null : utf8(content, 0);
    }

    @Override public void save(String path, String value) throws IOException {
        try {
            checkTarget(path, "/home");
            store(path, encode(value));
        } catch (IllegalArgumentException invalid) { throw new IOException(invalid.getMessage()); }
    }

    private void store(String path, byte[] content) {
        if (content.length > fileLimit) throw new IllegalArgumentException("E_FILE_SIZE");
        if (mounted != null) {
            try { mounted.save(path, utf8(content, 0)); }
            catch (IOException error) { throw new IllegalArgumentException(error.getMessage(), error); }
            version++;
            return;
        }
        boolean create = !temporary.contains(path);
        int size = temporaryBytes + content.length + (create ? validate(path) : -files.get(path).length);
        if (size > volumeLimit || create && temporary.size() >= countLimit) throw new IllegalArgumentException("E_VOLUME_SIZE");
        if (create) {
            String dir = path.substring(0, path.lastIndexOf('/'));
            var names = new TreeSet<>(utf8(listings.get(dir), 0).lines().toList());
            names.add(path.substring(dir.length() + 1));
            byte[] listing = String.join("\n", names).getBytes(StandardCharsets.UTF_8);
            if (listing.length > fileLimit) throw new IllegalArgumentException("E_FILE_SIZE");
            listings.put(dir, listing);
            temporary.add(path);
        }
        temporaryBytes = size;
        files.put(path, content);
        version++;
    }

    private static final class Stage {
        private static final int BLOCK = 1024;
        final String path;
        final byte[] original;
        final ArrayList<byte[]> pages = new ArrayList<>();
        int size;

        Stage(String path, byte[] original) {
            this.path = path;
            this.original = original;
        }

        void append(byte[] source, int start, int count) {
            while (count > 0) {
                int position = size % BLOCK;
                if (position == 0) pages.add(new byte[BLOCK]);
                int part = Math.min(count, BLOCK - position);
                System.arraycopy(source, start, pages.getLast(), position, part);
                size += part;
                start += part;
                count -= part;
            }
        }

        byte[] snapshot() {
            byte[] data = new byte[size];
            int offset = 0;
            for (byte[] page : pages) {
                int n = Math.min(BLOCK, size - offset);
                System.arraycopy(page, 0, data, offset, n);
                offset += n;
            }
            return data;
        }
    }

    int read(String path, long offset, byte[] destination, int start, int length) {
        byte[] data = lookup(2, path);
        if (offset < 0) throw new IllegalArgumentException("E_OFFSET");
        if (offset >= data.length) return 0;
        int count = Math.min(length, data.length - (int) offset);
        System.arraycopy(data, (int) offset, destination, start, count);
        return count;
    }

    int write(long owner, String path, long offset, byte[] source, int start, int length) {
        checkTarget(path, executable(path) ? "/bin" : "/home");
        Stage stage = stages.get(owner);
        if (stage == null) {
            if (offset != 0) throw new IllegalArgumentException("E_OFFSET");
            stage = new Stage(path, contents(path));
            stages.put(owner, stage);
        }
        if (!stage.path.equals(path) || offset != stage.size) throw new IllegalArgumentException("E_OFFSET");
        if (stage.size + length > fileLimit) throw new IllegalArgumentException("E_FILE_SIZE");
        if (stagedBytes + length > volumeLimit) throw new IllegalArgumentException("E_VOLUME_SIZE");
        stage.append(source, start, length);
        stagedBytes += length;
        return length;
    }

    int commitCost(long owner) {
        Stage stage = stages.get(owner);
        return stage == null ? 4 : 4 * Math.max(1, (stage.size + PAGE - 1) / PAGE);
    }

    void cancel(long owner) {
        Stage stage = stages.remove(owner);
        if (stage != null) stagedBytes -= stage.size;
    }

    void finish(long owner, String path, boolean commit) {
        Stage stage = stages.get(owner);
        if (stage == null || !stage.path.equals(path)) throw new IllegalArgumentException("E_OFFSET");
        cancel(owner);
        if (!commit) return;
        if (mounted == null ? stage.original != files.get(path) : !java.util.Arrays.equals(stage.original, contents(path)))
            throw new IllegalArgumentException("E_CHANGED");
        byte[] content = stage.snapshot();
        String text = utf8(content, 0);
        if (executable(path)) L100Image.decode(text, false, development);
        store(path, content);
    }

    String launchPath(byte[] request) {
        String target = path(request);
        boolean command = target.endsWith("\0");
        if (!command && target.startsWith("/")) {
            validate(target);
            if (target.contains(" ")) throw new IllegalArgumentException("E_ARGUMENTS");
            if (files.containsKey(target) || listings.containsKey(target) || target.lastIndexOf('.') > target.lastIndexOf('/'))
                return target;
            return target + ".exl";
        }
        String line = command ? target.substring(0, target.length() - 1) : target;
        int space = line.indexOf(' ');
        String name = space < 0 ? line : line.substring(0, space);
        if (command && NEED_ARGUMENTS.contains(name)) throw new IllegalArgumentException(UNKNOWN);
        String stem = name.endsWith(".exl") ? name.substring(0, name.length() - 4) : name;
        if (stem.isEmpty() || !stem.codePoints().allMatch(c -> Character.isLetterOrDigit(c) || c == '_' || c == '-'))
            throw new IllegalArgumentException(command ? UNKNOWN : "E_PATH");
        for (String directory : COMMAND_PATH) {
            String path = directory + "/" + stem + ".exl";
            if (files.containsKey(path)) {
                if (space >= 0) throw new IllegalArgumentException("E_ARGUMENTS");
                return path;
            }
        }
        throw new IllegalArgumentException(command ? UNKNOWN : "E_NOENT");
    }

    L100Image program(String path) {
        byte[] image = lookup(2, path);
        try {
            if (image.length > fileLimit) throw new IllegalArgumentException("E_FILE_SIZE");
            String text = utf8(image, 0);
            if (text.startsWith("\ufeff")) text = text.substring(1);
            if (text.endsWith("\r\n")) text = text.substring(0, text.length() - 2);
            else if (text.endsWith("\n") || text.endsWith("\r")) text = text.substring(0, text.length() - 1);
            return L100Image.decode(text, false, development);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("IFN-1603");
        }
    }

    byte[] page(int op, byte[] request) {
        try {
            if (request.length < 3 || (op != 1 && op != 2)) throw new IllegalArgumentException("E_PATH");
            return page(lookup(op, utf8(request, 2)), request);
        } catch (IllegalArgumentException e) {
            return ((char) 2 + e.getMessage()).getBytes(StandardCharsets.UTF_8);
        }
    }

    static byte[] page(byte[] content, byte[] request) {
        try {
            int start = (request[0] & 255) | (request[1] & 255) << 8;
            if (content.length > 65_535) throw new IllegalArgumentException("E_FILE_SIZE");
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
