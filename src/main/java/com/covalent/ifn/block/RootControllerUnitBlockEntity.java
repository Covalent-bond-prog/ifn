package com.covalent.ifn.block;

import appeng.blockentity.networking.ControllerBlockEntity;
import com.covalent.ifn.net.AddressAuthority;
import com.covalent.ifn.net.LeaseTable;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.net.DeviceAddress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

public class RootControllerUnitBlockEntity extends ControllerBlockEntity implements AddressAuthority {
    private final DnsService dns = new DnsService(this);
    public DnsService dns() { return dns; }

    private final DhcpService dhcp = new DhcpService(this);

    public boolean overloaded() {
        return getBlockState().getBlock() instanceof RootControllerUnitBlock block && block.overloaded();
    }

    public DhcpService dhcp() { return dhcp; }

    public boolean globalActive() {
        return getMainNode().isActive() && hasController() && getMainNode().getGrid().getPathingService().getControllerState()
                == appeng.api.networking.pathing.ControllerState.CONTROLLER_ONLINE;
    }

    public boolean hasController() {
        if (!overloaded() || level == null || getMainNode().getGrid() == null) return false;
        for (var dir : net.minecraft.core.Direction.values()) {
            var adjacent = level.getBlockEntity(worldPosition.relative(dir));
            if (adjacent instanceof appeng.me.helpers.IGridConnectedBlockEntity host
                    && host.getMainNode().getGrid() == getMainNode().getGrid()
                    && adjacent.getLevel() == level) {
                var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(adjacent.getBlockState().getBlock());
                if (id.getNamespace().equals("ae2lt") && (id.getPath().equals("wireless_overloaded_controller")
                        || id.getPath().equals("advanced_wireless_overloaded_controller"))) return true;
            }
        }
        return false;
    }

    private final LeaseTable table = new LeaseTable();
    private static final int MASTER_ADDRESSES = 128;
    private static final ResourceLocation NETWORK_MASTER = ResourceLocation.fromNamespaceAndPath("ifn", "factory/network_master");

    public RootControllerUnitBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.ROOT_CONTROLLER_UNIT.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level == null || level.isClientSide) {
            return;
        }
        if (overloaded()) {
            com.covalent.ifn.net.WirelessLinks.register(this);
            dhcp.updateReservationIndex();
        }
        if (!getData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS).present()) {
            long mac = com.covalent.ifn.net.NetworkIdentity.mac(this);
            int ip = (10 << 24) | 1;
            setData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS,
                    new com.covalent.ifn.net.DeviceAddress(ip, 16, ip, mac));
            table.lease(mac, ip, 0);
            setChanged();
        }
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
        return 0;
    }

    private static final int SUBNET = 10 << 24;

    @Override
    public int subnetRaw() {
        return SUBNET;
    }

    @Override
    public int subnet() {
        return SUBNET;
    }

    @Override
    public String authorityName() {
        return "root";
    }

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

    public int nextFreeAddress() {
        return table.nextFree(SUBNET, prefixLength());
    }

    public int leaseCount() {
        return table.size();
    }

    public void checkNetworkMaster(ServerPlayer player) {
        if (leaseCount() < MASTER_ADDRESSES || player == null) return;
        var advancement = player.server.getAdvancements().get(NETWORK_MASTER);
        var grid = getMainNode().getGrid();
        if (grid == null || advancement == null || player.getAdvancements().getOrStartProgress(advancement).isDone()) return;

        var occupied = new java.util.HashSet<Integer>();
        ChannelGate.visitAddresses(grid, (mac, ip) -> {
            if (DeviceAddress.sameSubnet(ip, subnet(), prefixLength()) && ip.equals(table.ipOf(mac)) && !table.isConflicted(ip)) {
                occupied.add(ip);
            }
        });
        if (occupied.size() >= MASTER_ADDRESSES) player.getAdvancements().award(advancement, "occupied");
    }

    public void checkNetworkOwner() {
        if (level == null || level.getServer() == null) return;
        var node = getMainNode().getNode();
        if (node != null && node.getOwningPlayerProfileId() != null) {
            checkNetworkAdvancements(level.getServer().getPlayerList().getPlayer(node.getOwningPlayerProfileId()));
        }
    }

    public void checkNetworkAdvancements(ServerPlayer player) {
        var node = getMainNode().getNode();
        if (player == null || node == null || node.getConnections().isEmpty()) return;
        com.covalent.ifn.IfnAdvancement.ROOT_CONNECTED.award(player);
        checkNetworkMaster(player);
    }

    public java.util.Map<Long, Integer> leaseSnapshot() {
        return table.snapshot();
    }

    public void retain(java.util.Set<Long> presentMacs) {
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
        if (overloaded()) { dhcp.save(tag); dns.save(tag); }
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        table.load(tag);
        if (overloaded()) { dhcp.load(tag); dns.load(tag); }
    }
}
