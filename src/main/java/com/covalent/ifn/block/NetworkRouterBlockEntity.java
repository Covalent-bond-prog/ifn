package com.covalent.ifn.block;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IManagedGridNode;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.covalent.ifn.net.AddressAuthority;
import com.covalent.ifn.net.LeaseTable;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.Set;

public class NetworkRouterBlockEntity extends AENetworkedBlockEntity implements AddressAuthority {
    private final LeaseTable table = new LeaseTable();
    private int subnetBase;
    private int prefix = 16;

    public NetworkRouterBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.NETWORK_ROUTER.get(), pos, state);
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

    @Override
    public LeaseTable leases() {
        return table;
    }

    @Override
    public int prefixLength() {
        return prefix;
    }

    @Override
    public int gatewayOf(int ip) {
        return subnet() | 1;
    }

    @Override
    public int capacity() {
        return getBlockState().getBlock() instanceof NetworkRouterBlock router ? router.capacity() : 8;
    }

    @Override
    public String authorityName() {
        return "router";
    }

    @Override
    public void release(long mac) {
        table.release(mac);
        setChanged();
    }

    public Integer ipOf(long mac) {
        return table.ipOf(mac);
    }

    public boolean isConflicted(int ip) {
        return table.isConflicted(ip);
    }

    @Override
    public int subnetRaw() {
        return subnetBase;
    }

    @Override
    public int subnet() {
        if (subnetBase == 0) {
            subnetBase = availableSubnet();
            if (subnetBase != 0) setChanged();
        }
        return subnetBase;
    }

    @Override
    public int nextFreeAddress() {
        int base=subnet();
        return base==0 ? 0 : table.nextFree(base, prefixLength());
    }

    public void setSubnet(int base, int bits) {
        if (base != 0) {
            var subnet = new com.covalent.ifn.net.Ipv4Subnet(base,bits);
            if (!subnet.host(base | 1) || !subnet.host(subnet.broadcast()-1) || subnet.overlaps(new com.covalent.ifn.net.Ipv4Subnet(127 << 24,8)))
                throw new IllegalArgumentException("该网段含特殊用途地址");
            var grid = getMainNode().getGrid();
            if (grid != null) for (var other : com.covalent.ifn.factory.ChannelGate.authorities(grid)) {
                int raw = other.subnetRaw();
                if (other != this && raw != 0 && com.covalent.ifn.net.DeviceAddress.sameSubnet(raw,base,Math.min(bits,other.prefixLength())))
                    throw new IllegalArgumentException("网段与已有地址分配器重叠");
            }
        }
        if ((subnetBase != base || prefix != bits) && table.size() != 0)
            throw new IllegalArgumentException("请先释放旧网段的租约");
        this.subnetBase = base;
        this.prefix = bits;
        setChanged();
    }

    public void clearLeases() {
        table.clear();
        setChanged();
    }

    public int leaseCount() {
        return table.size();
    }

    public Map<Long, Integer> leaseSnapshot() {
        return table.snapshot();
    }

    @Override
    public void retain(Set<Long> presentMacs) {
        int before = table.size();
        table.retain(presentMacs);
        if (table.size() != before) {
            setChanged();
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        table.save(tag);
        tag.putInt("subnet", subnetBase);
        tag.putInt("prefix", prefix);
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        table.load(tag);
        prefix = tag.contains("prefix") ? Math.clamp(tag.getInt("prefix"),1,30) : 16;
        subnetBase = tag.getInt("subnet") & (-1 << (32-prefix));
    }
}
