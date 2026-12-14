package com.covalent.ifn.mixin;

import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BlockEntity.class)
abstract class MacPlacementMixin {
    @ModifyVariable(method = "applyComponentsFromItemStack", at = @At("HEAD"), argsOnly = true)
    private ItemStack ifn$restoreMac(ItemStack original) {
        var mac = original.get(IfnAttachments.CARD_MAC.get());
        if (mac == null) return original;
        var be = (BlockEntity)(Object)this;
        if (be.getLevel() != null && !be.getLevel().isClientSide) {
            be.setData(IfnAttachments.PHYSICAL_MAC, mac);
            if (be instanceof com.covalent.ifn.block.RootControllerUnitBlockEntity root) {
                var old = root.getData(IfnAttachments.DEVICE_ADDRESS);
                root.release(old.mac());
                int gateway = root.gatewayOf(root.subnet());
                root.setData(IfnAttachments.DEVICE_ADDRESS, new com.covalent.ifn.net.DeviceAddress(gateway, root.prefixLength(), gateway, mac));
                root.leases().lease(mac, gateway, 0);
            }
            be.setChanged();
        }
        var stack = original.copy();
        stack.remove(IfnAttachments.CARD_MAC.get());
        return stack;
    }
}
