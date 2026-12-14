package com.covalent.ifn.mixin;

import appeng.items.tools.MemoryCardItem;
import com.covalent.ifn.pool.PoolConnectorBlock;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MemoryCardItem.class)
abstract class PoolMemoryCardMixin {
    @Inject(method = "clearCard(Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), remap = false)
    private static void ifn$clearConnector(ItemStack stack, CallbackInfo ci) {
        stack.remove(com.covalent.ifn.registry.IfnAttachments.CARD_MAC.get());
        PoolConnectorBlock.clearConnectorData(stack);
    }
}
