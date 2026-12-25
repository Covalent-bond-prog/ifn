package com.covalent.ifn.mixin;

import com.covalent.ifn.workshop.ServiceNode;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractFurnaceBlockEntity.class)
abstract class FurnaceCaptureMixin {
    @Unique private static String operation(RecipeHolder<?> recipe) {
        var type=recipe.value().getType();
        if (type==RecipeType.SMELTING) return "smelt";
        if (type==RecipeType.BLASTING) return "blast";
        if (type==RecipeType.SMOKING) return "smoke";
        return null;
    }
    @Unique private ItemStack ifn$input;
    @Unique private int ifn$before;
    @Inject(method="burn",at=@At("HEAD"))
    private static void ifn$beforeBurn(RegistryAccess reg, RecipeHolder<?> recipe, NonNullList<ItemStack> items,
            int limit, AbstractFurnaceBlockEntity furnace, CallbackInfoReturnable<Boolean> result) {
        if (recipe==null || operation(recipe)==null || !ServiceNode.watched(furnace)) return;
        var self=(FurnaceCaptureMixin)(Object)furnace;
        self.ifn$input=items.get(0).copyWithCount(1);
        self.ifn$before=items.get(2).getCount();
    }
    @Inject(method="burn",at=@At("RETURN"))
    private static void ifn$afterBurn(RegistryAccess reg, RecipeHolder<?> recipe, NonNullList<ItemStack> items,
            int limit, AbstractFurnaceBlockEntity furnace, CallbackInfoReturnable<Boolean> result) {
        var self=(FurnaceCaptureMixin)(Object)furnace;
        var input=self.ifn$input;
        self.ifn$input=null;
        int made=items.get(2).getCount()-self.ifn$before;
        if (input!=null && result.getReturnValueZ() && made>0)
            ServiceNode.capture(furnace,List.of(input),items.get(2).copyWithCount(made),operation(recipe),1);
    }
}
