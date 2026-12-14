package com.covalent.ifn.client;

import com.covalent.ifn.item.NetworkToolItem;
import com.covalent.ifn.net.CycleToolMode;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "ifn", value = Dist.CLIENT)
public final class NetworkToolScroll {
    @SubscribeEvent
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (client.screen != null || player == null || player.isSpectator() || !client.options.keyShift.isDown()
                || event.getScrollDeltaY() == 0 || !(player.getMainHandItem().getItem() instanceof NetworkToolItem)) return;
        event.setCanceled(true);
        PacketDistributor.sendToServer(new CycleToolMode(player.getInventory().selected, event.getScrollDeltaY() < 0));
    }
}
