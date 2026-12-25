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
public final class IndustrialClient {
    private static MultipleTestTracker tracker;
    private static volatile boolean ready, finished;
    private static int frames, seen, last=-1, ticks;
    private static String current="";
    private static final String WORLD=System.getProperty("ifn.testWorld","");

    @SubscribeEvent public static void client(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (finished) { mc.stop(); return; }
        if (WORLD.isEmpty() || mc.level==null || mc.player==null || mc.getSingleplayerServer()==null) return;
        if (!ready && ++frames>=30 && mc.screen==null) {
            if (mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER)!=0) throw new AssertionError("Audio");
            var missing=mc.getModelManager().getMissingModel();
            for (var block:List.of(EQUIPMENT_CONTROLLER,DATA_COLLECTOR,SERVICE_LIFT,PARALLEL_MODULE)) {
                if (mc.getBlockRenderer().getBlockModel(block.get().defaultBlockState())==missing) throw new AssertionError(block);
            }
            for (var item:IfnItems.IGK.values())
                if (mc.getItemRenderer().getModel(new ItemStack(item.get()),mc.level,mc.player,0)==missing) throw new AssertionError(item);
            System.out.println("IFN_CLIENT_AUDIO_OK master=0 models=12");
            ready=true;
        }
        var scene=IndustrialSurvival.scene;
        if (scene.isEmpty() || IndustrialSurvival.photographed) return;
        if (!scene.equals(current)) { current=scene; seen=0; }
        if (Character.isUpperCase(scene.charAt(0)) && (!(mc.screen instanceof WorkshopScreen screen)
                || !screen.getMenu().formed || !screen.getMenu().host.kind().name().equals(scene))) return;
        if (++seen==24) {
            Screenshot.grab(mc.gameDirectory,"industrial-"+scene+".png",mc.getMainRenderTarget(),msg -> {});
            System.out.println("IFN_SCREEN "+scene);
            IndustrialSurvival.photographed=true;
        }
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

            runner.start();
        }
        if (last != tracker.getDoneCount() || ++ticks % 5000 == 0) {
            last = tracker.getDoneCount();
            System.out.println("IFN_CLIENT_PROGRESS " + tracker.getProgressBar());
        }
        if (!tracker.isDone()) return;
        server.tickRateManager().stopSprinting();
        boolean success = tracker.getTotalCount() == 1 && !tracker.hasFailedRequired() && !tracker.hasFailedOptional() && IndustrialSurvival.photographed;
        System.out.println("IFN_CLIENT_END pass=" + success + " total=" + tracker.getTotalCount());
        if (success) {
            try {
                java.nio.file.Files.writeString(server.getWorldPath(LevelResource.ROOT).resolve("ifn-passed.txt"),
                        "Passed " + tracker.getTotalCount() + " tests");
            } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        }
        finished = true;
    }

}
