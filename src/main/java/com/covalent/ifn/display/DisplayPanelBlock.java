package com.covalent.ifn.display;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

public final class DisplayPanelBlock extends AEBaseEntityBlock<DisplayPanel> {
    public DisplayPanelBlock() { super(Properties.of().strength(4, 12).sound(SoundType.METAL)); }
    @Override public IOrientationStrategy getOrientationStrategy() { return OrientationStrategies.horizontalFacing(); }
    public void bind() { setBlockEntity(DisplayPanel.class, IfnBlockEntities.DISPLAY_PANEL.get(), null, null); }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DisplayPanel panel) panel.invalidateLayout();
    }
}
