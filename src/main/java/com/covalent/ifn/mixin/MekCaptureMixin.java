package com.covalent.ifn.mixin;

import com.covalent.ifn.workshop.RecipeSource;
import com.covalent.ifn.workshop.ServiceNode;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="mekanism.api.recipes.cache.OneInputCachedRecipe",remap=false)
abstract class MekCaptureMixin implements RecipeSource {
    @Shadow private Object input;
    @Shadow private Object output;
    @Unique private BlockEntity ifn$device;
    @Unique private String ifn$operation;
    public void ifn$bind(BlockEntity device,String operation) {
        ifn$device=device;
        ifn$operation=operation;
    }
    @Inject(method="finishProcessing",at=@At(value="INVOKE",target="Lmekanism/api/recipes/outputs/IOutputHandler;handleOutput(Ljava/lang/Object;I)V",shift=At.Shift.AFTER),require=0)
    private void ifn$finished(int runs,CallbackInfo ci) {
        if (ifn$device!=null && ServiceNode.watched(ifn$device) && input instanceof ItemStack in &&
                !in.isEmpty() && output instanceof ItemStack out)
            ServiceNode.capture(ifn$device,List.of(in),out,ifn$operation,runs);
    }
}
