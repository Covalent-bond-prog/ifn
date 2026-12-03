package com.covalent.ifn.client;

import com.covalent.ifn.factory.FactoryFloorScan;
import com.covalent.ifn.factory.FloorExpansion;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;

@EventBusSubscriber(modid = "ifn", value = Dist.CLIENT)
public final class FloorExpansionPreview {
    private static ClientLevel lastLevel;
    private static BlockPos lastPos;
    private static long lastTick;
    private static FactoryFloorScan.Result floor;
    private static FloorExpansion.Plan previous;
    private static boolean ready;

    @SubscribeEvent
    public static void outline(RenderHighlightEvent.Block event) {
        var player = Minecraft.getInstance().player;
        var level = Minecraft.getInstance().level;
        var hit = event.getTarget();
        if (player == null || level == null || player.isSpectator() || !player.isShiftKeyDown()
                || hit.getType() != HitResult.Type.BLOCK) return;
        var item = IfnBlocks.FACTORY_FLOOR.get().asItem();
        var hand = player.getMainHandItem().is(item) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (!player.getItemInHand(hand).is(item) || !level.getBlockState(hit.getBlockPos()).is(IfnBlocks.FACTORY_FLOOR.get())) return;
        if (lastLevel != level || !hit.getBlockPos().equals(lastPos) || lastTick != level.getGameTime()) {
            lastLevel = level;
            lastPos = hit.getBlockPos();
            lastTick = level.getGameTime();
            floor = FactoryFloorScan.scan(level, lastPos);
            previous = null;
        }
        var plan = FloorExpansion.plan(floor, hit);
        if (plan == null) return;
        if (!plan.equals(previous)) {
            ready = FloorExpansion.problem(level, player, hand, plan) == null;
            previous = plan;
        }
        var camera = event.getCamera().getPosition();
        var buffer = event.getMultiBufferSource().getBuffer(RenderType.lines());
        for (var cell : plan.cells()) {
            double x = cell.getX() - camera.x, y = cell.getY() - camera.y, z = cell.getZ() - camera.z;
            LevelRenderer.renderLineBox(event.getPoseStack(), buffer, x + .01, y + .01, z + .01,
                    x + .99, y + .99, z + .99, 1f, ready ? .58f : .12f, ready ? .16f : .22f, .9f);
        }
    }

    @SubscribeEvent
    public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) {
        lastLevel = null;
        previous = null;
    }

    private FloorExpansionPreview() {}
}
