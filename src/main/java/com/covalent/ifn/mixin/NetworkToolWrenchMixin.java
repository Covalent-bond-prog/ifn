package com.covalent.ifn.mixin;

import com.covalent.ifn.Wrench;
import com.covalent.ifn.item.NetworkToolItem;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
abstract class NetworkToolWrenchMixin {
    @ModifyReturnValue(method = "is(Lnet/minecraft/tags/TagKey;)Z", at = @At("RETURN"))
    private boolean ifn$wrenchMode(boolean matches, TagKey<Item> tag) {
        if (tag != Wrench.TAG) return matches;
        var stack = (ItemStack) (Object) this;
        if (!(stack.getItem() instanceof NetworkToolItem)) return matches;
        return NetworkToolItem.mode(stack) == NetworkToolItem.Mode.WRENCH;
    }
}
