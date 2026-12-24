package com.covalent.ifn.loom;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.*;
import com.covalent.ifn.client.WorkshopScreen;
import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.workshop.WorkshopMenu;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.*;
import static com.covalent.ifn.registry.IfnBlocks.*;

@EventBusSubscriber(modid="ifn", value=net.neoforged.api.distmarker.Dist.CLIENT)
@GameTestHolder("ifn")
@PrefixGameTestTemplate(false)
public final class ClientAcceptance {
    private static MultipleTestTracker tracker;
    private static volatile boolean ready, finished, routerSeen, storageSeen, shellSeen, returned;
    private static volatile int captured, editorStep;
    private static final String EDIT_PATH = "/home/beta.ls";
    private static final String EDIT_TEXT = "print \"工厂 UTF-8\";";
    private static int frames, seen, ticks, last = -1;
    private static net.minecraft.client.gui.screens.Screen lastScreen;
    private static final String WORLD = System.getProperty("ifn.testWorld", "");

    private static void click(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.gui.components.AbstractWidget widget) {
        double x = widget.getX() + widget.getWidth() * 0.5;
        double y = widget.getY() + widget.getHeight() * 0.5;
        if (!widget.active || !widget.visible || !screen.mouseClicked(x,y,0))
            throw new AssertionError("Inactive control " + widget.getMessage().getString());
        screen.mouseReleased(x,y,0);
    }

    private static void switchTerminal(net.minecraft.client.gui.screens.Screen screen) {
        var button = screen.children().stream().filter(com.covalent.ifn.client.TerminalSwitchButton.class::isInstance)
                .map(com.covalent.ifn.client.TerminalSwitchButton.class::cast).findFirst().orElseThrow();
        if (button.getTooltipMessage().getFirst().getString().contains("%s")) throw new AssertionError("Switch tooltip");
        click(screen,button);
    }

    private static void enter(net.minecraft.client.gui.screens.Screen screen, String text) {
        if (screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox input && input.visible) input.setValue("");
        for (char ch : text.toCharArray()) screen.charTyped(ch,0);
        screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER,0,0);
    }

    private static void editors(Minecraft mc, com.covalent.ifn.client.FactoryLoomShellScreen shell) {
        var menu = shell.getMenu();
        if (++seen < 10) return;
        switch (editorStep) {
            case 0 -> enter(shell,"vim " + EDIT_PATH);
            case 1 -> {
                if (!menu.vimEditor || !menu.fileName.equals(EDIT_PATH)) return;
                for (char ch : ("i" + EDIT_TEXT).toCharArray()) shell.charTyped(ch,0);
                shell.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE,0,0);
            }
            case 2 -> {
                Screenshot.grab(mc.gameDirectory,"ifn-VIM.png",mc.getMainRenderTarget(),msg -> {});
                enter(shell,":wq");
            }
            case 3 -> {
                if (!menu.fileName.isEmpty()) return;
                enter(shell,"nano " + EDIT_PATH);
            }
            case 4 -> {
                if (menu.vimEditor || !menu.fileName.equals(EDIT_PATH)) return;
                if (!menu.fileText.equals(EDIT_TEXT)) throw new AssertionError("Vim file text " + menu.fileText);
                Screenshot.grab(mc.gameDirectory,"ifn-NANO.png",mc.getMainRenderTarget(),msg -> {});
                shell.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_X,0,org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL);
            }
            case 5 -> {
                if (!menu.fileName.isEmpty()) return;
                System.out.println("IFN_CLIENT_EDITORS_OK vim-write-quit nano-reopen UTF-8");
            }
            default -> { return; }
        }
        editorStep++;
        seen = 0;
    }

    @SubscribeEvent public static void client(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (WORLD.isEmpty() || mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        if (!ready && ++frames >= 30 && mc.screen == null) {
            float volume = mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER);
            if (volume != 0.0f) throw new AssertionError("Test client master volume " + volume);
            System.out.println("IFN_CLIENT_AUDIO_OK master=" + volume);
            for (var entry : ReleaseContentChecks.BLOCKS) {
                var block = entry.get();
                var missing = mc.getModelManager().getMissingModel();
                var stack = block.asItem().getDefaultInstance();
                if (mc.getBlockRenderer().getBlockModel(block.defaultBlockState()) == missing
                        || mc.getItemRenderer().getModel(stack,mc.level,mc.player,0) == missing
                        || !net.minecraft.client.resources.language.I18n.exists(block.getDescriptionId()))
                    throw new AssertionError("Missing asset " + block);
            }
            String folders = System.getProperty("fml.modFolders","").replace('\\','/');
            if (!folders.contains(".jar") || folders.contains("/classes/java/main") || folders.contains("/resources/main"))
                throw new AssertionError("Expected packaged IFN");
            System.out.println("IFN_CLIENT_JAR_OK bundled production classes and resources, locale=" + mc.getLanguageManager().getSelected());
            var pages = IfnItems.COMPUTER_NETWORKS.get().getDefaultInstance().get(DataComponents.WRITTEN_BOOK_CONTENT).pages();
            int max = 0, page = 0;
            for (var content : pages) {
                var text = content.raw();
                int lines = mc.font.split(text,114).size();
                page++;
                if (lines > 14 || text.getString().contains("book.ifn."))
                    throw new AssertionError("IFN_CLIENT_BOOK_LAYOUT page=" + page + " lines=" + lines);
                max = Math.max(max,lines);
            }
            int models = ReleaseContentChecks.BLOCKS.size();
            System.out.println("IFN_CLIENT_MODELS_OK renderedModels=" + models + " items=" + models
                    + " pages=" + pages.size() + " maxLines=" + max);
            ready = true;
        }
        if (lastScreen != mc.screen) {
            lastScreen = mc.screen;
            seen = 0;
        }
        if (mc.screen instanceof WorkshopScreen view && view.getMenu().formed) {
            var menu = view.getMenu();
            int n = menu.host.kind().ordinal();
            if ((captured & (1 << n)) == 0 && ++seen > 9) {
                if (menu.host.kind().simulated() && !menu.status.equals("ready")) throw new AssertionError("Client menu " + menu.status);
                if (seen == 10) Screenshot.grab(mc.gameDirectory,"ifn-" + menu.host.kind().name() + ".png",mc.getMainRenderTarget(),msg -> {});
                if (seen == 10) System.out.println("IFN_CLIENT_SCREEN_OK " + menu.host.kind() + " slot=" + menu.page + " status=" + menu.status);
                if (menu.host.kind().simulated()) {
                    if (seen == 10) {
                        var field = view.children().stream().filter(appeng.client.gui.widgets.AETextField.class::isInstance)
                                .map(appeng.client.gui.widgets.AETextField.class::cast).findFirst().orElseThrow();
                        click(view,field);
                        field.selectAll();
                        for (char ch : "/os/lib/descent.ls".toCharArray()) view.charTyped(ch,0);
                        return;
                    }
                    var apply = view.children().stream().filter(appeng.client.gui.widgets.AE2Button.class::isInstance)
                            .map(appeng.client.gui.widgets.AE2Button.class::cast)
                            .filter(b -> b.getMessage().getString().equals(net.minecraft.client.resources.language.I18n.get("gui.ifn.workshop.apply")))
                            .findFirst().orElseThrow();
                    if (!apply.active && seen < 25) return;
                    click(view,apply);
                }
                captured |= 1 << n;
                seen = 0;
            }
        }
        if (!routerSeen && mc.screen instanceof com.covalent.ifn.client.RouterScreen router && ++seen > 12) {
            if (mc.font.width(net.minecraft.client.resources.language.I18n.get("gui.ifn.router.mask")) > 54)
                throw new AssertionError("Router mask label overlaps field");
            if (LIGHTNING && seen == 13) {
                if (!router.getMenu().lightning) throw new AssertionError("Missing lightning card");
                var input = router.children().stream().filter(appeng.client.gui.widgets.AETextField.class::isInstance)
                        .map(appeng.client.gui.widgets.AETextField.class::cast).filter(w -> w.visible).findFirst().orElseThrow();
                var tune = router.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                        .map(net.minecraft.client.gui.components.Button.class::cast)
                        .filter(w -> w.getMessage().getString().equals(net.minecraft.client.resources.language.I18n.get("gui.ifn.router.tune")))
                        .findFirst().orElseThrow();
                if (input.getRight() >= tune.getX()) throw new AssertionError("Overlapping frequency controls");
                click(router,input);
                input.selectAll();
                for (char ch : "314159".toCharArray()) router.charTyped(ch,0);
                click(router,tune);
                return;
            }
            if (LIGHTNING && (seen < 19 || router.getMenu().frequency != 314159)) return;
            Screenshot.grab(mc.gameDirectory,"ifn-ROUTER.png",mc.getMainRenderTarget(),msg -> {});
            routerSeen = true;
            seen = 0;
        }
        if (!returned && mc.screen instanceof com.covalent.ifn.client.FactoryStorageScreen storage && ++seen > 12) {
            if (shellSeen) returned = true;
            else if (!storageSeen) {
                Screenshot.grab(mc.gameDirectory,"ifn-DOMAIN.png",mc.getMainRenderTarget(),msg -> {});
                storageSeen = true;
                switchTerminal(storage);
            }
            seen = 0;
        }
        if (mc.screen instanceof com.covalent.ifn.client.FactoryLoomShellScreen local && !local.getMenu().domainTerminal()) {
            editors(mc,local);
        } else if (!shellSeen && mc.screen instanceof com.covalent.ifn.client.FactoryLoomShellScreen shell && ++seen > 12) {
            Screenshot.grab(mc.gameDirectory,"ifn-DOMAIN_SHELL.png",mc.getMainRenderTarget(),msg -> {});
            shellSeen = true;
            switchTerminal(shell);
            seen = 0;
        }
        if (finished && ++frames > 100) mc.stop();
    }

    @SubscribeEvent public static void server(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (!ready || finished || WORLD.isEmpty() || server.isDedicatedServer() || server.getPlayerCount() != 1
                || !server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(WORLD)) return;
        if (tracker == null) {
            var level = server.overworld();
            var functions = GameTestRegistry.getAllTestFunctions().stream().filter(t -> t.structureName().startsWith("ifn:")).toList();
            var batches = new ArrayList<>(GameTestBatchFactory.fromTestFunction(functions,level));
            batches.sort(Comparator.comparing(b -> b.name().startsWith("real_screens")));
            var runner = GameTestRunner.Builder.fromBatches(batches,level)
                    .newStructureSpawner(new StructureGridSpawner(new BlockPos(32,66,32),5,false)).build();
            tracker = new MultipleTestTracker(runner.getTestInfos());
            tracker.addFailureListener(info -> {
                System.out.println("IFN_CLIENT_FAILED " + info.getTestName());
                if (info.getError() != null) info.getError().printStackTrace();
            });
            System.out.println("IFN_CLIENT_BEGIN " + tracker.getTotalCount());
            server.tickRateManager().requestGameToSprint(150000);
            runner.start();
        }
        if (last != tracker.getDoneCount() || ++ticks % 5000 == 0) {
            last = tracker.getDoneCount();
            System.out.println("IFN_CLIENT_PROGRESS " + tracker.getProgressBar());
        }
        if (!tracker.isDone()) return;
        server.tickRateManager().stopSprinting();
        boolean success = tracker.getTotalCount() >= 23 && !tracker.hasFailedRequired() && !tracker.hasFailedOptional() && captured == 15;
        System.out.println("IFN_CLIENT_END pass=" + success + " total=" + tracker.getTotalCount() + " screens=" + captured);
        if (success) {
            try {
                java.nio.file.Files.writeString(server.getWorldPath(LevelResource.ROOT).resolve("ifn-passed.txt"),
                        "Passed " + tracker.getTotalCount() + " tests");
            } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        }
        finished = true;
    }

    @GameTest(template="loom_lab",batch="real_screens",timeoutTicks=900)
    public static void screens(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var server = level.getServer();
        server.tickRateManager().stopSprinting();
        var player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.CREATIVE);
        var root = test.absolutePos(new BlockPos(2,2,2));
        var host = LoomGameFactory.build(test,root);
        for (int x=0; x<18; x++) for (int z=0; z<18; z++)
            level.setBlockAndUpdate(root.offset(x,-1,z),FACTORY_FLOOR.get().defaultBlockState());
        var lan = WorkshopChecks.room(level,root.east(5),NETWORK_ROOM_CONTROLLER.get(),SHIELDED_WALL.get());
        level.setBlockAndUpdate(lan.getBlockPos().east(),NETWORK_SWITCH.get().defaultBlockState());
        lan.getInternalInventory().setItemDirect(0,IfnItems.RANGE_CARD.get().getDefaultInstance());
        var pool = WorkshopChecks.room(level,root.east(11),CRAFTING_WORKSHOP_CONTROLLER.get(),SHIELDED_WALL.get(),SOUNDPROOF_WALL.get());
        level.setBlockAndUpdate(pool.getBlockPos().east(),appeng.core.definitions.AEBlocks.MOLECULAR_ASSEMBLER.block().defaultBlockState());
        var sim = WorkshopChecks.room(level,root.south(9),SIMULATED_CRAFTING_CONTROLLER.get(),REINFORCED_WALL.get(),SHIELDED_WALL.get());
        var proc = WorkshopChecks.room(level,root.south(9).east(9),SIMULATED_PROCESSING_CONTROLLER.get(),REINFORCED_WALL.get(),SOUNDPROOF_WALL.get(),SHIELDED_WALL.get());
        proc.getInternalInventory().setItemDirect(0,Items.FURNACE.getDefaultInstance());
        proc.getInternalInventory().setItemDirect(1,PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.SAND),32)),
                List.of(new GenericStack(AEItemKey.of(Items.GLASS),32))));
        var cells = new ItemStack[9];
        Arrays.fill(cells,ItemStack.EMPTY);
        cells[0]=Items.OAK_LOG.getDefaultInstance();
        var input = CraftingInput.of(1,1,List.of(cells[0]));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
        sim.getInternalInventory().setItemDirect(0,PatternDetailsHelper.encodeCraftingPattern(recipe,cells,
                recipe.value().assemble(input,level.registryAccess()),false,false));
        FactoryMultiblock.refresh(level,host.panel().getBlockPos());
        var entrance = lan.getBlockPos().north();
        DoorChecks.place(test,entrance,(com.covalent.ifn.workshop.WorkshopDoor)SHIELDED_DOOR.get(),false);
        DoorChecks.use(test,entrance,player);
        player.teleportTo(entrance.getX()+0.5,entrance.getY(),entrance.getZ()+0.5);
        test.runAtTickTime(18,() -> {
            DoorChecks.expect(test,entrance,true);
            player.teleportTo(entrance.getX()+0.5,entrance.getY(),entrance.getZ()-1.5);
        });
        test.runAtTickTime(36,() -> {
            DoorChecks.expect(test,entrance,false);
            level.setBlockAndUpdate(entrance.north(),net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
            player.teleportTo(entrance.getX()+0.5,entrance.getY(),entrance.getZ()+0.5);
        });
        test.runAtTickTime(41,() -> {
            level.removeBlock(entrance.north(),false);
            DoorChecks.expect(test,entrance,true);
        });
        test.runAtTickTime(58,() -> {
            DoorChecks.expect(test,entrance,true);
            player.teleportTo(entrance.getX()+0.5,entrance.getY(),entrance.getZ()-1.5);
        });
        test.runAtTickTime(77,() -> {
            DoorChecks.expect(test,entrance,false);
            test.assertTrue(lan.panel()==host.panel(),"Door disrupted workshop");
            System.out.println("IFN_CLIENT_DOOR_OK occupied=true auto=true powerLoss=true");
        });
        int t = 80;
        for (var c : List.of(lan,pool,sim,proc)) {
            var pos = c.getBlockPos();
            test.runAtTickTime(t,() -> player.teleportTo(pos.getX()+0.5,pos.getY(),pos.getZ()+1.5));
            test.runAtTickTime(t+25,() -> {
                test.assertTrue(c.panel() != null,"Unformed client room " + c.kind());
                appeng.menu.MenuOpener.open(WorkshopMenu.TYPE,player,appeng.menu.locator.MenuLocators.forBlockEntity(c));
            });
            test.runAtTickTime(t+85,() -> {
                test.assertTrue((captured & 1 << c.kind().ordinal()) != 0,"Missing client screen " + c.kind());
                if (c.kind().simulated()) test.assertTrue(c.operator(c.kind() == com.covalent.ifn.workshop.WorkshopBlock.Kind.PROCESSING ? 1 : 0)
                        .equals("/os/lib/descent.ls"),"Client solver edit");
                player.closeContainer();
            });
            t += 95;
        }
        LoomMachine.recordOwner(level,host.panel().machine(),player.getUUID());
        LoomLogin.set(host,player,UUID.randomUUID().toString());
        var pos = host.router().getBlockPos();
        test.runAtTickTime(t,() -> {
            LoomGameFactory.supplyPower(host);
            player.teleportTo(pos.getX()+0.5,pos.getY(),pos.getZ()+1.5);
        });
        test.runAtTickTime(t+15,() -> appeng.menu.MenuOpener.open(com.covalent.ifn.menu.FactoryLoomShellMenu.TYPE,player,
                appeng.menu.locator.MenuLocators.forBlockEntity(host.router())));
        test.runAtTickTime(t+130,() -> {
            test.assertTrue(editorStep == 6,"Editor step " + editorStep + " " +
                    (player.containerMenu instanceof com.covalent.ifn.menu.FactoryLoomShellMenu shell ? shell.output : "menu closed"));
            player.closeContainer();
        });
        t += 145;
        var router = root.south(6);
        level.setBlockAndUpdate(router,(LIGHTNING ? WIRELESS_ROUTERS.get("wireless_router_l3").get()
                : NETWORK_ROUTER_L3.get()).defaultBlockState());
        var routerHost = (com.covalent.ifn.block.NetworkRouterBlockEntity)level.getBlockEntity(router);
        if (LIGHTNING) routerHost.getUpgrades().setItemDirect(0,IfnItems.LIGHTNING_CARD.get().getDefaultInstance());
        test.runAtTickTime(t,() -> player.teleportTo(router.getX()+0.5,router.getY(),router.getZ()+1.5));
        test.runAtTickTime(t+20,() -> appeng.menu.MenuOpener.open(com.covalent.ifn.menu.RouterMenu.TYPE,player,
                appeng.menu.locator.MenuLocators.forBlockEntity(level.getBlockEntity(router))));
        test.runAtTickTime(t+70,() -> {
            test.assertTrue(routerSeen && (!LIGHTNING || routerHost.frequency() == 314159),"Router UI " + routerHost.frequency());
            player.closeContainer();
            System.out.println("IFN_CLIENT_ROUTER_OK frequency=" + routerHost.frequency());
            if (!LIGHTNING) test.succeed();
        });
        if (!LIGHTNING) return;
        var main = root.south(6).east(5);
        var terminal = main.east(2);
        var controller = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                net.minecraft.resources.ResourceLocation.parse("ae2lt:wireless_overloaded_controller"));
        level.setBlockAndUpdate(main,controller.defaultBlockState());
        level.setBlockAndUpdate(main.east(),OVERLOAD_ROOT.get().defaultBlockState());
        level.setBlockAndUpdate(main.west(),appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(terminal,DOMAIN_TERMINAL.get().defaultBlockState());
        var domain = (com.covalent.ifn.block.DomainTerminalBlockEntity)level.getBlockEntity(terminal);
        var rootUnit = (com.covalent.ifn.block.RootControllerUnitBlockEntity)level.getBlockEntity(main.east());
        rootUnit.getMainNode().setOwningPlayer(player);
        test.runAtTickTime(t+80,() -> player.teleportTo(terminal.getX()+0.5,terminal.getY(),terminal.getZ()+1.5));
        test.runAtTickTime(t+105,() -> {
            test.assertTrue(domain.permits(player),"Domain access " + rootUnit.hasController() + "/" + rootUnit.globalActive());
            var hit = new net.minecraft.world.phys.BlockHitResult(terminal.getCenter(),net.minecraft.core.Direction.UP,terminal,false);
            level.getBlockState(terminal).useWithoutItem(level,player,hit);
        });
        test.runAtTickTime(t+225,() -> {
            test.assertTrue(storageSeen && shellSeen && returned,"Domain switching " + storageSeen + "/" + shellSeen + "/" + returned);
            player.closeContainer();
            System.out.println("IFN_DOMAIN_OK storage-shell-storage");
            test.succeed();
        });
    }
}
