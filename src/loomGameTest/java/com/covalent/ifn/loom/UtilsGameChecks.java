package com.covalent.ifn.loom;

import com.covalent.ifn.menu.FactoryLoomShellMenu;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class UtilsGameChecks {
    private final GameTestHelper test;
    private final LoomMachine host;
    private final FactoryLoomShellMenu shell;
    private final UUID user;
    private final Gson json = new Gson();
    private int step, waits;
    private static final String LONG = "x".repeat(310) + "工厂🧶\r\n\nend";

    UtilsGameChecks(GameTestHelper test) throws IOException {
        this.test = test;
        host = LoomGameFactory.shellHost(test);
        var player = FakePlayerFactory.getMinecraft(test.getLevel());
        user = player.getUUID();
        var disk = host.mount("/").volume();
        disk.mkdir("/home/reports", false);
        disk.save("/home/reports/daily log", "abc\n工厂 🧶\n\nend");
        disk.save("/home/long", LONG);
        disk.save("/home/工厂 记录", "\uFEFF工厂 🧶\r\n\r\n尾");
        disk.save("/home/reports/status log", "ok B\r\nskip\nOK A\nok B\nOK A\nok C");
        disk.save("/home/copy.ls", """
                import "std/process" as proc;
                proc.write(proc.stdin());
                print proc.argv(1);
                return 0;
                """);
        disk.save("/home/pipe.js", "console.log(mpm.call('std/process.stdin').trim(), 'js');");
        disk.save("/home/fail.ls", "print 10; return 7;");
        disk.save("/home/big.ls", """
                import "std/process" as proc;
                import "std/fs" as files;
                let line = files.read("/home/long");
                let i = 0;
                while (i < 12) { proc.write(line); i += 1; }
                return 0;
                """);
        shell = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 5, player.getInventory(), host.router());
        test.runAfterDelay(250, this::poll);
    }

    private void line(String command) {
        shell.receiveClientAction("line", json.toJson(command));
    }

    private void start(String command) {
        line(command);
        test.assertTrue(ScriptJobs.reservedBytes(host) > 0, command + " failed to launch " + shell.output);
    }

    private void poll() {
        try {
            if (++waits % 250 == 0) LoomGameFactory.supplyPower(host);
            if (ScriptJobs.reservedBytes(host) == 0) {
                var disk = host.mount("/").volume();
                String log = ScriptJobs.status(host, "", false, user, true);
                String status = "step " + step + " " + log + " " + shell.output;
                switch (step++) {
                    case 0 -> {
                        test.assertTrue(host.compute().total() >= 64, "Powered crafting CPU " + host.compute().total());
                        line("cd /home");
                    }
                    case 1 -> line("which head.exl");
                    case 2 -> {
                        test.assertTrue(shell.output.endsWith("/os/bin/head.exl"), status);
                        line("cp /os/src/loomutils/head.ls myhead.ls");
                    }
                    case 3 -> {
                        String source = disk.read("/home/myhead.ls");
                        test.assertTrue(source != null && source.contains("let count = 10;"), status);
                        disk.save("/home/myhead.ls", source.replace("let count = 10;", "let count = 1;"));
                        start("lsc myhead.ls -o /bin/myhead.exl");
                    }
                    case 4 -> {
                        test.assertTrue(disk.read("/bin/myhead.exl") != null, status);
                        start("myhead 'reports/daily log' > first");
                    }
                    case 5 -> {
                        test.assertTrue("abc\n".equals(disk.read("/home/first")), status);
                        start("cat 'reports/daily log' | head.exl -n 3 | run tail -n 2 | wc.exl -lwcm | grep 13 > 'count > log'");
                    }
                    case 6 -> {
                        test.assertTrue("2 2 6 13\n".equals(disk.read("/home/count > log")), status);
                        start("cat long | run copy.ls ' | done' >> first");
                    }
                    case 7 -> {
                        test.assertTrue(("abc\n" + LONG + " | done\n").equals(disk.read("/home/first")), status);
                        start("tree.exl reports | wc -l > rows");
                    }
                    case 8 -> {
                        test.assertTrue("3\n".equals(disk.read("/home/rows")), status);
                        line("run head -n 1 long > first");
                        test.assertTrue(shell.output.contains("E_EXIST") && ScriptJobs.reservedBytes(host) == 0, status);
                    }
                    case 9 -> start("run fail.ls | wc.exl > partial");
                    case 10 -> {
                        test.assertTrue(log.contains("FAILED K0 exit=7") && disk.read("/home/partial") == null, status);
                        start("echo beta | run head >> first");
                        disk.save("/home/first", "changed");
                    }
                    case 11 -> {
                        test.assertTrue(log.contains("E_CHANGED") && "changed".equals(disk.read("/home/first")), status);
                        start("run big.ls > overflow");
                    }
                    case 12 -> {
                        test.assertTrue(log.contains("E_OUTPUT_LIMIT") && disk.read("/home/overflow") == null, status);
                        start("run head -n 2 long > killed");
                        String row = ScriptJobs.status(host, "", false, user, true).lines().reduce((a,b) -> b).orElseThrow();
                        ScriptJobs.status(host, row.split(" ")[0], true, user, true);
                    }
                    case 13 -> {
                        test.assertTrue(log.contains("STOP") && disk.read("/home/killed") == null, status);
                        start("run head.exl -n 2 'reports/daily log'");
                    }
                    case 14 -> {
                        String pid = log.lines().reduce((a,b) -> b).orElseThrow().split(" ")[0];
                        test.assertTrue(ScriptJobs.status(host, pid, false, user, true).endsWith("abc\n工厂 🧶\n"), status);
                        start("cat /os/help/start.txt | head.exl -n 5 | wc.exl -l");
                    }
                    case 15 -> {
                        String pid = log.lines().reduce((a,b) -> b).orElseThrow().split(" ")[0];
                        test.assertTrue(ScriptJobs.status(host, pid, false, user, true).endsWith("\n5\n"), status);
                        host.drive().getInternalInventory().setItemDirect(1, LoomGameFactory.formatDisk(test));
                        start("echo changed | head.exl > /data/output");
                        host.drive().getInternalInventory().setItemDirect(1, LoomGameFactory.formatDisk(test));
                    }
                    case 16 -> {
                        test.assertTrue(log.lines().reduce((a,b) -> b).orElseThrow().contains("E_CHANGED")
                                && host.mount("/data").volume().read("/output") == null, status);
                        start("cat.exl 'reports/status log' | run grep -i OK | sort.exl -r | run uniq -c > summary");
                    }
                    case 17 -> {
                        test.assertTrue("1 ok C\n2 ok B\n2 OK A\n".equals(disk.read("/home/summary")), status);
                        start("run cat 'reports/status log' | grep.exl missing | run sort | uniq.exl > no-match");
                    }
                    case 18 -> {
                        test.assertTrue(log.lines().reduce((a,b) -> b).orElseThrow().contains("FAILED K0 exit=1")
                                && disk.read("/home/no-match") == null, status);
                        start("run cat '工厂 记录' | cat.exl > '工厂 备份'");
                    }
                    case 19 -> {
                        ShellFilesChecks.assertUtf8(test, "EXL BOM and CRLF", disk.read("/home/工厂 备份"),
                                "efbbbfe5b7a5e58e8220f09fa7b60d0a0d0ae5b0be");
                        start("cat.exl \"工厂 记录\" >> \"工厂 备份\"");
                    }
                    case 20 -> {
                        ShellFilesChecks.assertUtf8(test, "EXL append untouched bytes", disk.read("/home/工厂 备份"),
                                "efbbbfe5b7a5e58e8220f09fa7b60d0a0d0ae5b0be".repeat(2));
                        start("echo z | sort | run tail -n 1 | js pipe.js | myhead > closed");
                        shell.removed(FakePlayerFactory.getMinecraft(test.getLevel()));
                    }
                    case 21 -> {
                        test.assertTrue("z js\n".equals(disk.read("/home/closed")), status);
                        System.out.println("IFN_LOOMUTILS_OK " + host.router().kernel().status());
                        test.succeed();
                        return;
                    }
                }
            }
            test.runAfterDelay(5, this::poll);
        } catch (IOException error) { throw new IllegalStateException("LoomUtils step " + step, error); }
    }
}
