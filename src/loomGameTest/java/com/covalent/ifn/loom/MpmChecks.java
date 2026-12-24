package com.covalent.ifn.loom;

import com.covalent.ifn.menu.FactoryLoomShellMenu;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class MpmChecks {
    private MpmChecks() {}

    static void verify(GameTestHelper test) throws IOException {
        var registry = MpmRegistry.current();
        test.assertTrue(registry.index().containsAll(List.of("html", "git", "dfs")), "Built-in MPM packages");
        test.assertTrue(registry.manage(null, "list").contains("html 1.0.0")
                && registry.manage(null, "info git").contains("64 CU · root")
                && registry.manage(null, "import html").equals("import \"/os/lib/mpm/html.mpm\" as html;")
                && registry.manage(null, "tools").contains("/os/bin/dfs.read"), "MPM management");
        DeviceChecks.verify(test);
        IndustrialChecks.verify(test);
        var level = test.getLevel();
        var machine = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1, 2, 1)));
        String storage = StorageChecks.verify(test, machine);
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(machine.router().getBlockPos().getCenter());
        LoomMachine.recordOwner(level, machine.panel().machine(), player.getUUID());
        com.covalent.ifn.loom.k0.MachinePortChecks.verify(test, machine, player.getUUID());
        for (var id : List.of("immersive_engineering", "oritech")) {
            if (!registry.index().contains(id)) continue;
            String path = MpmRegistry.LIB + id + ".mpm";
            var library = registry.library(path, f -> values -> f.name());
            test.assertTrue(((LoomScript.Native)library.get("energy")).call(List.of()).equals("energy")
                    && registry.manage(null, "info " + id).contains("16 CU · root")
                    && registry.manage(null, "import " + id).contains(path), "MPM compatibility library " + id);
        }
        LoomLogin.set(machine, player, UUID.randomUUID().toString());
        var shell = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 1, player.getInventory(), machine.router());
        test.assertTrue(shell.mpmTools.contains("dfs.write") && shell.mpmLibraries.contains("/os/lib/mpm/git.mpm"),
                "Shell discovers tools and libraries");
        shell.receiveClientAction("line", new Gson().toJson("$HTML__HEADING 'A & B'"));
        shell.broadcastChanges();
        test.assertTrue(shell.output.contains("[4 CU] html.heading") && !shell.output.contains("<h1>"),
                "Onboard CPU must pay full MPM cost " + shell.output);
        test.runAfterDelay(1, () -> {
            shell.broadcastChanges();
            test.assertTrue(shell.output.contains("<h1>A &amp; B</h1>"), "Shell MPM output " + shell.output);
            shell.removed(player);
        });
        String file = "/jobs/demo.ls";
        machine.mount(file).volume().save(file, "print 1;");
        expect(machine, false, "E_PERM", "git.init", "/jobs");
        expect(machine, true, "E_ROFS", "git.init", "/os");
        expect(machine, true, "E_ROFS", "git.restore", "/os/kernel", "HEAD");
        expect(machine, true, "E_GIT_PATH", "git.status", "/jobs/.loomgit");
        var volume = machine.mount(file).volume();
        test.assertTrue(volume.read("/os/lib/mpm/git.mpm").contains("commit"), "Mounted MPM metadata");
        try {
            volume.save("/os/bin/git.commit", "override");
            test.fail("Writable tool descriptor");
        } catch (IOException ex) { test.assertTrue("E_ROFS".equals(ex.getMessage()), "Descriptor must be read-only"); }
        call(machine, true, "git.init", "/jobs");
        expect(machine, true, "E_GIT_EXISTS", "git.init", "/jobs");
        test.assertTrue(call(machine, false, "git.status", file).equals("untracked"), "Fresh repository");
        var first = (String) call(machine, true, "git.commit", file, "first");
        test.assertTrue(first.matches("[0-9a-f]{40}"), "Git object ID");
        machine.mount(file).volume().save(file, "print 2;");
        expect(machine, true, "E_GIT_DIRTY", "git.restore", file, "HEAD");
        var second = (String) call(machine, true, "git.commit", file, "second");
        expect(machine, true, "E_GIT_UNCHANGED", "git.commit", file, "duplicate");
        expect(machine, false, "E_PERM", "git.restore", file, "HEAD~1");
        var log = (String) call(machine, false, "git.log", "/jobs");
        test.assertTrue(log.contains(first.substring(0, 12)) && log.contains("second"), "Git log");
        test.assertTrue(call(machine, false, "git.show", file, "HEAD~1").equals("print 1;"), "Git history");
        call(machine, true, "git.restore", file, first);
        test.assertTrue(machine.mount(file).volume().read(file).equals("print 1;"), "Restored volume contents");
        String note = "/jobs/交班 记录.txt";
        machine.mount(note).volume().save(note, "一号线\n工厂 🧶\n");
        var third = (String) call(machine, true, "git.commit", note, "交班");
        var stream = (String) call(machine, false, "git.export", "/jobs");
        test.assertTrue(stream.endsWith("done\n") && stream.contains("工厂 🧶"), "Git export");
        java.nio.file.Files.writeString(java.nio.file.Path.of("mpm-test.fi"), stream);
        java.nio.file.Files.write(java.nio.file.Path.of("mpm-test.ids"), List.of(first, second, third));
        var drive = machine.drive().getInternalInventory();
        drive.setItemDirect(1, LoomGameFactory.formatDisk(test));
        expect(machine, true, "E_GIT_INIT", "git.log", "/data");
        call(machine, true, "git.init", "/data");
        test.assertTrue(call(machine, false, "git.log", "/data").equals(""), "B history isolated");
        drive.setItemDirect(1, net.minecraft.world.item.ItemStack.EMPTY);
        expect(machine, true, "NO VOLUME B:", "git.log", "/data");
        test.assertTrue(call(machine, false, "git.show", file, "HEAD").equals("print 2;"), "A unchanged");
        expect(machine, false, "E_HTML_FRAGMENT", "html.page", "Report", "<img src=x>");
        int job = ScriptJobs.start(machine, "/report.ls", """
                import "/os/lib/mpm/html.mpm" as html;
                import "/os/lib/mpm/git.mpm" as git;
                import "/os/lib/mpm/dfs.mpm" as dfs;
                let ip = "%s";
                dfs.write(ip, "/report.html", html.paragraph(git.show("/jobs/demo.ls", "HEAD")));
                print dfs.read(ip, "/report.html");
                """.formatted(storage), player.getUUID(), true);
        test.succeedWhen(() -> {
            try {
                var status = ScriptJobs.status(machine, Integer.toString(job), false, player.getUUID(), false);
                test.assertTrue(status.contains("DONE") && status.contains("<p>print 2;</p>"), "MPM imports " + status);
                System.out.println("IFN_MPM_OK " + registry.index());
            } catch (IOException ex) { throw new IllegalStateException(ex); }
        });
    }

    private static Object call(LoomMachine machine, boolean root, String name, String... args) throws IOException {
        var function = MpmRegistry.current().tools().get(name);
        return MpmRegistry.invoke(function, root, MpmRegistry.context(machine), List.of(args));
    }

    private static void expect(LoomMachine machine, boolean root, String error, String name, String... args) throws IOException {
        try {
            call(machine, root, name, args);
        } catch (IOException ex) {
            if (ex.getMessage().equals(error)) return;
            throw ex;
        }
        throw new IOException(name + " expected " + error);
    }
}
