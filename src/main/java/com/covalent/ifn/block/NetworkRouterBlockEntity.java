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
import java.util.List;
import java.util.EnumSet;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.orientation.BlockOrientation;
import appeng.api.orientation.RelativeSide;
import appeng.me.energy.IEnergyOverlayGridConnection;
import appeng.me.service.EnergyService;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import com.covalent.ifn.factory.IFactoryChannelSource;
import com.covalent.ifn.net.NetworkTopology;
import com.covalent.ifn.net.WirelessLinks;
import com.covalent.ifn.registry.IfnItems;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class NetworkRouterBlockEntity extends AENetworkedBlockEntity implements AddressAuthority, IUpgradeableObject {
    private final IManagedGridNode local;
    private final IUpgradeInventory upgrades;
    private final DhcpService dhcp = new DhcpService(this);
    private boolean bridge;
    private int frequency;
    private long forwardedAt = Long.MIN_VALUE;
    private long sender;
    private int sourceIp;
    private int upstreamIp;
    private int downstreamChannels;
    private final LeaseTable table = new LeaseTable();
    private int subnetBase;
    private int prefix = 16;

    public NetworkRouterBlockEntity(BlockPos pos, BlockState state) {
        this(IfnBlockEntities.NETWORK_ROUTER.get(), pos, state);
    }

    protected NetworkRouterBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        upgrades = appeng.api.upgrades.UpgradeInventories.forMachine(state.getBlock(), wireless() ? 4 : 0, this::updatePower);
        getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL)
                .addService(IEnergyOverlayGridConnection.class, () -> energy(lan()))
                .addService(appeng.api.storage.IStorageProvider.class, new com.covalent.ifn.net.RoutedStorage(this));
        local = super.createMainNode().setTagName("network_lan").setInWorldNode(true)
                .setVisualRepresentation(state.getBlock()).setIdlePowerUsage(0).setFlags(GridFlags.DENSE_CAPACITY)
                .addService(IEnergyOverlayGridConnection.class, () -> energy(wan()))
                .addService(IFactoryChannelSource.class, new IFactoryChannelSource() {
                    public int channelBudget() { return capacity(); }
                    public boolean sourceActive() { return lan() != null && lan() != wan() && NetworkTopology.parent(lan()) == NetworkRouterBlockEntity.this; }
                    public List<IGridNode> admittedNodes() {
                        return NetworkTopology.admitted(NetworkRouterBlockEntity.this);
                    }
                });
        expose(getOrientation());
    }

    private static List<EnergyService> energy(IGrid grid) {
        return grid == null ? List.of() : List.of((EnergyService) grid.getEnergyService());
    }

    public IGrid lan() { return local == null ? null : local.getGrid(); }
    public IGrid wan() { return getMainNode().getGrid(); }
    public IGridNode localNode() { return local.getNode(); }
    public DhcpService dhcp() { return dhcp; }
    public boolean switching() { return this instanceof NetworkSwitchBlockEntity; }
    public boolean routing() { return !switching() && !bridge; }
    public boolean wireless() { return getBlockState().getBlock() instanceof NetworkRouterBlock router && router.wireless(); }
    public boolean overloaded() { return wireless() && ((NetworkRouterBlock)getBlockState().getBlock()).overloaded(); }
    public int frequency() { return frequency; }
    public int radius() { return overloaded() ? Integer.MAX_VALUE : 32 + 5 * upgrades.getInstalledUpgrades(IfnItems.RANGE_CARD.get()); }
    public boolean lightning() { return wireless() && com.covalent.ifn.registry.IfnBlocks.LIGHTNING && upgrades.isInstalled(IfnItems.LIGHTNING_CARD.get()); }
    public boolean instant() { return overloaded() || wireless() && upgrades.isInstalled(IfnItems.INSTANT_CARD.get()); }
    public int downstreamChannels() { return downstreamChannels; }
    public void setDownstreamChannels(int channels) { downstreamChannels = channels; }

    public boolean uplinkReady() {
        var node = getMainNode().getNode();
        return node != null && !node.getInWorldConnections().isEmpty() && node.isActive()
                && wan() != lan() && NetworkTopology.connected(wan())
                && node instanceof appeng.me.GridNode n && !com.covalent.ifn.factory.ChannelGate.shouldDeny(n);
    }

    public void setFrequency(int id) {
        if (!lightning() || id < 0) return;
        frequency = id;
        setChanged();
    }

    public void toggleBridge() {
        if (switching()) return;
        dhcp.releaseDynamicEndpoints();
        bridge = !bridge;
        clearLeases();
        dhcp.updateReservationIndex();
        if (lan() != null) NetworkTopology.repath(lan());
        if (wan() != null) NetworkTopology.repath(wan());
        setChanged();
    }

    public boolean forward(long mac, int ip, boolean simulate) {
        if (!uplinkReady()) return false;
        if (switching()) return true;
        long tick = level.getGameTime();
        if (bridge) {
            if (forwardedAt == tick) return sender == mac;
            if (!com.covalent.ifn.net.BridgeChannels.acquire(getMainNode().getNode(), simulate)) return false;
        }
        if (!simulate) {
            sender = mac;
            forwardedAt = tick;
            upstreamIp = getData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS).address();
            sourceIp = bridge ? ip : upstreamIp;
        }
        return true;
    }

    public int sourceIp() { return sourceIp; }
    public int upstreamIp() { return upstreamIp; }

    @Override public IUpgradeInventory getUpgrades() { return upgrades; }

    private void updatePower() {
        double multiplier = wireless() ? 1 + 0.2 * upgrades.getInstalledUpgrades(IfnItems.RANGE_CARD.get()) : 1;
        getMainNode().setIdlePowerUsage((wireless() ? 4 : 1) * multiplier);
        setChanged();
    }

    @Override public IGridNode getGridNode(Direction side) {
        return side == getOrientation().getSide(RelativeSide.FRONT) ? getMainNode().getNode() : localNode();
    }

    @Override public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.of(orientation.getSide(RelativeSide.FRONT));
    }

    @Override protected void onOrientationChanged(BlockOrientation orientation) {
        super.onOrientationChanged(orientation);
        if (local != null) expose(orientation);
    }

    private void expose(BlockOrientation orientation) {
        local.setExposedOnSides(EnumSet.complementOf(EnumSet.of(orientation.getSide(RelativeSide.FRONT))));
    }

    @Override public void onReady() {
        super.onReady();
        local.create(level, worldPosition);
        updatePower();
        dhcp.updateReservationIndex();
        if (wireless()) WirelessLinks.register(this);
    }

    public void serverTick() {
        if (routing() && lan() != null) dhcp.tick();
    }

    @Override public void onChunkUnloaded() {
        local.destroy();
        super.onChunkUnloaded();
    }

    @Override public void setRemoved() {
        local.destroy();
        super.setRemoved();
    }

    @Override public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level,pos,drops);
        for (var card : upgrades) if (!card.isEmpty()) drops.add(card.copy());
    }

    @Override public void clearContent() {
        super.clearContent();
        upgrades.clear();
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
            subnetBase = NetworkTopology.freeSubnet(this);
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
                throw new IllegalArgumentException("subnet.ifn.subnet_contains_reserved_addresses");
            var grid = getMainNode().getGrid();
            if (grid != null) for (var segment : NetworkTopology.reachable(grid)) for (var other : com.covalent.ifn.factory.ChannelGate.authorities(segment)) {
                int raw = other.subnetRaw();
                if (other != this && raw != 0 && com.covalent.ifn.net.DeviceAddress.sameSubnet(raw,base,Math.min(bits,other.prefixLength())))
                    throw new IllegalArgumentException("subnet.ifn.subnet_overlaps_an_existing_network");
            }
        }
        if (subnetBase != base || prefix != bits) {
            if (table.size() != 0) throw new IllegalArgumentException("subnet.ifn.release_leases_before_changing_the_subnet");
            if (dhcp.customRanges()) throw new IllegalArgumentException("subnet.ifn.clear_ranges");
        }
        this.subnetBase = base;
        this.prefix = bits;
        dhcp.refreshDefaults();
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
        local.saveToNBT(tag);
        tag.putBoolean("bridge", bridge);
        tag.putInt("frequency", frequency);
        upgrades.writeToNBT(tag, "wirelessCards", registries);
        dhcp.save(tag);
        tag.putInt("subnet", subnetBase);
        tag.putInt("prefix", prefix);
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        table.load(tag);
        local.loadFromNBT(tag);
        bridge = tag.getBoolean("bridge");
        frequency = tag.getInt("frequency");
        upgrades.readFromNBT(tag, "wirelessCards", registries);
        dhcp.load(tag);
        prefix = tag.contains("prefix") ? Math.clamp(tag.getInt("prefix"),1,30) : 16;
        subnetBase = tag.getInt("subnet") & (-1 << (32-prefix));
    }
}
