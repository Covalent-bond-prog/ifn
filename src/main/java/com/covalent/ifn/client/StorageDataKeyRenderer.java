package com.covalent.ifn.client;

import appeng.api.client.AEKeyRenderHandler;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.storage.StorageDataKey;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

public final class StorageDataKeyRenderer implements AEKeyRenderHandler<StorageDataKey> {

    @Override
    public void drawInGui(Minecraft minecraft, GuiGraphics graphics, int x, int y, StorageDataKey key) {
        graphics.renderItem(new ItemStack(IfnItems.FACTORY_DISK_1K.get()), x, y);
    }

    @Override
    public void drawOnBlockFace(PoseStack poseStack, MultiBufferSource buffers, StorageDataKey key,
                                float scale, int combinedLightIn, Level level) {
    }

    @Override
    public Component getDisplayName(StorageDataKey key) {
        return key.getDisplayName();
    }

    @Override
    public List<Component> getTooltip(StorageDataKey key) {
        return List.of(key.getDisplayName(), Component.translatable("ifn.key.storage_data.desc"));
    }
}
