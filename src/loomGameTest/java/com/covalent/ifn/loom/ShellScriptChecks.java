package com.covalent.ifn.loom;

import com.covalent.ifn.menu.FactoryLoomShellMenu;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class ShellScriptChecks {
    private static final String ARG = "工厂 | wc > injected && exit 99";
    private static final String OUT = "/home/line one/";
    private final GameTestHelper test;
    private final LoomMachine host;
    private final FactoryLoomShellMenu shell;
    private final UUID user;
    private final Gson json = new Gson();
    private int step, waits;
    private String pid;

    ShellScriptChecks(GameTestHelper test) throws IOException {
        this.test = test;
        host = LoomGameFactory.shellHost(test);
        var player = FakePlayerFactory.getMinecraft(test.getLevel());
        user = player.getUUID();
        var disk = host.mount("/").volume();
        disk.save("/home/daily run.sh", """
                # report
                mkdir 'line one'
                cd 'line one'
                pwd > cwd
                echo "$0" "$#" '$1' "$1" > args
                test -d /data && touch skipped
                true || touch skipped
                false && touch skipped
                false || echo $? > status
                run ../fail.ls | head.exl > partial || echo $? >> status
                grep missing args || echo $? >> status
                echo z | js ../pipe.js | run head -n 1 > pipe
                if test -f pipe; then
                    cp pipe copy
                else
                    touch skipped
                fi
                if test -f skipped; then
                    exit 90
                else
                    run ../pid.ls > pid
                fi
                echo x > missing/report || echo $? >> status
                echo x | head.exl > missing/report || echo $? >> status
                echo completed
                exit 0
                touch skipped
                """);
        disk.save("/home/pipe.js", "sleep(10); console.log(mpm.call('std/process.stdin').trim(), 'js');");
        disk.save("/home/pid.ls", """
                import "std/process" as proc;
                print proc.pid();
                print proc.cwd();
                return 0;
                """);
        disk.save("/home/fail.ls", "print 10; return 7;");
        disk.save("/home/bad.sh", "touch premature\nif true; then\necho oops\n");
        disk.save("/home/early.sh", "exit 23\ntouch late\n");
        disk.save("/home/deny.sh", "touch /home/forbidden\n");
        disk.save("/home/swap.sh", "echo wrong > /data/output\n");
        disk.save("/home/delayed.js", """
                mpm.call('std/fs.write','/home/ready','yes');
                sleep(50);
                mpm.call('std/fs.write','/home/late','no');
                """);
        disk.save("/home/kill.sh", "echo before\njs wait.js > unfinished\ntouch late\n");
        disk.save("/home/wait.js", "mpm.call('std/fs.write','/home/started','yes'); while (true) { sleep(40); }");
        disk.save("/home/车间 🧶.sh", "\uFEFF" + """
                if test "$#" != 4; then
                    exit 31
                fi
                run '参数 检查.ls' "$1" "$2" "$3" "$4" > '中文 日志' || exit 32
                echo -n '头\uFEFF尾' >> '中文 日志'
                cat '中文 日志' | cat.exl > "副本 🧶"
                cat '中文 日志' >> "副本 🧶"
                cat "副本 🧶"
                """.replace("\n", "\r\n"));
        disk.save("/home/参数 检查.ls", "\uFEFF" + """
                import "std/process" as proc;
                if (proc.argc() != 5 || proc.argv(2) != "") { return 33; }
                print proc.argv(1);
                proc.write("\\n");
                print proc.argv(3);
                print proc.argv(4);
                return 0;
                """.replace("\n", "\r\n"));
        disk.save("/home/closed.sh", "echo closed | head.exl > done\n");
        shell = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 6, player.getInventory(), host.router());
        test.runAfterDelay(250, this::poll);
    }

    private void line(String command) {
        shell.receiveClientAction("line", json.toJson(command));
    }

    private void start(String command) throws IOException {
        line(command);
        test.assertTrue(ScriptJobs.reservedBytes(host) > 0, command + " failed to launch " + shell.output);
        var jobs = ScriptJobs.status(host, "", false, user, true);
        pid = jobs.lines().reduce((a,b) -> b).orElseThrow().split(" ")[0];
    }

    private String status() throws IOException {
        return ScriptJobs.status(host, pid, false, user, true);
    }

    private void poll() {
        try {
            if (++waits % 250 == 0) LoomGameFactory.supplyPower(host);
            boolean active = ScriptJobs.reservedBytes(host) > 0;
            if (step == 3) {
                test.assertTrue(active && status().startsWith("PAUSED") && !host.mount("/").volume().isDirectory("/home/line one"),
                        "Paused before first command " + status());
                ScriptJobs.control(host, "resume", pid, user, true);
                step++;
            } else if (step == 8) {
                test.assertTrue(active, "Waiting JS stage stopped early " + status());
                if ("yes".equals(host.mount("/").volume().read("/home/started"))) {
                    test.assertTrue(status().contains("before"), "In-progress transcript " + status());
                    ScriptJobs.status(host, pid, true, user, true);
                    step++;
                }
            } else if (step == 13) {
                test.assertTrue(active, "Delayed JS stopped before swap " + status());
                if ("yes".equals(host.mount("/").volume().read("/home/ready"))) {
                    host.drive().getInternalInventory().setItemDirect(1, LoomGameFactory.formatDisk(test));
                    step++;
                }
            } else if (!active) {
                var disk = host.mount("/").volume();
                String log = pid == null ? shell.output : status();
                String detail = "shell script step " + step + " " + log;
                switch (step++) {
                    case 0 -> line("cd /home");
                    case 1 -> start("check 'daily run.sh'");
                    case 2 -> {
                        test.assertTrue(log.startsWith("DONE K0") && !disk.isDirectory("/home/line one"), detail);
                        start("sh 'daily run.sh' '" + ARG + "'");
                        ScriptJobs.control(host, "pause", pid, user, true);
                    }
                    case 4 -> {
                        var jobs = ScriptJobs.status(host, "", false, user, true);
                        test.assertTrue(jobs.lines().count() == 2 && jobs.contains(pid + " DONE K0 exit=0 /home/daily run.sh")
                                && log.contains("completed"), detail + " " + jobs);
                        test.assertTrue(shell.directory.equals("/home") && "/home/line one".equals(java.util.Objects.toString(disk.read(OUT + "cwd"), "").strip())
                                && (pid + "\n/home/line one\n").equals(disk.read(OUT + "pid")), "Process identity " + detail);
                        test.assertTrue(("/home/daily run.sh 1 $1 " + ARG + "\n").equals(disk.read(OUT + "args"))
                                && disk.read(OUT + "injected") == null, "Quoted argument " + detail);
                        test.assertTrue("1\n7\n1\n1\n1\n".equals(disk.read(OUT + "status")) && disk.read(OUT + "partial") == null
                                && disk.read(OUT + "skipped") == null, "Short circuit " + detail);
                        test.assertTrue("z js\n".equals(disk.read(OUT + "copy")), "Pipeline order " + detail);
                        start("run early.sh");
                    }
                    case 5 -> {
                        test.assertTrue(log.startsWith("FAILED K0 exit=23") && disk.read("/home/late") == null, detail);
                        pid = Integer.toString(host.router().kernel().submit(host, "/home/deny.sh", null, UUID.randomUUID(), () -> false));
                    }
                    case 6 -> {
                        test.assertTrue(log.contains("E_PERM") && disk.read("/home/forbidden") == null, detail);
                        host.drive().getInternalInventory().setItemDirect(1, LoomGameFactory.formatDisk(test));
                        start("sh swap.sh");
                        host.drive().getInternalInventory().setItemDirect(1, LoomGameFactory.formatDisk(test));
                    }
                    case 7 -> {
                        test.assertTrue(log.contains("E_CHANGED") && host.mount("/data").volume().read("/output") == null, detail);
                        start("sh kill.sh");
                    }
                    case 9 -> {
                        test.assertTrue(log.startsWith("STOP") && log.contains("before") && disk.read("/home/unfinished") == null && disk.read("/home/late") == null, detail);
                        start("sh bad.sh");
                    }
                    case 10 -> {
                        test.assertTrue(log.contains("E_SH_SYNTAX line 3") && disk.read("/home/premature") == null, detail);
                        start("sh /os/lib/tools.sh");
                    }
                    case 11 -> {
                        test.assertTrue(log.equals("DONE K0 exit=0\n8\n"), detail);
                        start("run /os/lib/tools.sh grep");
                    }
                    case 12 -> {
                        test.assertTrue(log.equals("DONE K0 exit=0\ngrep.ls\n"), detail);
                        host.mount("/data").volume().save("/swap.sh", "js /home/delayed.js\n");
                        start("sh /data/swap.sh");
                    }
                    case 14 -> {
                        test.assertTrue(log.contains("E_CHANGED") && disk.read("/home/late") == null, detail);
                        start("check '车间 🧶.sh'");
                    }
                    case 15 -> {
                        test.assertTrue(log.startsWith("DONE K0") && disk.read("/home/中文 日志") == null, detail);
                        var variables = new MpmEnvironment(host);
                        variables.command("set SCRIPT 车间 🧶.sh", true);
                        variables.command("set QUOTED 值 \"好\"", true);
                        variables.command("set APOSTROPHE a'b", true);
                        start("sh $SCRIPT '车间 🧶' '' $QUOTED $APOSTROPHE");
                    }
                    case 16 -> {
                        String header = "DONE K0 exit=0\n";
                        test.assertTrue(log.startsWith(header), detail);
                        String bytes = "e8bda6e997b420f09fa7b60a0ae580bc2022e5a5bd220a6127620ae5a4b4efbbbfe5b0be";
                        ShellFilesChecks.assertUtf8(test, "Quoted argv and internal BOM", disk.read("/home/中文 日志"), bytes);
                        ShellFilesChecks.assertUtf8(test, "Script append", disk.read("/home/副本 🧶"), bytes.repeat(2));
                        ShellFilesChecks.assertUtf8(test, "Script transcript", log.substring(header.length()), bytes.repeat(2));
                        start("run closed.sh");
                        shell.removed(FakePlayerFactory.getMinecraft(test.getLevel()));
                    }
                    case 17 -> {
                        test.assertTrue(log.startsWith("DONE K0 exit=0") && "closed\n".equals(disk.read("/home/done")), detail);
                        System.out.println("IFN_SHELL_SCRIPTS_OK " + host.router().kernel().status());
                        test.succeed();
                        return;
                    }
                    default -> throw new IllegalStateException(detail);
                }
            }
            test.runAfterDelay(5, this::poll);
        } catch (IOException error) {
            throw new IllegalStateException("Shell scripts step " + step, error);
        }
    }
}
