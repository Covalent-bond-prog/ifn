package com.covalent.ifn.factory;

import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import appeng.api.storage.IStorageProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

public final class FactoryMultiblock {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("ifn-factory");
    private static final java.util.Map<BlockPos, String> LAST_PROBLEMS = new java.util.HashMap<>();

    public static final int REFRESH_INTERVAL = 20;

    public static void refresh(Level level, BlockPos panelPos) {
        if (!(level.getBlockEntity(panelPos) instanceof FactoryControllerPanelBlockEntity panel)) {
            return;
        }
        if (!panel.master() && !promoteIfAlone(level, panel)) {
            return;
        }

        var known = panel.lastFootprint();
        if (known != null && known.floorMin() != null && known.floorSide() <= FactoryFloorScan.MAX_SIDE) {
            var min = known.floorMin();
            for (int x = min.getX() >> 4; x <= (min.getX()+known.floorSide()-1) >> 4; x++)
                for (int z = min.getZ() >> 4; z <= (min.getZ()+known.floorSide()-1) >> 4; z++)
                    if (!level.hasChunk(x,z)) {
                        if (panel.formed()) {
                            panel.suspendFloor();
                            unform(level,known);
                        }
                        return;
                    }
        }
        FactoryPattern.Result result = FactoryPattern.validate(level, panelPos);
        if (result.formed()) {
            LAST_PROBLEMS.remove(panelPos);
            FactoryShape previous = panel.shape();
            if (previous == null || !previous.origin().equals(result.origin()) || previous.rotation() != result.rotation()) {
                if (previous != null) unform(level, previous);
                form(level, panel, result);
            } else {
                if (previous.floorSide() != result.floor().side() || !previous.floorMin().equals(result.floor().min())
                        || !previous.layout().equals(result.floor().layout())) {
                    previous = new FactoryShape(result.origin(), result.rotation(), result.floor().side(), result.floor().min(), result.floor().layout());
                    panel.markFormed(previous);
                    requestRouterUpdate(level, previous);
                }
                setFormed(level, previous, true);
            }
        } else if (panel.formed()) {
            FactoryShape shape = panel.shape();
            panel.clearFormed();
            LOG.info("[IFN] 集成工厂解体于 {}", panelPos.toShortString());
            unform(level, shape);
        } else {
            String joined = String.join(" | ", result.problems());
            String previous = LAST_PROBLEMS.put(panelPos, joined);
            if (!joined.equals(previous)) {
                LOG.info("[IFN] 集成工厂 {} 未成型：{}", panelPos.toShortString(), joined);
            }
        }
    }

    private static boolean promoteIfAlone(Level level, FactoryControllerPanelBlockEntity panel) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (level.isLoaded(panel.getBlockPos().relative(dir)) && level.getBlockEntity(panel.getBlockPos().relative(dir)) instanceof FactoryControllerPanelBlockEntity other
                    && other.master()) {
                return false;
            }
        }
        panel.setMaster(true);
        return true;
    }

    private static void form(Level level, FactoryControllerPanelBlockEntity panel, FactoryPattern.Result result) {
        var floor = result.floor();
        FactoryShape shape = new FactoryShape(result.origin(), result.rotation(), floor.side(), floor.min(), floor.layout());
        if (panel.machine() == null) {
            panel.adopt(UUID.randomUUID(), true);
        }
        panel.markFormed(shape);
        LOG.info("[IFN] 集成工厂成型于 {}（{}×{} 地板，朝向 {}）",
                result.origin().toShortString(), floor.side(), floor.side(), result.rotation());
        setFormed(level, shape, true);
        requestRouterUpdate(level, shape);
    }

    private static void unform(Level level, FactoryShape shape) {
        if (shape != null) {
            setFormed(level, shape, false);
            requestRouterUpdate(level, shape);
        }
    }

    public static void requestRouterUpdate(Level level, FactoryShape shape) {
        if (shape == null) {
            return;
        }
        for (BlockPos part : FactoryPattern.parts(shape.origin(), shape.rotation())) {
            if (level.isLoaded(part) && level.getBlockEntity(part) instanceof FactoryRouterBlockEntity router) {
                IStorageProvider.requestUpdate(router.getMainNode());
                return;
            }
        }
    }

    private static void setFormed(Level level, FactoryShape shape, boolean formed) {
        var parts = FactoryPattern.parts(shape.origin(), shape.rotation());
        Direction front = FactoryPattern.front(shape.rotation());
        for (int slot = 0; slot < parts.size(); slot++) {
            var part = parts.get(slot);
            if (!level.isLoaded(part)) continue;
            var state = level.getBlockState(part);
            if (!state.hasProperty(FactoryPartBlock.FORMED)) continue;
            var updated = state.setValue(FactoryPartBlock.FORMED, formed);
            if (state.hasProperty(FactoryCoverBlock.COVER_TILE)) {
                int tile = formed && slot >= 8 ? slot - 7 : 0;
                updated = updated.setValue(FactoryCoverBlock.COVER_TILE, tile);
                if (formed) updated = updated.setValue(BlockStateProperties.HORIZONTAL_FACING,
                        slot < 8 ? front.getOpposite() : front);
            }
            if (formed && state.hasProperty(FactoryPartBlock.SERVICE_FRONT)) {
                updated = updated.setValue(FactoryPartBlock.SERVICE_FRONT, front);
            }
            if (state.hasProperty(com.covalent.ifn.block.FactoryRouterBlock.RIGHT_PORT)) {
                updated = updated.setValue(com.covalent.ifn.block.FactoryRouterBlock.RIGHT_PORT, formed && slot == 3);
            }
            if (updated != state) level.setBlock(part, updated, Block.UPDATE_ALL);
        }
    }

    public static FactoryControllerPanelBlockEntity masterPanel(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof FactoryControllerPanelBlockEntity panel && panel.master()) return panel;
        return findPanelNear(level, pos);
    }

    public static void dissolveAround(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof FactoryControllerPanelBlockEntity panel && panel.formed()) {
            dissolve(level, panel);
            return;
        }
        var owner = findPanelNear(level, pos);
        if (owner != null) dissolve(level, owner);
    }

    private static void dissolve(Level level, FactoryControllerPanelBlockEntity panel) {
        if (!panel.formed()) {
            return;
        }
        FactoryShape shape = panel.shape();
        panel.clearFormed();
        unform(level, shape);
    }

    private static FactoryControllerPanelBlockEntity findPanelNear(Level level, BlockPos pos) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(3, 1, 3))) {
            if (level.isLoaded(p) && level.getBlockEntity(p) instanceof FactoryControllerPanelBlockEntity panel && panel.master() && panel.shape() != null
                    && FactoryPattern.parts(panel.shape().origin(), panel.shape().rotation()).contains(pos)) {
                return panel;
            }
        }
        return null;
    }

    private FactoryMultiblock() {
    }
}
