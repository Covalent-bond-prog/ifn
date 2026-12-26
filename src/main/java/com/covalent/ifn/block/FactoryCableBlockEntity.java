package com.covalent.ifn.block;

import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import appeng.block.networking.CableBusBlock;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.covalent.ifn.factory.IFactoryChannelSource;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.registry.IfnBlockEntities;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.Set;

public class FactoryCableBlockEntity extends AENetworkedBlockEntity {

    private static final int FACTORY_BUDGET = 1024;
    private boolean primarySource = false;
    private int allowance = FACTORY_BUDGET;

    public FactoryCableBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.FACTORY_CABLE.get(), pos, state);
        this.getMainNode()
                .setIdlePowerUsage(0.0);
        this.getMainNode().addService(IFactoryChannelSource.class, new CableChannelSource());
    }

    private final class CableChannelSource implements IFactoryChannelSource {
        @Override
        public int channelBudget() {
            return allowance;
        }

        @Override
        public java.util.List<appeng.api.networking.IGridNode> admittedNodes() {
            var pos = controllerPos();
            if (level == null || pos == null || !level.isLoaded(pos)
                    || !(level.getBlockEntity(pos) instanceof FactoryControllerPanelBlockEntity panel)) return java.util.List.of();
            var bus = panel.bus();
            var grid = getMainNode().getGrid();
            var result = new java.util.ArrayList<appeng.api.networking.IGridNode>();
            if (grid != null && bus != null && bus.channelsUsed() <= bus.channelLimit()) {
                for (var node : grid.getNodes()) {
                    var device = com.covalent.ifn.factory.ChannelGate.blockEntityOf(node.getOwner());
                    if (node.hasFlag(appeng.api.networking.GridFlags.REQUIRE_CHANNEL) && device != null
                            && bus.memberAt(device.getBlockPos()) != null) result.add(node);
                }
            }
            return result;
        }
        @Override
        public boolean sourceActive() {
            BlockPos pos = controllerPos();
            return primarySource && level != null && pos != null
                    && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof FactoryControllerPanelBlockEntity panel
                    && panel.formed() && com.covalent.ifn.factory.FactoryBus.inside(worldPosition, panel.shape());
        }
    }

    public void setPrimarySource(boolean primary, int limit) {
        if (this.primarySource == primary && allowance == limit) return;
        allowance = limit;
        this.primarySource = primary;
        this.setChanged();
        if (this.getMainNode().getNode() != null
                && this.getMainNode().getNode().getGrid() != null) {
            this.getMainNode().getNode().getGrid().getPathingService().repath();
        }
    }

    public boolean isPrimarySource() {
        return this.primarySource;
    }

    public void setControllerPos(net.minecraft.core.BlockPos pos) {
        if (java.util.Objects.equals(pos, controllerPos())) return;
        this.setData(IfnAttachments.FACTORY_CONTROLLER.get(),
                pos == null ? BlockPos.ZERO : pos);
        this.setChanged();
    }

    public net.minecraft.core.BlockPos controllerPos() {
        BlockPos pos = this.getData(IfnAttachments.FACTORY_CONTROLLER.get());
        return pos == null || pos.equals(BlockPos.ZERO) ? null : pos;
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        if (this.getLevel() == null) {
            return AECableType.COVERED;
        }
        BlockState neighbor = this.getLevel().getBlockState(this.getBlockPos().relative(dir));
        return isForbiddenNeighbor(neighbor) ? AECableType.NONE : AECableType.COVERED;
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        Set<Direction> sides = EnumSet.noneOf(Direction.class);
        if (this.getLevel() == null) {
            return sides;
        }
        for (Direction direction : Direction.values()) {
            BlockState neighbor = this.getLevel().getBlockState(this.getBlockPos().relative(direction));
            if (!isForbiddenNeighbor(neighbor)) {
                sides.add(direction);
            }
        }
        return sides;
    }

    @Override
    public void onReady() {
        refreshExposure();
        super.onReady();
    }

    public void refreshExposure() {
        if (this.getLevel() != null) {
            this.getMainNode().setExposedOnSides(this.getGridConnectableSides(this.getOrientation()));
        }
    }

    public static boolean isForbiddenNeighbor(BlockState state) {
        return !(state.getBlock() instanceof FactoryCableBlock) && com.covalent.ifn.api.network.NetworkRegistry.registered(state.getBlock())
                || state.getBlock() instanceof CableBusBlock
                || state.getBlock() instanceof FactoryRouterBlock
                || state.getBlock() instanceof NetworkRouterBlock
                || state.getBlock() instanceof NetworkSwitchBlock
                || state.getBlock() instanceof RootControllerUnitBlock
                || state.getBlock() == IfnBlocks.NETWORK_DNS.get()
                || state.getBlock() == IfnBlocks.NETWORK_DHCP.get();
    }
}
