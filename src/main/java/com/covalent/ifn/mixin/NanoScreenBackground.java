package com.covalent.ifn.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface NanoScreenBackground {
    @Invoker("renderBg")
    void ifn$background(GuiGraphics graphics, float partial, int mouseX, int mouseY);

    @Invoker("renderLabels")
    void ifn$labels(GuiGraphics graphics, int mouseX, int mouseY);
}
