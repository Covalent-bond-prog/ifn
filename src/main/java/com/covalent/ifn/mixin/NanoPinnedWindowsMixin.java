package com.covalent.ifn.mixin;

import com.covalent.ifn.client.NanoDevicePreview;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "mekanism.client.gui.GuiMekanism", remap = false)
public abstract class NanoPinnedWindowsMixin {
    @Inject(method = "initPinnedWindows", at = @At("HEAD"), cancellable = true, require = 0)
    private void ifn$skipPreviewWindows(CallbackInfo callback) {
        if (NanoDevicePreview.initializing()) callback.cancel();
    }
}
