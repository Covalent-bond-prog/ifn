package com.covalent.ifn.mixin;

import appeng.util.SettingsFrom;
import com.covalent.ifn.net.NetworkIdentity;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.core.component.DataComponentMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = appeng.parts.AEBasePart.class, remap = false)
abstract class PartMacSettingsMixin {
    @Inject(method = "exportSettings(Lappeng/util/SettingsFrom;Lnet/minecraft/core/component/DataComponentMap$Builder;)V", at = @At("RETURN"))
    private void ifn$saveIdentity(SettingsFrom mode, DataComponentMap.Builder builder, CallbackInfo ci) {
        var be = ((appeng.parts.AEBasePart)(Object)this).getBlockEntity();
        if (mode == SettingsFrom.MEMORY_CARD && be != null && be.getLevel() != null && !be.getLevel().isClientSide)
            builder.set(IfnAttachments.CARD_MAC.get(), NetworkIdentity.mac(NetworkIdentity.owner(be)));
    }
}
