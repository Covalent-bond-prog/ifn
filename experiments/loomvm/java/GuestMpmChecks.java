import com.covalent.ifn.loom.mpm.MpmCatalog;
import com.covalent.ifn.loom.mpm.MpmCatalog.Export;
import com.covalent.ifn.loom.mpm.MpmCatalog.Library;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

final class GuestMpmChecks {
    private static final String KERNEL = "/os/kernel.lvm";

    private static void require(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static void command(GuestTerminal t, String line, String expected) {
        GuestTerminalChecks.command(t, line, expected);
    }

    static void check(GuestDisk disk) {
        for (int grant : new int[]{1, 2, 256}) {
            var t = new GuestTerminal(disk, grant);
            t.boot();
            command(t, "$MPM index", "@1  git\n@2  html");
            require(t.send("mpm list").contains("html 1.0.0"), "Local packages");
            require(t.send("mpm tools").contains("/os/bin/git.commit"), "MPM tools");
            require(t.send("mpm info @1").contains("64 CU · root"), "Cost and permission");
            command(t, "mpm import @2", "import \"/os/lib/mpm/html.mpm\" as html;");
            command(t, "mpm info @0", "E_MPM_INDEX");
            command(t, "env get HTML__ESCAPE", "/os/bin/html.escape");
            command(t, "$HTML__ESCAPE 'A & B'", "A &amp; B");
            command(t, "@2.heading '$MPM'", "<h1>$MPM</h1>");
            command(t, "@2.heading $MPM", "<h1>/os/bin/mpm</h1>");
            command(t, "@2.heading '工厂 🧶 $UNKNOWN test'", "<h1>工厂 🧶 $UNKNOWN test</h1>");
            command(t, "@2.heading $100", "<h1>$100</h1>");
            command(t, "/os/bin/html.cell ''", "<td></td>");
            command(t, "html.heading 'unclosed", "E_MPM_QUOTE");
            command(t, "html.page Report '<img src=x>'", "E_HTML_FRAGMENT");
            command(t, "html.row '<td>A</td>'", "<tr><td>A</td></tr>");
            command(t, "git.status /home/hello.ls", "E_GIT_INIT");
            command(t, "git.init /home", "OK");
            command(t, "write /home/v.ls return 7;", "OK");
            require(t.send("git.commit /home/v.ls 'first run'").matches("[0-9a-f]{40}\\nloom:/\\$ "), "Git ID");
            command(t, "write /home/v.ls return 42;", "OK");
            command(t, "git.restore /home/v.ls HEAD", "E_GIT_DIRTY");
            t.send("git.commit /home/v.ls second");
            command(t, "git.show /home/v.ls HEAD~1", "return 7;");
            command(t, "git.restore /home/v.ls HEAD~1", "OK");
            command(t, "cat /home/v.ls", "return 7;");
            command(t, "git.status /home/v.ls", "modified");
            command(t, "write /home/h.ls import \"@2\" as h; print h.heading(\"A & B\"); return 42;", "OK");
            command(t, "run /home/h.ls", "PID 1\n<h1>A &amp; B</h1>\nexit 1 = 42");
            command(t, "lsc /home/h.ls -o /bin/h.exl", "OK");
            command(t, "h", "PID 2\n<h1>A &amp; B</h1>\nexit 2 = 42");
            command(t, "write /home/m.js console.log(mpm.call('html.heading','A & B'));", "OK");
            command(t, "js /home/m.js", "PID 3\n<h1>A &amp; B</h1>\nexit 3 = 0");
        }
        try {
            var args = MpmCatalog.arguments(MpmCatalog.expand("$V　$EMPTY '$NOT_SET' $V", name -> switch (name) {
                case "V" -> "工厂 🧶 ' \" $UNSET | >";
                case "EMPTY" -> "";
                default -> throw new AssertionError("Expanded a literal");
            }, true));
            require(args.equals(List.of("工厂 🧶 ' \" $UNSET | >", "", "$NOT_SET", "工厂 🧶 ' \" $UNSET | >")),
                    "Preserve argument boundaries, quotes and Unicode whitespace");
            var api = new GuestMpm(new MpmCatalog(List.of()));
            api.shell(new byte[]{'m', 'p', 'm', ' ', (byte)0xff, 0}).execute(disk);
            throw new AssertionError("Malformed UTF-8 reached MPM");
        } catch (IOException error) {
            require("E_ENCODING".equals(error.getMessage()), "Unexpected MPM failure " + error);
        }
        var terminal = new GuestTerminal(disk, 256, 17408);
        terminal.boot();
        command(terminal, "write /home/p.ls import \"@2\" as h; print h.page(\"Q\",h.paragraph(\"X\")); return 0;", "OK");
        String page = terminal.send("run /home/p.ls") + terminal.send("step");
        require(page.contains("<body><p>X</p></body>") && page.contains("exit 1 = 0"), "Nested report " + page);
        tickets(disk.source(KERNEL));
        System.out.println("K0 MPM packages, UTF-8 pages, Git isolation, LS/EXL, billing and revocation passed");
    }

    private static void until(Machine machine, BooleanSupplier done) {
        for (int i = 0; !done.getAsBoolean() && i < 10000; i++) {
            int cu = LoomGuest.tick(machine, 1, 0);
            require(cu <= 1 && machine.fault == 0, "Device grant");
        }
        require(done.getAsBoolean(), "MPM call stalled");
    }

    private static void idle(Machine m) {
        until(m, () -> m.sleep && m.pending() == 0 && m.irq == 0 && m.taskCount() == 0);
    }

    private static void tickets(String kernel) {
        int[] calls = {0};
        boolean[] allowed = {true};
        String report = "x".repeat(126) + "🧶工厂".repeat(70);
        var exports = List.of(
                new Export("report", "report", 0, 8, false, true, (files, args) -> { calls[0]++; return report; }),
                new Export("large", "large", 0, 8, false, true, (files, args) -> "中".repeat(6000)),
                new Export("save", "save", 0, 64, true, false, (files, args) -> { calls[0]++; return "OK"; }));
        var catalog = new GuestMpm(new MpmCatalog(List.of(new Library("demo", "1", "Test", Map.of(), exports)),
                root -> { if (root && !allowed[0]) throw new IOException("E_PERM"); }));
        var disk = new GuestDisk(Map.of(KERNEL, kernel, "/bin/test.ls", """
                import "/os/lib/mpm/demo.mpm" as d;
                try { if (d.save() == "OK") { return 42; } } catch(e) { return 7; }
                return 0;
                """), null, false, catalog);
        GuestTerminal t = new GuestTerminal(disk, 1);
        t.boot();
        command(t, "demo.report", report);
        command(t, "demo.large", "E_MPM_RESULT");
        command(t, "demo.save", "E_MPM_FUNCTION");
        require(calls[0] == 1, "Repeated handler across pages");
        var k = disk.kernel();
        var m = new Machine(k.code(), 4096, 1, 640, k.entry(), disk);
        m.disableLanguageServices();
        idle(m);
        int free = m.freeBytes();
        byte[] code = LoomCompiler.compile(disk, "/bin/test.ls");
        for (int i = 0; i < 3; i++) {
            allowed[0] = true;
            long handle = m.admit(code);
            until(m, () -> m.pending() == 1 && m.userCpu(handle).detail == 7);
            for (int j = 0; j < 63; j++) {
                require(m.tickBudget(0, 0) == 0 && m.tickBudget(1, 0) == 1 && calls[0] == 1, "Unpaid mutation");
            }
            if (i == 0) m.revoke(handle);
            if (i == 1) allowed[0] = false;
            idle(m);
            require(m.freeBytes() == free && calls[0] == (i == 2 ? 2 : 1), "Permission or reservation leak");
            if (i > 0) require(LoomGuest.word(m, LoomGuest.RESULT) == (i == 1 ? 7 : 42), "Script-only export");
        }
        var tiny = new Cpu(code, false, 256, 0, false);
        tiny.r[7] = tiny.base;
        tiny.r[8] = tiny.base + 8;
        var mutation = new GuestMpm.Call(64, 56, files -> { calls[0]++; return "OK"; });
        require(GuestMpm.complete(tiny, disk, mutation) == -4 && calls[0] == 2, "No space for write receipt");
        tiny.r[8] = tiny.base + 256;
        tiny.r[1] = Long.MAX_VALUE;
        require(GuestMpm.complete(tiny, disk, catalog.user(tiny)) == -7, "Invalid native pointer");
        m.stop();
    }
}
