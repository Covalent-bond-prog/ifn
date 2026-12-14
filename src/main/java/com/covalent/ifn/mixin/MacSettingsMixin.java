package com.covalent.ifn.mixin;

import appeng.util.SettingsFrom;
import com.covalent.ifn.net.NetworkIdentity;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.core.component.DataComponentMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = appeng.blockentity.AEBaseBlockEntity.class, remap = false)
abstract class MacSettingsMixin {
    @Inject(method = "exportSettings(Lappeng/util/SettingsFrom;Lnet/minecraft/core/component/DataComponentMap$Builder;Lnet/minecraft/world/entity/player/Player;)V", at = @At("RETURN"))
    private void ifn$saveIdentity(SettingsFrom mode, DataComponentMap.Builder builder, net.minecraft.world.entity.player.Player player, CallbackInfo ci) {
        var be = (net.minecraft.world.level.block.entity.BlockEntity)(Object)this;
        if (mode == SettingsFrom.MEMORY_CARD && be != null && be.getLevel() != null && !be.getLevel().isClientSide)
            builder.set(IfnAttachments.CARD_MAC.get(), NetworkIdentity.mac(NetworkIdentity.owner(be)));
    }
}
