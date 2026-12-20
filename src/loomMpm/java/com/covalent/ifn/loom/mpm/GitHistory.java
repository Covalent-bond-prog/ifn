package com.covalent.ifn.loom.mpm;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.regex.Pattern;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class GitHistory {
    private static final String HEADER = "LoomOS Git 2\n";
    private static final String IDENTITY = "LoomOS <factory@loom.invalid> ";
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}._+ -]{1,200}");
    private static final int LIMIT = 32;
    private static final int MAX_TEXT = 16384;

    private GitHistory() {}

    public interface Files {
        String read(String path) throws IOException;
        void save(String path, String value) throws IOException;
        boolean directory(String path) throws IOException;
    }

    public static String run(Files files, String op, List<String> args) throws IOException {
        boolean directory = switch (op) {
            case "init", "log", "export" -> true;
            case "status", "commit", "show", "restore" -> false;
            default -> throw new IOException("E_FUNCTION");
        };
        int arity = op.equals("commit") || op.equals("show") || op.equals("restore") ? 2 : 1;
        if (args.size() != arity) throw new IOException("E_ARITY");
        String path = args.getFirst();
        if (path.equals("/os") || path.startsWith("/os/") || path.equals("/bin") || path.startsWith("/bin/"))
            throw new IOException("E_ROFS");
        if (!path.startsWith("/") || path.length() > 256 || path.contains("//")) throw new IOException("E_GIT_PATH");
        int split = path.lastIndexOf('/');
        String dir = directory ? path : split == 0 ? "/" : path.substring(0, split);
        String file = directory ? null : path.substring(split + 1);
        if (!dir.equals("/") && !validName(dir.substring(1))) throw new IOException("E_GIT_PATH");
        if (!directory && (!validName(file) || path.equals("/data") || files.directory(path)))
            throw new IOException("E_GIT_PATH");
        if (!files.directory(dir)) throw new IOException("E_NOENT");
        String prefix = dir.equals("/") ? "/" : dir + "/";
        var repo = new Repository(files, prefix, file, op.equals("init"));
        return switch (op) {
            case "init" -> repo.init();
            case "status" -> repo.status();
            case "commit" -> repo.commit(args.get(1));
            case "log" -> repo.log();
            case "show" -> repo.show(args.get(1));
            case "restore" -> repo.restore(args.get(1));
            case "export" -> repo.export();
            default -> throw new IOException("E_FUNCTION");
        };
    }

    private static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches() && name.equals(name.strip()) && !name.endsWith(".")
                && !name.equalsIgnoreCase(".git") && !name.equalsIgnoreCase(".loomgit");
    }

    private static boolean validMessage(String message) {
        return message != null && !message.isBlank() && message.length() <= 100 && UTF_8.newEncoder().canEncode(message)
                && message.chars().noneMatch(Character::isISOControl);
    }

    private static void checkSize(String text) throws IOException {
        if (text.length() > MAX_TEXT || text.getBytes(UTF_8).length > MAX_TEXT) throw new IOException("E_FILE_SIZE");
    }

    private record Change(String name, String text, String message, long time, String id) {
        String stamp() { return IDENTITY + time + " +0000"; }
    }

    private static final class Repository {
        final Files volume;
        final String history, file, work;
        final List<Change> changes = new ArrayList<>();
        final Map<byte[], byte[]> tree = new TreeMap<>(Arrays::compareUnsigned);
        final String stored;

        Repository(Files volume, String prefix, String file, boolean create) throws IOException {
            this.volume = volume;
            this.file = file;
            history = prefix + ".loomgit";
            work = file == null ? null : prefix + file;
            stored = volume.read(history);
            if (create) {
                if (stored != null) throw new IOException("E_GIT_EXISTS");
                return;
            }
            if (stored == null) throw new IOException("E_GIT_INIT");
            checkSize(stored);
            if (!stored.startsWith(HEADER) || !UTF_8.newEncoder().canEncode(stored)) throw new IOException("E_GIT_FORMAT");
            try {
                for (int cursor = HEADER.length(); cursor < stored.length();) {
                    int end = stored.indexOf('\n', cursor);
                    if (end < 0 || end - cursor > 80 || changes.size() == LIMIT) throw new IOException("E_GIT_FORMAT");
                    String[] meta = stored.substring(cursor, end).split(" ", -1);
                    if (meta.length != 3) throw new IOException("E_GIT_FORMAT");
                    long time = Long.parseLong(meta[0]);
                    int size = Integer.parseInt(meta[1]);
                    if (time < 0 || size < 0 || size > MAX_TEXT) throw new IOException("E_GIT_FORMAT");
                    int nameEnd = stored.indexOf('\n', end + 1);
                    int msgEnd = stored.indexOf('\n', nameEnd + 1);
                    if (nameEnd < 0 || msgEnd < 0) throw new IOException("E_GIT_FORMAT");
                    String name = stored.substring(end + 1, nameEnd), message = stored.substring(nameEnd + 1, msgEnd);
                    cursor = msgEnd + 1 + size;
                    if (cursor >= stored.length() || stored.charAt(cursor) != '\n' || !validName(name) || !validMessage(message))
                        throw new IOException("E_GIT_FORMAT");
                    var change = new Change(name, stored.substring(msgEnd + 1, cursor), message, time, meta[2]);
                    if (!id(change).equals(change.id)) throw new IOException("E_GIT_FORMAT");
                    changes.add(change);
                    cursor++;
                }
            } catch (NumberFormatException ex) {
                throw new IOException("E_GIT_FORMAT", ex);
            }
        }

        String init() throws IOException {
            volume.save(history, HEADER);
            return "OK";
        }

        String version(int index) {
            for (int i = index; i >= 0; i--) {
                var change = changes.get(i);
                if (file.equals(change.name)) return change.text;
            }
            return null;
        }

        String status() throws IOException {
            String head = version(changes.size() - 1);
            if (head == null) return "untracked";
            String value = volume.read(work);
            return value == null ? "missing" : value.equals(head) ? "clean" : "modified";
        }

        String commit(String message) throws IOException {
            if (!validMessage(message)) throw new IOException("E_GIT_MESSAGE");
            String value = volume.read(work);
            if (value == null) throw new IOException("E_NOENT");
            checkSize(value);
            if (!UTF_8.newEncoder().canEncode(value)) throw new IOException("E_GIT_FORMAT");
            if (value.equals(version(changes.size() - 1))) throw new IOException("E_GIT_UNCHANGED");
            if (changes.size() == LIMIT) throw new IOException("E_GIT_FULL");
            var change = new Change(file, value, message, Instant.now().getEpochSecond(), null);
            String id = id(change);
            String updated = stored + change.time + " " + value.length() + " " + id + "\n" + file + "\n"
                    + message + "\n" + value + "\n";
            checkSize(updated);
            volume.save(history, updated);
            return id;
        }

        String log() {
            var lines = new StringJoiner("\n");
            for (var change : changes.reversed()) lines.add(change.id.substring(0, 12) + " " + change.message);
            return lines.toString();
        }

        String show(String ref) throws IOException {
            int index = -1;
            if (ref.equals("HEAD")) index = changes.size() - 1;
            else if (ref.matches("HEAD~[0-9]{1,2}")) index = changes.size() - 1 - Integer.parseInt(ref.substring(5));
            else if (ref.matches("[0-9a-f]{7,40}")) {
                for (int i = 0; i < changes.size(); i++) if (changes.get(i).id.startsWith(ref)) {
                    if (index != -1) throw new IOException("E_GIT_AMBIGUOUS");
                    index = i;
                }
            }
            if (index < 0) throw new IOException("E_GIT_REV");
            String value = version(index);
            if (value == null) throw new IOException("E_NOENT");
            return value;
        }

        String restore(String ref) throws IOException {
            String value = show(ref);
            String current = volume.read(work);
            if (current != null && changes.stream().noneMatch(c -> c.name.equals(file) && c.text.equals(current)))
                throw new IOException("E_GIT_DIRTY");
            if (!value.equals(current)) volume.save(work, value);
            return "OK";
        }

        String id(Change change) {
            tree.put(change.name.getBytes(UTF_8), object("blob", change.text.getBytes(UTF_8)));
            var entries = new ByteArrayOutputStream();
            tree.forEach((name, blob) -> {
                entries.writeBytes("100644 ".getBytes(UTF_8));
                entries.writeBytes(name);
                entries.write(0);
                entries.writeBytes(blob);
            });
            String root = HexFormat.of().formatHex(object("tree", entries.toByteArray()));
            String parent = changes.isEmpty() ? "" : "parent " + changes.getLast().id + "\n";
            String body = "tree " + root + "\n" + parent + "author " + change.stamp()
                    + "\ncommitter " + change.stamp() + "\n\n" + change.message + "\n";
            return HexFormat.of().formatHex(object("commit", body.getBytes(UTF_8)));
        }

        String export() throws IOException {
            var stream = new StringBuilder();
            for (var change : changes) {
                stream.append("commit refs/heads/main\ncommitter ").append(change.stamp()).append('\n');
                data(stream, change.message + "\n");
                stream.append("M 100644 inline ").append(change.name).append('\n');
                data(stream, change.text);
                stream.append('\n');
            }
            String result = stream.append("done\n").toString();
            checkSize(result);
            return result;
        }

        private static void data(StringBuilder stream, String text) {
            stream.append("data ").append(text.getBytes(UTF_8).length).append('\n').append(text).append('\n');
        }

        private static byte[] object(String type, byte[] bytes) {
            try {
                var digest = MessageDigest.getInstance("SHA-1");
                digest.update((type + " " + bytes.length + "\0").getBytes(UTF_8));
                return digest.digest(bytes);
            } catch (NoSuchAlgorithmException unavailable) {
                throw new IllegalStateException(unavailable);
            }
        }
    }
}
