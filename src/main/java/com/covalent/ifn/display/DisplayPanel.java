package com.covalent.ifn.display;

import appeng.api.orientation.BlockOrientation;
import appeng.blockentity.AEBaseBlockEntity;
import com.covalent.ifn.registry.IfnBlockEntities;
import java.lang.ref.WeakReference;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class DisplayPanel extends AEBaseBlockEntity {
    private WeakReference<DisplayHub> owner;

    public DisplayPanel(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.DISPLAY_PANEL.get(), pos, state);
    }

    void attach(DisplayHub hub) {
        if (owner != null && owner.get() == hub) return;
        invalidateLayout();
        owner = new WeakReference<>(hub);
    }

    void invalidateLayout() {
        var hub = owner == null ? null : owner.get();
        if (hub != null && !hub.isRemoved()) hub.invalidateLayout();
    }

    @Override protected void onOrientationChanged(BlockOrientation orientation) {
        super.onOrientationChanged(orientation);
        invalidateLayout();
    }
    @Override public void setRemoved() {
        invalidateLayout();
        super.setRemoved();
    }
    @Override public void onChunkUnloaded() {
        invalidateLayout();
        super.onChunkUnloaded();
    }
}
