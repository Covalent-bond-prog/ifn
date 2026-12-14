package com.covalent.ifn.block;

import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.implementations.DriveMenu;
import appeng.menu.locator.MenuLocators;
import com.covalent.ifn.Wrench;
import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.factory.FactoryPartBlock;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.phys.BlockHitResult;

public class FactoryDriveBlock extends AEBaseEntityBlock<FactoryDriveBlockEntity> {

    public FactoryDriveBlock() {
        super(Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FactoryPartBlock.FORMED);
    }

    @Override
    public appeng.api.orientation.IOrientationStrategy getOrientationStrategy() {
        return appeng.api.orientation.OrientationStrategies.full();
    }

    public void bindBlockEntity() {
        setBlockEntity(FactoryDriveBlockEntity.class, IfnBlockEntities.FACTORY_DRIVE.get(), null, null);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (Wrench.is(stack) || stack.getItem() instanceof appeng.api.implementations.items.IMemoryCard) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        return open(level, pos, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof FactoryDriveBlockEntity drive) {
            MenuOpener.open(DriveMenu.TYPE, serverPlayer, MenuLocators.forBlockEntity(drive));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private ItemInteractionResult open(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof FactoryDriveBlockEntity drive) {
            MenuOpener.open(DriveMenu.TYPE, serverPlayer, MenuLocators.forBlockEntity(drive));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            FactoryMultiblock.dissolveAround(level, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
