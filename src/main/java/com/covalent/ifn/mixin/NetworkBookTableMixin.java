package com.covalent.ifn.mixin;

import com.covalent.ifn.item.ComputerNetworksItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EnchantmentMenu.class)
abstract class NetworkBookTableMixin {
    @WrapOperation(method = "slotsChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isEnchantable()Z"))
    private boolean ifn$allowFirstEdition(ItemStack stack, Operation<Boolean> original) {
        return original.call(stack) || ComputerNetworksItem.isFirstEdition(stack);
    }
}
