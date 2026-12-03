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

public class NetworkSwitchBlockEntity extends AENetworkedBlockEntity implements AddressAuthority {
    private final LeaseTable table = new LeaseTable();
    private int subnetBase;

    public NetworkSwitchBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.NETWORK_SWITCH.get(), pos, state);
    }

    @Override
    protected IManagedGridNode createMainNode() {
        return super.createMainNode().setFlags(GridFlags.REQUIRE_CHANNEL);
    }

    @Override
    public LeaseTable leases() {
        return table;
    }

    @Override
    public int prefixLength() {
        return 16;
    }

    @Override
    public int gatewayOf(int ip) {
        return (ip & 0xFFFF_0000) | 1;
    }

    @Override
    public int capacity() {
        return NetworkSwitchBlock.UPLINK_CAPACITY;
    }

    @Override
    public String authorityName() {
        return "switch";
    }

    @Override
    public void release(long mac) {
        table.release(mac);
        setChanged();
    }

    @Override
    public int subnetRaw() {
        return subnetBase;
    }

    @Override
    public int subnet() {
        if (subnetBase == 0) {
            subnetBase = pickSubnet();
            setChanged();
        }
        return subnetBase;
    }

    private int pickSubnet() {
        java.util.Set<Integer> used = new java.util.HashSet<>();
        var grid = getMainNode().getGrid();
        if (grid != null) {
            for (AddressAuthority authority : com.covalent.ifn.factory.ChannelGate.authorities(grid)) {
                int raw = authority.subnetRaw();
                if (authority != this && raw != 0) {
                    used.add(raw);
                }
            }
        }
        int candidate = (10 << 24) | (1 << 16);
        while (used.contains(candidate)) {
            candidate += 1 << 16;
        }
        return candidate;
    }

    @Override
    public int nextFreeAddress() {
        return table.nextFree(subnet());
    }

    @Override
    public void retain(Set<Long> presentMacs) {
        int before = table.size();
        table.retain(presentMacs);
        if (table.size() != before) {
            setChanged();
        }
    }

    public Integer ipOf(long mac) {
        return table.ipOf(mac);
    }

    public boolean isConflicted(int ip) {
        return table.isConflicted(ip);
    }

    public int leaseCount() {
        return table.size();
    }

    public Map<Long, Integer> leaseSnapshot() {
        return table.snapshot();
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        table.save(tag);
        tag.putInt("subnet", subnetBase);
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        table.load(tag);
        subnetBase = tag.getInt("subnet");
    }
}
