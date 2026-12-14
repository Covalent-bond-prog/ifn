package com.covalent.ifn.client;

import appeng.api.ids.AEComponents;
import appeng.core.localization.GuiText;
import appeng.core.localization.Tooltips;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnAttachments;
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
        var lines = event.getToolTip();
        long mac = stack.getOrDefault(IfnAttachments.CARD_MAC.get(), 0L);
        if (mac != 0) {
            lines.add(Tooltips.of(Component.literal("MAC  " + DeviceAddress.macText(mac))));
        }
        if (!stack.is(appeng.core.definitions.AEItems.MEMORY_CARD.asItem())) return;
        var pos = PoolControllerBlockEntity.readConnectorPos(stack);
        if (pos == null && mac == 0) return;
        lines.remove(Tooltips.of(GuiText.Blank.text()));
        if (pos == null) return;
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!stack.has(AEComponents.EXPORTED_SETTINGS_SOURCE)) {
            lines.add(Tooltips.of(Component.translatable(tag.getInt("pool_connector_budget") > 16
                    ? "block.ifn.pool_connector_overload" : "block.ifn.pool_connector")));
        }
        int budget = tag.getInt("pool_connector_budget");
        if (budget > 0) lines.add(Tooltips.of(Component.translatable("tooltip.ifn.pool_card.capacity", budget)));
        lines.add(Tooltips.of(Component.translatable("tooltip.ifn.pool_card.position", pos.toShortString())));
        String dimension = tag.getString("pool_connector_dimension");
        if (!dimension.isEmpty()) lines.add(Tooltips.of(Component.translatable("tooltip.ifn.pool_card.dimension", dimension)));
    }

    private PoolCardTooltip() {}
}
