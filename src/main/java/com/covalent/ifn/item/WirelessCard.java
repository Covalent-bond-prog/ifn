package com.covalent.ifn.item;

import com.covalent.ifn.net.NetInfoBuilder;
import com.covalent.ifn.net.WirelessLinks;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.registry.IfnItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = "ifn")
public final class WirelessCard extends Item {
    public WirelessCard() { super(new Properties()); }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        var player = ctx.getPlayer();
        var level = ctx.getLevel();
        var be = level.getBlockEntity(ctx.getClickedPos());
        if (player == null || !player.mayBuild() || be == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        var node = NetInfoBuilder.nodeOf(be, NetInfoBuilder.selectedPart(be,ctx.getClickLocation()));
        if (node == null || !WirelessLinks.receiver(node)) {
            player.displayClientMessage(Component.translatable("message.ifn.wifi.invalid"),true);
        } else if (be.getData(IfnAttachments.WIRELESS)) {
            player.displayClientMessage(Component.translatable("message.ifn.wifi.exists"),true);
        } else {
            be.setData(IfnAttachments.WIRELESS, true);
            be.setChanged();
            WirelessLinks.track(node);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            player.displayClientMessage(Component.translatable("message.ifn.wifi.installed"),true);
        }
        return InteractionResult.CONSUME;
    }

    @SubscribeEvent
    public static void remove(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        if (!event.getItemStack().isEmpty() || !player.isShiftKeyDown() || !player.mayBuild() || player.isSpectator()) return;
        var be = event.getLevel().getBlockEntity(event.getPos());
        if (be == null || !be.hasData(IfnAttachments.WIRELESS) || !be.getData(IfnAttachments.WIRELESS)) return;
        if (!event.getLevel().isClientSide) {
            be.removeData(IfnAttachments.WIRELESS);
            be.setChanged();
            WirelessLinks.disconnect(be);
            if (!player.getAbilities().instabuild) player.getInventory().placeItemBackInInventory(new ItemStack(IfnItems.WIRELESS_CARD.get()));
            player.displayClientMessage(Component.translatable("message.ifn.wifi.removed"),true);
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
}
