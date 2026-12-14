package com.covalent.ifn.client;

import com.covalent.ifn.net.ConfirmMacBreak;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "ifn", value = Dist.CLIENT)
public final class MacBreakKeys {
    private static BlockPos sent;
    private static int refresh;

    @SubscribeEvent public static void start(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide && event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            update(event.getPos(), Screen.hasControlDown() && Screen.hasShiftDown());
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) { sent = null; return; }
        if (mc.hitResult instanceof BlockHitResult hit && mc.options.keyAttack.isDown() && mc.screen == null
                && Screen.hasControlDown() && Screen.hasShiftDown()) update(hit.getBlockPos(), true);
        else if (sent != null) update(sent, false);
    }

    private static void update(BlockPos pos, boolean held) {
        if (held && (!pos.equals(sent) || --refresh <= 0)) {
            PacketDistributor.sendToServer(new ConfirmMacBreak(pos, true));
            sent = pos;
            refresh = 5;
        } else if (!held && sent != null) {
            PacketDistributor.sendToServer(new ConfirmMacBreak(sent, false));
            sent = null;
        }
    }
}
