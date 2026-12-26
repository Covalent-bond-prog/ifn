import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class GuestCommandChecks {
    private static final String UNKNOWN = "Unknown command. Try help.";

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void command(GuestTerminal terminal, String line, String expected) {
        GuestTerminalChecks.command(terminal, line, expected);
    }

    private static String result(int pid, int value) {
        return "PID " + pid + "\nexit " + pid + " = " + value;
    }

    private static String program(int value) {
        return L100Image.encode(L100Assembler.assemble("ADDI r1,r0," + value + "\nSVC 0"), false, 0);
    }

    static void check(GuestDisk disk, Path root) throws IOException {
        String kernel = disk.source("/os/kernel.lvm");
        String large = L100Image.encode(L100Assembler.assemble("ADDI r1,r0,42\nSVC 0\n" + "NOP\n".repeat(101)), false, 0);
        String other = program(7);
        var boot = new HashMap<String, String>();
        boot.put("/os/kernel.lvm", kernel);
        boot.put("/os/bin/hello.exl", large);
        boot.put("/bin/hello.exl", other);
        boot.put("/bin/local.exl", other);
        boot.put("/bin/机器-1.exl", other);
        boot.put("/bin/" + "a".repeat(120) + ".exl", other);
        boot.put("/bin/legacy.lvm", other);
        boot.put("/bin/raw", other);
        boot.put("/bin/source.ls", "return 9;");
        boot.put("/bin/source.ls.exl", other);
        boot.put("/bin/wrong.exe.exl", other);
        boot.put("/home/unsafe.exl", other);
        boot.put("/os/bin/broken.exl", kernel);
        boot.put("/bin/broken.exl", other);
        var prefixes = List.of("envx", "runner", "helpx", "exitx", "catx", "killx", "sendx", "lscx",
                "appendx", "writex", "jsx", "sfmx", "checkx", "stepx", "stockx", "cpuinfox", "meminfox");
        for (String name : prefixes) boot.put("/bin/" + name + ".exl", other);
        for (String builtin : List.of("env", "pwd", "run", "cat", "lsc", "kill", "js", "check", "send", "sfm", "write", "append"))
            boot.put("/bin/" + builtin + ".exl", other);
        var image = new GuestDisk(boot, Map.of("/portable.exl", other, "/old", large, "/old.exl", other));
        for (String request : List.of("hello", "hello\0", "hello.exl", "/os/bin/hello", "/os/bin/hello.exl"))
            require(image.launchCost(request.getBytes(StandardCharsets.UTF_8)) == (large.length() + 126) / 127 * 4,
                    "Incorrect image charge for " + request);
        for (int grant : new int[]{1, 2, 256}) {
            var t = new GuestTerminal(image, grant);
            t.boot();
            command(t, "env", "PATH=/os/bin:/bin");
            command(t, "pwd", "/");
            for (String line : List.of("run", "cat", "lsc", "kill", "js", "check", "send", "sfm", "write", "append", "portable", "unsafe", "legacy",
                    "raw", "source", "source.ls", "wrong.exe", "/bin/local", "../local", "os/bin/hello", "Hello"))
                command(t, line, UNKNOWN);
            command(t, "kill " + "9".repeat(115), "E_PID");
            command(t, "send bad", "E_PID");
            command(t, "lsc /home/test.ls -x /bin/test.exl", "E_ARGUMENTS");
            command(t, "run /bin/wrong.exe", "E_NOENT");
            command(t, "run ../bin/local", "E_PATH");
            command(t, "run /bin/../local", "E_PATH");
            command(t, "run portable", "E_NOENT");
            command(t, "run legacy", "E_NOENT");
            command(t, "hello help", "E_ARGUMENTS");
            command(t, "run hello argument", "E_ARGUMENTS");
            command(t, "run /bin/hello argument", "E_ARGUMENTS");
            command(t, "run /bin/hello source.ls", "E_ARGUMENTS");
            command(t, "broken", "IFN-1603");
            command(t, "hello", result(1, 42));
            command(t, "run hello", result(2, 42));
            command(t, "run hello.exl", result(3, 42));
            command(t, "run /bin/hello", result(4, 7));
            command(t, "run /data/portable", result(5, 7));
            command(t, "run /data/old", result(6, 42));
            command(t, "run /bin/legacy.lvm", result(7, 7));
            command(t, "run /bin/source.ls", result(8, 9));
            command(t, "local", result(9, 7));
            command(t, "机器-1", result(10, 7));
            command(t, "a".repeat(120), result(11, 7));
            command(t, "run pwd", result(12, 7));
            command(t, "run /bin/env", result(13, 7));
            int pid = 14;
            for (String name : prefixes) command(t, name, result(pid++, 7));
            command(t, "meminfo", "RAM 2048 B | free 768 B | terminal 640 B");
        }
        var t = new GuestTerminal(disk, 2);
        t.boot();
        command(t, "write /home/factory.ls return 42;", "OK");
        command(t, "lsc /home/factory.ls -o /bin/worker.exl", "OK");
        command(t, "worker", result(1, 42));
        command(t, "write /home/factory.ls return 7;", "OK");
        command(t, "lsc /home/factory.ls -o /bin/worker.exl", "OK");
        command(t, "worker", result(2, 7));
        var otherSession = new GuestTerminal(disk, 2);
        otherSession.boot();
        command(otherSession, "worker", UNKNOWN);
        mount(root, large, other);
        System.out.println("K0 EXL command search, charging, precedence, isolated installation and legacy paths passed");
    }

    private static void mount(Path root, String system, String local) throws IOException {
        Path volume = Files.createTempDirectory("loom-install-");
        try {
            for (String name : List.of("os/kernel.lvm", "etc/motd", "bin/answer.lvm", "bin/echo.lvm", "bin/loop.lvm",
                    "home/hello.ls", "home/move.sfm", "home/demo.js")) {
                Path target = volume.resolve(name);
                Files.createDirectories(target.getParent());
                Files.copy(root.resolve(name), target);
            }
            Files.createDirectories(volume.resolve("os/bin"));
            Files.writeString(volume.resolve("os/bin/tool.exl"), system);
            Files.writeString(volume.resolve("bin/tool.exl"), local);
            Files.writeString(volume.resolve("bin/extra.js"), "console.log(42);");
            var terminal = new GuestTerminal(GuestDisk.mountTerminal(volume, null), 2);
            Files.delete(volume.resolve("os/bin/tool.exl"));
            terminal.boot();
            command(terminal, "tool", result(1, 42));
            command(terminal, "run /bin/tool", result(2, 7));
            command(terminal, "cat /bin/extra.js", "E_NOENT");
            var clean = new GuestTerminal(GuestDisk.mount(volume), 2);
            clean.boot();
            command(clean, "tool", UNKNOWN);
            Files.writeString(volume.resolve("bin/oversized.exl"), "a".repeat(16_385));
            try {
                GuestDisk.mountTerminal(volume, null);
                throw new AssertionError("Oversized command mounted");
            } catch (IOException expected) {
                require("E_FILE_SIZE".equals(expected.getMessage()), "Unexpected error " + expected);
            }
        } finally {
            try (var files = Files.walk(volume)) {
                for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
    }
}
