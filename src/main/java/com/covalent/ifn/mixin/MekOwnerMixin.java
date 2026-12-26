package com.covalent.ifn.mixin;

import com.covalent.ifn.workshop.RecipeSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets={"mekanism.common.tile.prefab.TileEntityElectricMachine",
        "mekanism.common.tile.factory.TileEntityItemStackToItemStackFactory"},remap=false)
abstract class MekOwnerMixin implements com.covalent.ifn.api.workshop.IndustrialDevice {
    @Inject(method="createNewCachedRecipe(Lmekanism/api/recipes/ItemStackToItemStackRecipe;I)Lmekanism/api/recipes/cache/CachedRecipe;",
            at=@At("RETURN"),require=0)
    private void ifn$bindRecipe(@Coerce Object recipe,int index,CallbackInfoReturnable<Object> ci) {
        if (recipe instanceof Recipe<?> r && ci.getReturnValue() instanceof RecipeSource source) {
            var id=BuiltInRegistries.RECIPE_TYPE.getKey(r.getType());
            if (id!=null) source.ifn$bind((BlockEntity)(Object)this,id.toString());
        }
    }
}
