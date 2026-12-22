import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

final class GuestTerminalChecks {
    private static final String PROMPT = "loom:/$ ";

    private static void require(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    static void command(GuestTerminal t, String input, String expected) {
        String result = t.send(input);
        if (!result.equals(expected + "\n" + PROMPT))
            throw new AssertionError("Unexpected response to " + input + ": " + result.substring(0, Math.min(256, result.length())));
    }

    private static void reject(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException ok) {
            return;
        }
        throw new AssertionError("Invalid input accepted");
    }

    static void check(Path root) throws IOException {
        GuestDisk image = GuestDisk.mount(root);
        String kernel = Files.readString(root.resolve("os/kernel.lvm"));
        for (int grant : new int[]{1, 2, 3, 32, 256}) {
            var t = new GuestTerminal(image, grant);
            require(t.boot().equals("LoomOS L100 OK\n" + PROMPT), "Boot prompt");
            require(t.cpu == 164 && t.devices == 12, "Terminal boot CU");
            if (grant == 2 || grant == 256) require(t.ticks == (grant == 2 ? 89 : 5), "Terminal ready tick");
            if (grant == 2 || grant == 256)
                System.out.printf("Terminal at %d CU/t ready in %d ticks (%d CPU + %d device CU)%n",
                        grant, t.ticks, t.cpu, t.devices);
            int before = t.devices;
            command(t, "ls", "bin/\netc/\nhome/\nos/");
            require(t.devices - before == 16, "Disk + output + newline + prompt");
            command(t, "ls /etc", "motd");
            command(t, "cat /etc/motd", Files.readString(root.resolve("etc/motd")));
            command(t, "cat /os/kernel.lvm", kernel);
            command(t, "pwd", "/");
            command(t, "echo 工厂 🧶", "工厂 🧶");
            command(t, "help", "help | pwd | ls [/path] | cat /path | echo text | run /path | ps | kill PID | send PID [text] | meminfo | cpuinfo | exit\n"
                    + "write /path text | append /path text | lsc /path.ls -o /bin/file.exl | check /path | js /path.js | sfm /path.sfm | stock | step\n"
                    + "env | name or run name searches PATH for name.exl | run /path/name[.exl] | .ls 2 CU/instr | .exl 1 CU/instr\n"
                    + "mpm index | mpm list | mpm info name | mpm import name | mpm tools | name.tool [args] | env list | env get NAME");
            command(t, "cat /etc", "E_ISDIR");
            command(t, "ls /etc/motd", "E_NOTDIR");
            command(t, "ls /data", "E_NOENT");
            for (String path : new String[]{"/..", "../build.gradle", "/./os", "//os", "/etc/", "/os\\x", "relative"})
                command(t, "cat " + path, "E_PATH");
            for (String bad : new String[]{"help!", "lsX", "cat", "pwdX", "echoX", "exit!", "rm /etc/motd"})
                command(t, bad, "Unknown command. Try help.");
            require(t.send("").equals(PROMPT), "Empty line");
            reject(() -> t.send("echo " + "中".repeat(39)));
            reject(() -> t.send("echo a\nb"));
            command(t, "echo " + "a".repeat(115), "a".repeat(115));
        }
        String text = "a".repeat(126) + "🧶工厂".repeat(1000);
        var files = new HashMap<>(Map.of("/os/kernel.lvm", kernel, "/empty", "", "/long", "a".repeat(16384)));
        files.put("/crlf", "a".repeat(126) + "\r\n工厂🧶\rnext\n\nlast");
        var disk = new GuestDisk(files, Map.of("/说明", text));
        files.clear();
        var t = new GuestTerminal(disk, 1);
        t.boot();
        command(t, "ls /data", "说明");
        command(t, "cat /data/说明", text);
        command(t, "cat /long", "a".repeat(16384));
        command(t, "cat /empty", "");
        command(t, "cat /crlf", "a".repeat(126) + "\n工厂🧶\nnext\n\nlast");
        require(disk.source("/crlf").contains("\r\n工厂🧶\r"), "Terminal display changed file bytes");
        reject(() -> new GuestDisk(Map.of("/bad", "a".repeat(16385)), null));
        reject(() -> new GuestDisk(Map.of("/data/override", "x"), Map.of()));
        reject(() -> new GuestDisk(Map.of("/a", "", "/a/b", ""), null));
        reject(() -> new GuestDisk(Map.of("/../secret", ""), null));
        reject(() -> new GuestDisk(Map.of("/" + "中".repeat(85), ""), null));
        byte[] raw = ("xx/data/说明").getBytes(StandardCharsets.UTF_8);
        raw[0] = 127;
        raw[1] = 0;
        require(disk.page(2, raw)[0] == 2, "Offset inside code point");
        extension(image);
        inputStream(image);
        background(image, kernel);
        GuestProcessChecks.check(image, kernel);
        GuestCommandChecks.check(image, root);
        GuestLanguageChecks.check(image, root);
        System.out.println("Terminal commands, disk isolation, UTF-8 paging and background scheduling passed");
    }

    private static void extension(GuestDisk disk) {
        byte[] code = L100Assembler.assemble("""
                HOST 3
                HOST 7
                HOST 7
                ADDI r1,r0,3
                ADDI r2,r0,1
                ADDI r3,r0,392
                ADDI r4,r0,3
                HOST 5
                WAIT
                """);
        var baseline = new Machine(code, 2048, 1, 0);
        baseline.tickBudget(2, 0);
        require(baseline.kernel.r[1] == 1, "Unexpected HOST 7 on the base profile");
        baseline.tickBudget(7, 0);
        require(baseline.kernel.r[1] == 7 && baseline.pending() == 0, "Unexpected disk on the base profile");

        var m = new Machine(code, 2048, 1, 640, 0, disk);
        m.input("l");
        try {
            m.input("replaced");
            throw new AssertionError("Two pending lines");
        } catch (IllegalStateException expected) {
            require(m.irq == 16, "Lost input interrupt");
        }
        int start = 392 - m.kernel.base;
        m.kernel.ram[start + 119] = 42;
        m.tickBudget(1, 0);
        require(m.irq == 16 && m.kernel.r[2] == 16, "ACK cleared pending input");
        m.tickBudget(1, 0);
        require(m.irq == 0 && m.kernel.r[1] == 0 && m.kernel.r[2] == 1
                && m.kernel.ram[start] == 'l' && m.kernel.ram[start + 119] == 0, "Input copy and padding");
        m.tickBudget(1, 0);
        require(m.kernel.r[1] == 4, "Input received twice");
    }

    private static void inputStream(GuestDisk disk) throws IOException {
        String full = "中".repeat(37) + "🧶";
        var bomOutput = new StringWriter();
        var bomInput = new ByteArrayInputStream(("\ufeffecho " + full + "\r\necho \ufeffinside\rpwd\n").getBytes(StandardCharsets.UTF_8));
        new GuestTerminal(disk, 2).run(bomInput, new PrintWriter(bomOutput));
        require(bomOutput.toString().equals("LoomOS L100 OK\n" + PROMPT + full + "\n" + PROMPT
                + "\ufeffinside\n" + PROMPT + "/\n" + PROMPT + System.lineSeparator()), "Single stream BOM and full input line");
        var input = new ByteArrayOutputStream();
        input.write(("echo " + "a".repeat(65536) + "exit\r\n").getBytes(StandardCharsets.UTF_8));
        input.write(0xff);
        input.write("\necho 工厂 🧶\r\nexit\npwd\n".getBytes(StandardCharsets.UTF_8));
        var output = new StringWriter();
        new GuestTerminal(disk, 2).run(new ByteArrayInputStream(input.toByteArray()), new PrintWriter(output));
        String expected = "LoomOS L100 OK\n" + PROMPT + ("E_INPUT\n" + PROMPT).repeat(2)
                + "工厂 🧶\n" + PROMPT + System.lineSeparator();
        require(output.toString().equals(expected), "Terminal line recovery and exit");
        output = new StringWriter();
        new GuestTerminal(disk, 2).run(new ByteArrayInputStream("pwd".getBytes(StandardCharsets.UTF_8)),
                new PrintWriter(output));
        require(output.toString().endsWith(PROMPT + "/\n" + PROMPT + System.lineSeparator()), "EOF without LF");
    }

    private static void background(GuestDisk disk, String kernel) {
        Machine m = new Machine(disk.kernel().code(), 2048, 1, 640, 0, disk);
        for (int i = 0; i < 256 && !(m.sleep && m.pending() == 0); i++) LoomGuest.tick(m, 2, 0);
        m.log.clear();
        long id = m.admit(L100Assembler.assemble("ADDI r9,r9,1\nJAL r0,-2"));
        m.input("cat /os/kernel.lvm");
        StringBuilder out = new StringBuilder();
        for (int tick = 0; tick < 8192 && out.indexOf(PROMPT) < 0; tick++) {
            int used = LoomGuest.tick(m, 2, tick == 200 ? 4 : 0);
            require(used <= 2 && m.fault == 0, "Shared budget");
            while (!m.log.isEmpty()) out.append(new String(m.log.removeFirst(), StandardCharsets.UTF_8));
        }
        require(out.toString().equals(kernel + "\n" + PROMPT), "Interrupted read");
        require(m.userCpu(id).r[9] >= 32, "No user progress between pages");
        m.revoke(id);
        for (int i = 0; i < 128; i++) LoomGuest.tick(m, 2, 0);
        require(m.sleep && m.pending() == 0 && m.irq == 0 && m.freeBytes() == 768, "Terminal idle");
    }
}
