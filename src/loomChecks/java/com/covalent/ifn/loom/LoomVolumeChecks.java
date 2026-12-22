package com.covalent.ifn.loom;

import com.covalent.ifn.storage.FactoryVolumes;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;

final class LoomVolumeChecks {
    private interface Op { void run() throws IOException; }
    private static void expect(String fault, Op operation) throws IOException {
        try { operation.run(); }
        catch (IOException ex) {
            if (fault.equals(ex.getMessage())) return;
            throw new AssertionError("Expected " + fault + ", got " + ex, ex);
        }
        throw new AssertionError("Expected " + fault);
    }
    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
    }
    private static void legacy(Path disk) throws IOException {
        var raw = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(raw)) {
            out.writeInt(0x4c465331);
            out.writeInt(2);
            for (var path : List.of("/home/old.ls", "/jobs/other.ls")) {
                out.writeUTF(path);
                out.writeInt(3);
                out.writeBytes("old");
            }
            var crc = new CRC32();
            crc.update(raw.toByteArray());
            out.writeInt((int)crc.getValue());
        }
        Files.write(disk, raw.toByteArray(), StandardOpenOption.APPEND);
    }
    private static void encoding(Path disk, int capacity) throws IOException {
        String sample = "中🧶文";
        var prefixes = List.of("", "中", "中", "中🧶", sample, sample);
        var suffixes = List.of("", "文", "文", "🧶文", sample, sample);
        for (int n = 0; n < prefixes.size(); n++) {
            check(LoomEncoding.prefix(sample, n).equals(prefixes.get(n)), "Intact prefix at " + n);
            check(LoomEncoding.suffix(sample, n).equals(suffixes.get(n)), "Intact suffix at " + n);
        }
        String edge = "x".repeat(255);
        check(LoomEncoding.prefix(edge + "🧶", 256).equals(edge) && LoomEncoding.suffix("🧶" + edge, 256).equals(edge),
                "Shell log boundary between surrogate halves");
        check(LoomEncoding.source("").isEmpty() && LoomEncoding.source("\uFEFF").isEmpty()
                && LoomEncoding.source("\uFEFF\uFEFF🧶\r\n\r中\uFEFF文\r").equals("\uFEFF🧶\n\n中\uFEFF文\n"),
                "Remove one leading BOM and normalize only source line endings");

        check(FactoryVolumes.format(disk, capacity), "Format encoding fixture");
        var volume = new LoomVolume(disk, capacity, false);
        String path = "/工厂 🧶\uFFFD", value = "\uFEFF\uFFFD\r\n🧶\r";
        volume.save(path, value);
        byte[] image = Files.readAllBytes(disk);
        check(ByteBuffer.wrap(image).getInt(FactoryVolumes.HEADER_BYTES) == 0x4c465332, "LFS2 encoding fixture");
        check(value.equals(new LoomVolume(disk, capacity, false).read(path)), "Literal U+FFFD, BOM, emoji and CR survive remount");
        for (String malformed : List.of("\uD800", "\uDC00", "x\uD800y", "\uDC00\uD800")) {
            expect("E_ENCODING", () -> volume.save(path, malformed));
            expect("E_ENCODING", () -> volume.save("/name" + malformed, "value"));
            expect("E_ENCODING", () -> LoomVolume.resolve("/", malformed));
            expect("E_ENCODING", () -> new ScriptJobs.Invocation("/", List.of(malformed)).bytes());
            expect("E_ENCODING", () -> new ScriptJobs.Invocation("/", List.of(), malformed).bytes());
        }
        check(value.equals(volume.read(path)) && Arrays.equals(image, Files.readAllBytes(disk)), "Rejected writes leave LFS2 unchanged");

        int firstPathByte = FactoryVolumes.HEADER_BYTES + 2 * Integer.BYTES + Short.BYTES;
        int checksumOffset = image.length - Integer.BYTES;
        for (int offset : List.of(firstPathByte, firstPathByte + 1, checksumOffset - 1)) {
            byte[] damaged = image.clone();
            if (offset == firstPathByte + 1) {
                damaged[offset] = (byte) 0xe0;
                damaged[offset + 1] = (byte) 0x81;
                damaged[offset + 2] = (byte) 0x81;
            } else damaged[offset] = (byte) 0xff;
            var crc = new CRC32();
            crc.update(damaged, FactoryVolumes.HEADER_BYTES, checksumOffset - FactoryVolumes.HEADER_BYTES);
            ByteBuffer.wrap(damaged).putInt(checksumOffset, (int)crc.getValue());
            Files.write(disk, damaged);
            expect("E_ENCODING", () -> new LoomVolume(disk, capacity, false));
            expect("E_FILE_CHANGED", () -> volume.save(path, "stale write"));
            check(Arrays.equals(damaged, Files.readAllBytes(disk)), "Bad encoding with valid CRC must not rewrite disk at " + offset);
        }
    }

    private static void commands(LoomVolume boot, LoomVolume data) throws IOException {
        check(ScriptJobs.Invocation.DEFAULT.bytes() == 0 && new ScriptJobs.Invocation("/home", List.of("工厂", "")).bytes() == 16,
                "UTF-8 launch arguments and working directory count against RAM");
        expect("E_ARITY", () -> new ScriptJobs.Invocation("/", List.of("x".repeat(16384))).bytes());
        var shell = new LoomFileCommands(path -> new LoomMachine.Mount(null, path, boot), LoomVolume::path, "/home");
        check(shell.run("tree", "-df -L 1 /home", false).text().equals("/home\n└── /home/code"), "Directories and depth");
        check(shell.run("find", "-type f -name 'm??n.*'", false).text().equals("/home/code/src/main.ls"), "File search");
        check(LoomFileCommands.glob("*?文", "🧶文") && !LoomFileCommands.glob("??文", "🧶文"), "Unicode wildcard");
        check(shell.run("ls", "-R /home", false).text().contains("/home/code/no files"), "Recursive listing");
        check(shell.run("file", "/home/old.ls", false).text().endsWith("LoomScript"), "File type");
        boot.touch("/home/check.sh");
        check(shell.run("file", "/home/check.sh", false).text().endsWith("LoomShell"), "Shell script type");
        for (String command : List.of("sh", "run")) {
            var script = LoomPrograms.resolve("/home", command, List.of("check.sh", "--", "a | b", "publish"), boot::read);
            check(script.path().equals("/home/check.sh") && script.arguments().equals(List.of("a | b", "publish")),
                    "Script arguments via " + command);
        }
        expect("E_SUFFIX", () -> LoomPrograms.resolve("/home", "sh", List.of("old.ls"), boot::read));
        boot.remove("/home/check.sh", false, false);
        check(shell.run("ls", "/home", false, true).text().equals("code\nold.ls"), "One entry per line in a pipe");
        check(shell.run("du", "/home/code", false).text().equals("12  /home/code"), "UTF-8 logical size");
        expect("E_CWD", () -> shell.run("mv", "/home /elsewhere", true));
        expect("E_PERM", () -> shell.run("touch", "/home/guest", false));
        expect("E_ROFS", () -> shell.run("rm", "-r /", true));
        expect("E_PERM", () -> shell.redirect("/home/guest", false, "guest", false));
        expect("E_READONLY", () -> shell.redirect("/os/kernel", true, "", true));
        expect("E_READONLY", () -> shell.redirect("/bin/x.exl", false, "", true));
        expect("E_EXIST", () -> shell.redirect("/home/old.ls", false, "bad", true));
        expect("E_FILE_SIZE", () -> shell.redirect("/home/old.ls", true, "z".repeat(LoomVolume.MAX_TEXT), true));
        check(boot.read("/home/old.ls").equals("old"), "Failed redirect preserved the file");
        expect("E_PATH", () -> boot.transfer("/home/code", data, "/" + "z".repeat(248), false, true));
        check(data.list("/").isEmpty(), "Deep copy respects mount prefix");
        String rows = "beta\r\nAlpha\nbeta\nz";
        var pipe = LoomTextCommands.parse("'/my | file' | grep -i a | sort | uniq -c >> '/home/out > log'");
        check(pipe.append() && pipe.args().equals("'/my | file'") && pipe.target().equals("'/home/out > log'")
                && pipe.apply(rows, null).equals("1 Alpha\n2 beta\n"), "Quoted pipeline and grouped lines");
        check(LoomTextCommands.filter("wc", "-lwcm", "工厂 🧶\n", null).equals("1 2 5 12\n"), "wc Unicode");
        check(LoomTextCommands.filter("grep", "-inv beta /log", null, path -> rows).equals("2:Alpha\n4:z\n"), "grep file");
        check(LoomTextCommands.filter("head", "-n 1", rows, null).equals("beta\r\n"), "head retains CRLF");
        check(LoomTextCommands.filter("tail", "-n 2", rows, null).equals("beta\nz"), "No trailing LF");
        check(LoomTextCommands.filter("tail", "-n 1", "a\nb\n", null).equals("b\n"), "Trailing LF");
        check(LoomTextCommands.filter("sort", "-ru", rows, null).equals("z\nbeta\nAlpha\n"), "sort -ru");
        check(LoomTextCommands.echo("-n 'a | b > c'").equals("a | b > c"), "Literal operators");
        check(LoomTextCommands.completion("echo 'a | b' | ").operator() == '|'
                && LoomTextCommands.completion("echo 'a > b'").operator() == 0
                && LoomTextCommands.completion("cat x | sort >> '").operator() == '>'
                && LoomTextCommands.completion("echo 'a | b' | run grep 'a > b' | run ").stage().equals("run"),
                "Pipe and path completion");
        check(LoomTextCommands.suggestPublish("run 'test file.ls'") && !LoomTextCommands.suggestPublish("run 'test file.sh'")
                && !LoomTextCommands.suggestPublish("run grep -in") && !LoomTextCommands.suggestPublish("run 'unfinished.ls")
                && !LoomTextCommands.suggestPublish("cat log | run test.ls"),
                "Only offer publishing for a single LoomScript path");
        for (String name : List.of("cat", "grep", "sort", "uniq", "head", "tail", "wc", "tree")) {
            check(LoomTextCommands.supports(name) && LoomTextCommands.UTILITIES.contains(name + ".exl")
                    && LoomTextCommands.parse("input | " + name + ".exl").hasProgram(), "Builtin and EXL " + name);
            String binary = "/os/bin/" + name + ".exl";
            check(LoomPrograms.resolve("/home", "run", List.of(name), boot::read).path().equals(binary)
                    && LoomPrograms.commandFile(name + ".exl", boot::read).equals(binary), "EXL aliases " + name);
        }
        LoomTextCommands.Reader shadow = path -> path.equals("/home/grep.exl") ? "local" : boot.read(path);
        check(LoomPrograms.resolve("/home", "run", List.of("grep"), shadow).path().equals("/home/grep.exl")
                && LoomPrograms.commandFile("grep.exl", shadow).equals("/os/bin/grep.exl"), "Explicit run checks the working directory first");
        var mixed = LoomTextCommands.parse("log | head.exl -n 2 | run tail | wc -l >> out");
        check(mixed.hasProgram() && mixed.append() && mixed.filters().size() == 3, "K0 filters");
        check(LoomTextCommands.parse("log | testtool", "testtool"::equals).hasProgram(), "Installed program");
        check(!LoomTextCommands.parse("'x | run tail' | wc -c").hasProgram(), "Literal executable");
        check(LoomVolume.resolve("/home/a", "../b/./data").equals("/home/b/data"), "Relative program path");
        check(LoomVolume.resolve("/home/a", "/../../bin").equals("/bin"), "Root boundary");
        expect("E_PATH", () -> LoomVolume.resolve("/", "../file\nname"));
        expect("E_PIPE", () -> LoomTextCommands.parse("x | rm /tmp/a"));
        expect("E_PIPE", () -> LoomTextCommands.parse("x > /out > /other"));
        expect("E_PIPE", () -> LoomTextCommands.parse("x |"));
        expect("E_PIPE", () -> LoomTextCommands.parse("x" + " | wc".repeat(8)));
        expect("E_OUTPUT_LIMIT", () -> LoomTextCommands.parse("x | grep -n x").apply("x\n".repeat(16000), null));
    }

    static void run() throws Exception {
        var dir = Files.createTempDirectory("ifn-volume-");
        var a = dir.resolve("a.img");
        var b = dir.resolve("b.img");
        var encoded = dir.resolve("encoding.img");
        try {
            int cap = 16384;
            encoding(encoded, cap);
            check(FactoryVolumes.format(a, cap) && FactoryVolumes.format(b, cap), "Format");
            legacy(a);
            byte[] old = Files.readAllBytes(a);
            var swapped = new LoomVolume(a, cap, false);
            check(swapped.list("/").equals(List.of("home", "jobs")) && swapped.list("/home").contains("old.ls")
                    && !swapped.isDirectory("/os"), "Former boot disk in B exposes saved files without ROM");
            var boot = new LoomVolume(a, cap, true);
            var stale = new LoomVolume(a, cap, true);
            var data = new LoomVolume(b, cap, false);
            check(boot.read("/home/old.ls").equals("old") && boot.list("/home").equals(List.of("old.ls")), "LFS1 files");
            for (String name : LoomTextCommands.UTILITIES) {
                String binary = "/os/bin/" + name;
                String source = "/os/src/loomutils/" + name.replace(".exl", ".ls");
                check(boot.read(source).contains("std/process") && boot.read(binary).length() <= LoomVolume.MAX_TEXT
                        && boot.list("/os/bin").contains(name) && data.read(binary) == null, "LoomUtils ROM " + name);
                expect("E_ROFS", () -> boot.save(binary, "broken"));
                expect("E_ROFS", () -> boot.save(source, "broken"));
                expect("E_ROFS", () -> boot.remove(binary, false, false));
            }
            expect("E_NOENT", () -> boot.mkdir("/home/code/src", false));
            check(Arrays.equals(old, Files.readAllBytes(a)), "Read and failed write must not convert LFS1");
            boot.mkdir("/home/code/src", true);
            boot.mkdir("/home/code/src", true);
            expect("E_EXIST", () -> boot.mkdir("/home/code/src", false));
            expect("E_FILE_CHANGED", () -> stale.touch("/home/outdated"));
            boot.touch("/home/old.ls");
            boot.touch("/home/code/src/empty");
            boot.mkdir("/home/code/no files", false);
            boot.save("/home/code/src/main.ls", "工厂🧶\r\n");
            check(boot.list("/home").contains("code"), "Invalidated listing");
            var again = new LoomVolume(a, cap, true);
            check(again.read("/home/old.ls").equals("old") && again.read("/jobs/other.ls").equals("old")
                    && again.modified("/home/old.ls") > 0 && again.modified("/jobs/other.ls") == 0
                    && again.read("/home/code/src/empty").isEmpty() && again.list("/home/code/no files").isEmpty(), "Migration and metadata");
            expect("E_NOTDIR", () -> boot.mkdir("/home/old.ls/file", true));
            expect("E_ISDIR", () -> boot.save("/home/code", ""));
            expect("E_ROFS", () -> boot.remove("/home", false, true));
            expect("E_ROFS", () -> boot.remove("/os/kernel", false, false));
            expect("E_ROFS", () -> boot.mkdir("/os/lib/std/extra", true));
            expect("E_ROFS", () -> boot.touch("/os/bin/mpm"));
            expect("E_NOTEMPTY", () -> boot.remove("/home/code", true, false));
            expect("E_ISDIR", () -> boot.remove("/home/code", false, false));
            expect("E_PATH", () -> boot.transfer("/home/code", boot, "/home/code/deeper", true, true));
            expect("E_ISDIR", () -> boot.transfer("/home/code", data, "/copy", false, false));
            commands(boot, data);
            boot.transfer("/home/code", data, "/copy", false, true);
            check(new LoomVolume(b, cap, false).list("/copy/no files").isEmpty(), "Nested empty folder on B");
            expect("E_EXIST", () -> boot.transfer("/home/code", data, "/copy", true, true));
            data.transfer("/copy", data, "/renamed", true, false);
            data.transfer("/renamed/src/main.ls", boot, "/home/moved.ls", true, false);
            check(boot.read("/home/moved.ls").equals("工厂🧶\r\n") && data.read("/renamed/src/main.ls") == null
                    && !data.isDirectory("/copy"), "Rename and cross-volume move");
            data.remove("/renamed/no files", true, false);
            data.remove("/renamed", false, true);
            check(new LoomVolume(b, cap, false).list("/").isEmpty(), "Recursive removal");
            data.save("/large", "z".repeat(15450));
            byte[] full = Files.readAllBytes(b), source = Files.readAllBytes(a);
            expect("ENOSPC", () -> boot.transfer("/home/code", data, "/backup", true, true));
            check(Arrays.equals(full, Files.readAllBytes(b)) && Arrays.equals(source, Files.readAllBytes(a))
                    && !data.isDirectory("/backup"), "No partial copy or lost source when destination is full");
            full[24] ^= 1;
            Files.write(b, full);
            expect("E_VOLUME_CRC", () -> new LoomVolume(b, cap, false));
        } finally {
            Files.deleteIfExists(a);
            Files.deleteIfExists(b);
            Files.deleteIfExists(encoded);
            Files.delete(dir);
        }
    }
}
