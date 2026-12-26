package com.covalent.ifn.loom;

import com.covalent.ifn.menu.FactoryLoomShellMenu;
import com.covalent.ifn.net.ShellViewPayload;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class EditorChecks {
    static void verify(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var machine = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1, 2, 1)));
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(machine.router().getBlockPos().getCenter());
        LoomMachine.recordOwner(level, machine.panel().machine(), player.getUUID());
        LoomLogin.set(machine, player, UUID.randomUUID().toString());
        var json = new Gson();
        String path = "/home/hello world.ls", draft = "print 2;";
        var shell = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 1, player.getInventory(), machine.router());
        test.assertTrue(shell.commands().containsAll(List.of("nano", "vim")), "Both editors available");
        shell.receiveClientAction("line", json.toJson("vim home/hello world.ls"));
        test.assertTrue(shell.vimEditor && shell.fileName.equals(path), "Open Vim by relative path " + shell.output);
        shell.receiveClientAction("saveText", json.toJson("print 1;"));
        test.assertTrue(shell.saveRevision == 1 && shell.fileName.equals(path)
                && "print 1;".equals(machine.mount(path).volume().read(path)), "Write without closing");
        shell.rememberView(new ShellViewPayload(1, shell.pageId, path, "", draft, 6, 0, 0));
        shell.removed(player);

        var resumed = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 2, player.getInventory(), machine.router());
        test.assertTrue(resumed.vimEditor && resumed.restoredCaret == 6 && resumed.restoredDraft.equals(draft)
                && resumed.fileText.equals("print 1;"), "Restore Vim, cursor, draft and original");
        machine.mount(path).volume().save(path, "print 3;");
        resumed.receiveClientAction("saveAndClose", json.toJson(draft));
        test.assertTrue(resumed.saveRevision == 1 && resumed.output.contains("E_FILE_CHANGED") && resumed.vimEditor
                && resumed.fileName.equals(path) && machine.mount(path).volume().read(path).equals("print 3;"),
                "Conflict must keep Vim open and preserve the other writer's file " + resumed.output);
        resumed.receiveClientAction("closeFile", "");
        resumed.receiveClientAction("line", json.toJson("nano " + path));
        test.assertTrue(!resumed.vimEditor && resumed.fileText.equals("print 3;"), "Discard and reopen with nano");
        resumed.receiveClientAction("closeFile", "");
        resumed.removed(player);

        var next = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 3, player.getInventory(), machine.router());
        next.receiveClientAction("line", json.toJson("vim " + path));
        next.receiveClientAction("saveAndClose", json.toJson("print 4;\r\n"));
        test.assertTrue(next.fileName.isEmpty() && !next.vimEditor && next.saveRevision == 1
                && "print 4;\r\n".equals(machine.mount(path).volume().read(path)), "Write and quit " + next.output);
        next.removed(player);
        test.succeed();
    }
}
