package com.covalent.ifn.block;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IManagedGridNode;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.covalent.ifn.factory.IFactoryDevice;
import com.covalent.ifn.net.DhcpConfig;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class DhcpBlockEntity extends AENetworkedBlockEntity implements IFactoryDevice {
    private final DhcpService dhcp = new DhcpService(this);

    public DhcpService dhcp() { return dhcp; }

    public DhcpBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.NETWORK_DHCP.get(), pos, state);
    }

    @Override
    public String factoryDeviceName() {
        return this.getBlockState().getBlock().getName().getString();
    }

    @Override
    public boolean needsFactoryAddress() {
        return true;
    }

    @Override
    protected IManagedGridNode createMainNode() {
        return super.createMainNode().setFlags(GridFlags.REQUIRE_CHANNEL);
    }

    @Override
    public appeng.api.networking.IGridNode getGridNode(net.minecraft.core.Direction dir) {
        return getMainNode().getNode();
    }

    @Override
    public java.util.Set<net.minecraft.core.Direction> getGridConnectableSides(
            appeng.api.orientation.BlockOrientation orientation) {
        return java.util.EnumSet.allOf(net.minecraft.core.Direction.class);
    }

    @Override
    public void onReady() {
        super.onReady();
        onGridConnectableSidesChanged();
    }

    public DhcpConfig config() { return dhcp.config(); }
    public int leaseCount() { return dhcp.leaseCount(); }
    public int leaseCapacity() { return dhcp.leaseCapacity(); }
    public String subnetText() { return dhcp.subnetText(); }
    public boolean isFactoryModule() { return dhcp.isFactoryModule(); }
    public boolean blocksManual(int ip, long mac) { return dhcp.blocksManual(ip, mac); }
    public String applyConfig(DhcpConfig config) { return dhcp.applyConfig(config); }
    public boolean requestAddress(BlockEntity device) { return dhcp.requestAddress(device); }
    public int mobileLease(long mac) { return dhcp.mobileLease(mac); }
    public boolean reserves(long mac) { return dhcp.reserves(mac); }

    public static boolean networkBlocksManual(IGrid grid, int ip, long mac) {
        return DhcpService.networkBlocksManual(grid, ip, mac);
    }

    public Map<BlockPos, Integer> factoryLeases(List<BlockEntity> devices) {
        return dhcp.factoryLeases(devices);
    }

    public boolean requestFactoryAddress(BlockEntity device, com.covalent.ifn.factory.FactoryBus bus) {
        return dhcp.requestFactoryAddress(device, bus);
    }

    public void serverTick(Level level, BlockPos pos) {
        dhcp.tick();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        dhcp.updateReservationIndex();
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        dhcp.save(tag);
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        dhcp.load(tag);
    }
}
