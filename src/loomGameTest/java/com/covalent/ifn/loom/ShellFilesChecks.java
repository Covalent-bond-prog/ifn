package com.covalent.ifn.loom;

import com.covalent.ifn.menu.FactoryLoomShellMenu;
import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class ShellFilesChecks {
    static void assertUtf8(GameTestHelper test, String label, String text, String expectedHex) {
        String actual = text == null ? "missing" : HexFormat.of().formatHex(text.getBytes(StandardCharsets.UTF_8));
        test.assertTrue(expectedHex.equals(actual), label + " expected " + expectedHex + ", got " + actual);
    }

    static void verify(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var machine = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1, 2, 1)));
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(machine.router().getBlockPos().getCenter());
        LoomMachine.recordOwner(level, machine.panel().machine(), player.getUUID());
        LoomLogin.set(machine, player, UUID.randomUUID().toString());
        var disk = LoomGameFactory.formatDisk(test);
        machine.drive().getInternalInventory().setItemDirect(1, disk);
        machine.mount("/").volume().save("/home/pages", "p".repeat(2399) + "🧶" + "p".repeat(599) + "END_OF_PAGE");
        var shell = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 1, player.getInventory(), machine.router());
        test.assertTrue(shell.commands().containsAll(LoomFileCommands.READ) && shell.commands().containsAll(LoomFileCommands.WRITE), "File commands available");
        var json = new Gson();
        var commands = List.of(
                "mkdir -p '/home/line one/src'", "cd '/home/line one'", "cp /os/lib/hello.ls src/start.ls",
                "touch .hidden", "tree -L 1", "tree -afh", "cp -r . /data/backup", "find /data -name '*.ls' -type f",
                "mv /data/backup/src/start.ls deployed.ls", "ls -lah", "rm -r .", "rmdir src", "rm src/start.ls",
                "rmdir src", "stat deployed.ls", "df -h", "du -h .", "cat ../pages", "more", "rm -r /data/backup",
                "echo 'A | B > C' > 'line log'", "echo beta >> 'line log'", "echo bad > 'line log'",
                "cat 'line log' | grep -in B | tail -n 1", "wc -l 'line log'", "find . -type f -name '*.ls' | wc -l",
                "grep -i B 'line log' | sort | uniq -c > /data/summary", "which tree", "which mpm", "devices | head -n 1",
                "which sh", "which grep", "which grep.exl", "which cat", "which cat.exl", "which sort.exl", "which uniq.exl",
                "echo '车间 🧶' > '中文 日志'", "echo '' >> '中文 日志'", "echo -n '他说 \"好\"' \"'\" >> '中文 日志'",
                "cat '中文 日志' > '中文 副本'", "cat \"中文 日志\" >> \"中文 副本\"",
                "cat ../pages > '整页 🧶'", "\uFEFFecho -n 'literal $UNKNOWN end' > '有 $UNKNOWN 文件'",
                "env set VALUE 车间  🧶 'x' \"好\" | tail > other", "env set DEST '双' \"引号\" 🧶",
                "echo -n $VALUE > $DEST", "cat $DEST | grep -F $VALUE > matched",
                "env set DESTDIR '工厂' 🧶", "mkdir $DESTDIR", "cd $DESTDIR", "cd ..", "rmdir $DESTDIR",
                "env set AFILE 目录 名", "cp $DEST $AFILE", "cat $AFILE | wc -mc",
                "echo bad >> /os/kernel", "cat 'line log' | rm deployed.ls", "echo bad > bad.exl", "vim deployed.ls");
        for (int i = 0; i < commands.size(); i++) {
            String command = commands.get(i);
            boolean occupied = i == commands.indexOf("rmdir src");
            test.runAtTickTime(i + 2, () -> {
                shell.receiveClientAction("line", json.toJson(command));
                String out = shell.output.substring(shell.output.lastIndexOf(" $ ") + 3);
                String detail = command + " -> " + out;
                test.assertTrue(LoomEncoding.valid(shell.output), "Split Unicode character " + detail);
                switch (command) {
                    case "cd '/home/line one'" -> test.assertTrue(shell.directory.equals("/home/line one"), detail);
                    case "cd $DESTDIR" -> test.assertTrue(shell.directory.equals("/home/line one/'工厂' 🧶"), detail);
                    case "cd .." -> test.assertTrue(shell.directory.equals("/home/line one"), detail);
                    case "tree -L 1" -> test.assertTrue(out.contains("└── src") && !out.contains("start.ls") && !out.contains(".hidden"), detail);
                    case "tree -afh" -> test.assertTrue(out.contains("/home/line one/.hidden") && out.contains("/home/line one/src/start.ls"), detail);
                    case "find /data -name '*.ls' -type f" -> test.assertTrue(out.contains("/data/backup/src/start.ls"), detail);
                    case "ls -lah" -> test.assertTrue(out.contains("deployed.ls") && out.contains(".hidden") && shell.paths.contains("/home/line one/src"), detail);
                    case "rm -r ." -> test.assertTrue(out.contains("E_CWD"), detail);
                    case "rmdir src" -> test.assertTrue(occupied ? out.contains("E_NOTEMPTY") : out.endsWith("OK"), detail);
                    case "stat deployed.ls" -> test.assertTrue(out.contains("LoomScript") && out.contains(" B  "), detail);
                    case "df -h" -> test.assertTrue(out.contains("B /data") && out.contains("A /") && out.contains("KiB"), detail);
                    case "du -h ." -> test.assertTrue(out.endsWith("/home/line one"), detail);
                    case "cat ../pages" -> test.assertTrue(!out.contains("END_OF_PAGE") && out.contains("more"), detail);
                    case "more" -> test.assertTrue(out.contains("\n🧶") && out.endsWith("END_OF_PAGE"), detail);
                    case "cat $AFILE | wc -mc" -> {
                        String value = "车间  🧶 'x' \"好\" | tail > other";
                        test.assertTrue(out.endsWith("\n" + value.codePointCount(0, value.length()) + " "
                                + value.getBytes(StandardCharsets.UTF_8).length), detail);
                    }
                    case "echo bad > 'line log'" -> test.assertTrue(out.contains("E_EXIST"), detail);
                    case "cat 'line log' | grep -in B | tail -n 1" -> test.assertTrue(out.endsWith("2:beta"), detail);
                    case "wc -l 'line log'" -> test.assertTrue(out.endsWith("\n2"), detail);
                    case "find . -type f -name '*.ls' | wc -l" -> test.assertTrue(out.endsWith("\n1"), detail);
                    case "which tree", "which sh", "which grep", "which cat" ->
                            test.assertTrue(out.contains("\n" + command.substring(6) + "  "), detail);
                    case "which grep.exl", "which cat.exl", "which sort.exl", "which uniq.exl" ->
                            test.assertTrue(out.endsWith("/os/bin/" + command.substring(6)), detail);
                    case "which mpm" -> test.assertTrue(out.endsWith("/os/bin/mpm"), detail);
                    case "devices | head -n 1" -> test.assertTrue(!out.contains("IFN-") && out.lines().count() == 2, detail);
                    case "echo bad >> /os/kernel", "echo bad > bad.exl" -> test.assertTrue(out.contains("E_READONLY"), detail);
                    case "cat 'line log' | rm deployed.ls" -> test.assertTrue(out.contains("E_PIPE"), detail);
                    case "vim deployed.ls" -> test.assertTrue(shell.vimEditor && shell.fileName.equals("/home/line one/deployed.ls") && !shell.fileText.isEmpty(), detail);
                    default -> test.assertTrue(out.endsWith("OK"), detail);
                }
            });
        }
        test.runAtTickTime(commands.size() + 3, () -> {
            try {
                shell.removed(player);
                var boot = machine.mount("/").volume();
                test.assertTrue(!boot.isDirectory("/home/line one/src") && boot.read("/home/line one/deployed.ls").equals(boot.read("/os/lib/hello.ls")), "Persisted move");
                var data = machine.mount("/data").volume();
                test.assertTrue(data.list("/").equals(List.of("summary")) && "1 A | B > C\n1 beta\n".equals(data.read("/summary")), "B has only the filtered output");
                test.assertTrue("A | B > C\nbeta\n".equals(boot.read("/home/line one/line log")), "Create, append and protect existing file");
                String bytes = "e8bda6e997b420f09fa7b60a0ae4bb96e8afb42022e5a5bd222027";
                assertUtf8(test, "echo and append", boot.read("/home/line one/中文 日志"), bytes);
                assertUtf8(test, "cat without final newline", boot.read("/home/line one/中文 副本"), bytes.repeat(2));
                test.assertTrue(boot.read("/home/pages").equals(boot.read("/home/line one/整页 🧶")), "Redirection preserves text beyond display width");
                test.assertTrue("literal $UNKNOWN end".equals(boot.read("/home/line one/有 $UNKNOWN 文件")), "Single quotes stay literal");
                String value = "车间  🧶 'x' \"好\" | tail > other";
                test.assertTrue(value.equals(boot.read("/home/line one/'双' \"引号\" 🧶"))
                        && (value + "\n").equals(boot.read("/home/line one/matched"))
                        && value.equals(boot.read("/home/line one/目录 名")) && boot.read("/home/line one/other") == null,
                        "Environment value must remain one argument and must not add operators");
                machine.drive().getInternalInventory().setItemDirect(1, net.minecraft.world.item.ItemStack.EMPTY);
                var view = new LoomFileCommands(machine, LoomVolume::path, "/");
                var tree = view.run("tree", "/", false).text();
                test.assertTrue(tree.contains("NO VOLUME B:") && tree.contains("deployed.ls") && tree.contains("kernel"), "Tree tolerates missing B");
                var found = view.run("find", "/ -name deployed.ls", false);
                test.assertTrue(found.text().equals("/home/line one/deployed.ls") && found.warning().contains("NO VOLUME B:"), "Diagnostics separate from paths");
                try { view.run("rm", "/home/line one/deployed.ls", false); test.fail("Guest deletion"); }
                catch (IOException expected) { test.assertTrue("E_PERM".equals(expected.getMessage()), "No root permission"); }
                test.succeed();
            } catch (IOException ex) { throw new IllegalStateException(ex); }
        });
    }
}
