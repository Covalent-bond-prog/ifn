package com.covalent.ifn.pool;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class PoolControllerBlock extends AEBaseEntityBlock<PoolControllerBlockEntity> {

    public PoolControllerBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL));
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
                                               BlockPos pos, Player player, InteractionHand hand,
                                               BlockHitResult hit) {
        if (stack.getItem() instanceof appeng.api.implementations.items.IMemoryCard)
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (level.getBlockEntity(pos) instanceof PoolControllerBlockEntity be) {
            if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                appeng.menu.MenuOpener.open(
                        com.covalent.ifn.registry.IfnMenus.POOL_CONTROLLER.get(), sp,
                        appeng.menu.locator.MenuLocators.forBlockEntity(be));
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
