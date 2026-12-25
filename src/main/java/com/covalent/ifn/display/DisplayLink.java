package com.covalent.ifn.display;

import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.workshop.WorkshopController;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.WeakHashMap;

public final class DisplayLink {
    private static final WeakHashMap<BlockEntity, BlockPos> LINKS = new WeakHashMap<>();
    private DisplayLink() {}

    public static void bind(BlockEntity source, BlockPos controller) {
        if (source instanceof DisplayHub || source instanceof Projector) LINKS.put(source, controller.immutable());
    }

    public static WorkshopController controller(BlockEntity source) {
        var level = source.getLevel();
        if (source.isRemoved() || level == null || level.isClientSide) return null;
        var pos = LINKS.get(source);
        if (pos == null || !level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof WorkshopController c)
                || !(c.kind().simulated() || c.kind()==com.covalent.ifn.workshop.WorkshopBlock.Kind.EQUIPMENT)) return null;
        var panel = c.panel();
        if (panel == null || !panel.rackPower()) return null;
        var room = panel.shape().layout().at(pos);
        return room != null && room.contains(source.getBlockPos()) ? c : null;
    }

    public static FactoryControllerPanelBlockEntity factory(BlockEntity source) {
        var c = controller(source);
        return c == null ? null : c.panel();
    }
}
