package com.covalent.ifn.block;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import com.covalent.ifn.Wrench;
import com.covalent.ifn.menu.DhcpMenu;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class DhcpBlock extends AEBaseEntityBlock<DhcpBlockEntity> {

    public static final BlockEntityTicker<DhcpBlockEntity> TICKER =
            (level, pos, state, be) -> be.serverTick(level, pos);

    public DhcpBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL));
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    public void bindBlockEntity() {
        setBlockEntity(DhcpBlockEntity.class, IfnBlockEntities.NETWORK_DHCP.get(), null, TICKER);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (Wrench.is(stack) || stack.getItem() instanceof appeng.api.implementations.items.IMemoryCard) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof DhcpBlockEntity dhcp) {
            MenuOpener.open(DhcpMenu.TYPE, serverPlayer, MenuLocators.forBlockEntity(dhcp));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
