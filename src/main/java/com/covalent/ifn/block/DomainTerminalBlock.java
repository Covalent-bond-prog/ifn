package com.covalent.ifn.block;

import appeng.api.orientation.*;
import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class DomainTerminalBlock extends AEBaseEntityBlock<DomainTerminalBlockEntity> {
    public DomainTerminalBlock() { super(BlockBehaviour.Properties.of().strength(3.5F,8F).sound(SoundType.METAL)); }
    @Override public IOrientationStrategy getOrientationStrategy() { return OrientationStrategies.horizontalFacing(); }
    public void bind() { setBlockEntity(DomainTerminalBlockEntity.class,IfnBlockEntities.DOMAIN_TERMINAL.get(),null,null); }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof appeng.api.implementations.items.IMemoryCard || com.covalent.ifn.Wrench.is(stack)) return super.useItemOn(stack,state,level,pos,player,hand,hit);
        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp
                && level.getBlockEntity(pos) instanceof DomainTerminalBlockEntity server) {
            if (!server.permits(player)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.ifn.domain.offline"), true);
            } else {
                var locator = appeng.menu.locator.MenuLocators.forBlockEntity(server);
                if (player.isShiftKeyDown()) appeng.menu.MenuOpener.open(appeng.menu.me.common.MEStorageMenu.TYPE, sp, locator);
                else appeng.menu.MenuOpener.open(com.covalent.ifn.menu.FactoryLoomShellMenu.TYPE, sp, locator);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
