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

public final class DnsServerBlock extends AEBaseEntityBlock<DnsServerBlockEntity> {
    public DnsServerBlock() { super(BlockBehaviour.Properties.of().strength(3.5F,8F).sound(SoundType.METAL)); }
    @Override public IOrientationStrategy getOrientationStrategy() { return OrientationStrategies.horizontalFacing(); }
    public void bind() { setBlockEntity(DnsServerBlockEntity.class,IfnBlockEntities.NETWORK_DNS.get(),null,null); }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof appeng.api.implementations.items.IMemoryCard || com.covalent.ifn.Wrench.is(stack)) return super.useItemOn(stack,state,level,pos,player,hand,hit);
        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp
                && level.getBlockEntity(pos) instanceof DnsServerBlockEntity server) {
            appeng.menu.MenuOpener.open(com.covalent.ifn.menu.DnsMenu.TYPE, sp, appeng.menu.locator.MenuLocators.forBlockEntity(server));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
