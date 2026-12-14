package com.covalent.ifn.block;

import appeng.block.networking.ControllerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

public class RootControllerUnitBlock extends ControllerBlock {

    private final boolean overloaded;

    public RootControllerUnitBlock() { this(false); }

    public RootControllerUnitBlock(boolean overloaded) {
        this.overloaded = overloaded;
    }

    public boolean overloaded() { return overloaded; }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer viewer && level.getBlockEntity(pos) instanceof RootControllerUnitBlockEntity root) {
            if (overloaded) {
                if (!root.globalActive()) {
                    viewer.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.ifn.wifi.controller"), true);
                    return InteractionResult.CONSUME;
                }
                var locator = appeng.menu.locator.MenuLocators.forBlockEntity(root);
                if (player.isShiftKeyDown()) appeng.menu.MenuOpener.open(com.covalent.ifn.menu.DnsMenu.TYPE, viewer, locator);
                else appeng.menu.MenuOpener.open(com.covalent.ifn.menu.DhcpMenu.TYPE, viewer, locator);
                return InteractionResult.CONSUME;
            }
            root.checkNetworkAdvancements(viewer);
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RootControllerUnitBlockEntity(pos, state);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void attachBlockEntity(BlockEntityType<?> type) {
        setBlockEntity((Class) RootControllerUnitBlockEntity.class, (BlockEntityType) type, null, null);
    }
}
