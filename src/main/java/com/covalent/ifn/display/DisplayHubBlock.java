package com.covalent.ifn.display;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

public final class DisplayHubBlock extends AEBaseEntityBlock<DisplayHub> {
    public DisplayHubBlock() { super(Properties.of().strength(4, 12).sound(SoundType.METAL)); }
    @Override public IOrientationStrategy getOrientationStrategy() { return OrientationStrategies.horizontalFacing(); }
    public void bind() {
        setBlockEntity(DisplayHub.class, IfnBlockEntities.DISPLAY_HUB.get(), null, (level, pos, state, hub) -> hub.tick());
    }

    public static boolean acceptsCable(BlockState state, Direction side) {
        return !(state.getBlock() instanceof DisplayHubBlock)
                || side == state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
    }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DisplayHub hub) hub.invalidateLayout();
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DisplayHub hub) {
            if (!player.isShiftKeyDown() && player.mayBuild() && !player.isSpectator()) hub.select(3 - hub.input());
            String status = hub.panels() == 0 ? "unbound" : !hub.rectangular() ? "incomplete" :
                    hub.online() ? "online" : "offline";
            player.displayClientMessage(Component.translatable("gui.ifn.display.status", hub.input(), hub.width(),
                    hub.height(), hub.granted(), hub.factoryChannels(), Component.translatable("gui.ifn.display." + status)), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
