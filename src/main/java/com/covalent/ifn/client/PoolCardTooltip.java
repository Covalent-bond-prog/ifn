package com.covalent.ifn.client;

import appeng.api.ids.AEComponents;
import appeng.core.localization.GuiText;
import appeng.core.localization.Tooltips;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid = "ifn", value = Dist.CLIENT)
public final class PoolCardTooltip {
    @SubscribeEvent
    public static void describe(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        if (!appeng.core.definitions.AEItems.MEMORY_CARD.is(stack)) return;
        Long mac = stack.get(com.covalent.ifn.registry.IfnAttachments.CARD_MAC.get());
        if (mac != null) event.getToolTip().add(Tooltips.of(Component.literal("MAC " + com.covalent.ifn.net.DeviceAddress.macText(mac))));
        var pos = PoolControllerBlockEntity.readConnectorPos(stack);
        if (pos == null) return;
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var lines = event.getToolTip();
        if (!stack.has(AEComponents.EXPORTED_SETTINGS_SOURCE)) {
            lines.remove(Tooltips.of(GuiText.Blank.text()));
            lines.add(Tooltips.of(Component.translatable(tag.getInt("pool_connector_budget") > 16
                    ? "block.ifn.pool_connector_overload" : "block.ifn.pool_connector")));
        }
        lines.add(Tooltips.of(Component.translatable("tooltip.ifn.pool_card.position", pos.toShortString())));
        String dimension = tag.getString("pool_connector_dimension");
        if (!dimension.isEmpty()) lines.add(Tooltips.of(Component.translatable("tooltip.ifn.pool_card.dimension", dimension)));
    }

    private PoolCardTooltip() {}
}
