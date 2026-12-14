package com.covalent.ifn.mixin;

import appeng.api.networking.pathing.ControllerState;
import appeng.blockentity.networking.ControllerBlockEntity;
import appeng.me.pathfinding.ControllerValidator;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import java.util.Collection;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ControllerValidator.class, priority = 900)
abstract class OverloadControllerMixin {
    @Inject(method = "calculateState", at = @At("RETURN"), cancellable = true)
    private static void ifn$overloadAssembly(Collection<ControllerBlockEntity> parts,
            CallbackInfoReturnable<ControllerState> result) {
        if (result.getReturnValue() != ControllerState.CONTROLLER_ONLINE) return;
        boolean rootPresent = false;
        for (var part : parts) {
            if (part instanceof RootControllerUnitBlockEntity root) {
                if (!root.hasController()) return;
                rootPresent = true;
            } else {
                var id = BuiltInRegistries.BLOCK.getKey(part.getBlockState().getBlock());
                if (!id.getNamespace().equals("ae2lt") || !id.getPath().endsWith("overloaded_controller")) return;
            }
        }
        if (rootPresent) result.setReturnValue(ControllerState.CONTROLLER_ONLINE);
    }
}
