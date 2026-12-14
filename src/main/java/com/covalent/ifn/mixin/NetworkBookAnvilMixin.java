package com.covalent.ifn.mixin;

import com.covalent.ifn.item.ComputerNetworksItem;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AnvilMenu.class)
abstract class NetworkBookAnvilMixin {
    @Unique
    private ItemStack ifn$left() {
        return ((AnvilMenu) (Object) this).getSlot(0).getItem();
    }

    @Unique
    private static boolean ifn$damage(Holder<Enchantment> key) {
        return key.is(Enchantments.SHARPNESS) || key.is(Enchantments.SMITE) || key.is(Enchantments.BANE_OF_ARTHROPODS)
                || key.is(Enchantments.DENSITY) || key.is(Enchantments.BREACH);
    }

    @WrapOperation(method = "createResult", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/Enchantment;areCompatible(Lnet/minecraft/core/Holder;Lnet/minecraft/core/Holder;)Z"))
    private boolean ifn$compatible(Holder<Enchantment> a, Holder<Enchantment> b, Operation<Boolean> original) {
        return original.call(a, b) || (ifn$left().getItem() instanceof ComputerNetworksItem && ifn$damage(a) && ifn$damage(b));
    }

    @ModifyExpressionValue(method = "createResult", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getEnchantmentsForCrafting(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/enchantment/ItemEnchantments;"))
    private ItemEnchantments ifn$filterIncoming(ItemEnchantments incoming) {
        ItemStack left = ifn$left();
        if (!(left.getItem() instanceof ComputerNetworksItem)) return incoming;
        var filtered = new ItemEnchantments.Mutable(incoming);
        filtered.removeIf(key -> key.is(Enchantments.MENDING)
                || left.getEnchantments().getLevel(key) > key.value().getMaxLevel());
        return filtered.toImmutable();
    }
}
