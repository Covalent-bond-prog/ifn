package com.covalent.ifn.mixin;

import com.covalent.ifn.Wrench;
import com.covalent.ifn.net.NetworkIdentity;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;

@Mixin(Block.class)
abstract class MacDropMixin {
    @Inject(method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;", at = @At("RETURN"))
    private static void ifn$dropMac(BlockState state, ServerLevel level, BlockPos pos, BlockEntity be, Entity entity,
                                     ItemStack tool, CallbackInfoReturnable<List<ItemStack>> result) {
        if (be == null) return;
        if (be.hasData(IfnAttachments.WIRELESS) && be.getData(IfnAttachments.WIRELESS)) {
            result.getReturnValue().add(new ItemStack(com.covalent.ifn.registry.IfnItems.WIRELESS_CARD.get()));
        }
        if (!Wrench.is(tool)) return;
        long mac = NetworkIdentity.existing(be);
        if (mac == 0) return;
        for (var stack : result.getReturnValue()) {
            if (stack.is(state.getBlock().asItem()) && stack.getCount() == 1) {
                stack.set(IfnAttachments.CARD_MAC.get(), mac);
                break;
            }
        }
    }
}
