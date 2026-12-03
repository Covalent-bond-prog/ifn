package com.covalent.ifn.mixin;

import appeng.block.networking.ControllerBlock;
import com.covalent.ifn.block.RootControllerUnitBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ControllerBlock.class)
public abstract class ControllerBlockMixin {

    @Inject(method = "isController", at = @At("HEAD"), cancellable = true)
    private static void ifn$includeRootUnit(LevelAccessor level, int x, int y, int z,
                                             CallbackInfoReturnable<Boolean> cir) {
        if (level.getBlockState(new BlockPos(x, y, z)).getBlock() instanceof RootControllerUnitBlock) {
            cir.setReturnValue(true);
        }
    }
}
