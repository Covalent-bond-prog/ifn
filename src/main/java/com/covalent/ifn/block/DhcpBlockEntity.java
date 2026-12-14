package com.covalent.ifn.block;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IManagedGridNode;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.blockentity.networking.ControllerBlockEntity;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.FactoryNumbers;
import com.covalent.ifn.factory.IFactoryDevice;
import com.covalent.ifn.factory.RootServerDetector;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.net.NetworkIdentity;
import com.covalent.ifn.net.DhcpConfig;
import com.covalent.ifn.net.DhcpPool;
import com.covalent.ifn.net.DhcpReservation;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DhcpBlockEntity extends AENetworkedBlockEntity implements IFactoryDevice {
    private static final int TICK_INTERVAL = 40;
    private static final int ASSIGN_PER_ROUND = 8;

    private int cooldown;
    private final List<DhcpPool> pools = new ArrayList<>();
    private final List<DhcpReservation> reservations = new ArrayList<>();
    private final List<Integer> excluded = new ArrayList<>();

    public DhcpBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.NETWORK_DHCP.get(), pos, state);
        if (isFactoryModule()) addFactoryDefault();
    }

    private void addFactoryDefault() {
        pools.add(new DhcpPool(FactoryNumbers.POOL_START, FactoryNumbers.POOL_END));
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

    public DhcpConfig config() {
        return new DhcpConfig(new ArrayList<>(pools), new ArrayList<>(reservations), new ArrayList<>(excluded));
    }

    public boolean isFactoryModule() {
        return getBlockState().getBlock() == com.covalent.ifn.registry.IfnBlocks.FACTORY_DHCP.get();
    }

    public Map<BlockPos, Integer> factoryLeases(List<BlockEntity> devices) {
        var result = new LinkedHashMap<BlockPos, Integer>();
        if (!isFactoryModule() || level == null || level.isClientSide) return result;
        var free = new java.util.LinkedHashSet<Integer>();
        var ranges = pools;
        for (int ip = FactoryNumbers.POOL_START; ip <= FactoryNumbers.POOL_END; ip++) {
            for (var range : ranges) if (range.contains(ip)) { free.add(ip); break; }
        }
        free.removeAll(excluded);
        var macs = new HashSet<Long>();
        var previous = new LinkedHashMap<BlockEntity, DeviceAddress>();
        var reserved = config().reservedByMac();
        for (var device : devices) {
            var address = device.getData(IfnAttachments.FACTORY_LAN_ADDRESS);
            if (!address.present()) {
                long mac = NetworkIdentity.mac(device);
                address = new DeviceAddress(0, FactoryNumbers.PREFIX, FactoryNumbers.ADDRESS_CONTROLLER, mac);
            }
            if (!macs.add(address.mac())) {
                long replacement;
                do { replacement = DeviceAddress.randomMac(); } while (!macs.add(replacement) || reserved.containsKey(replacement));
                device.setData(IfnAttachments.PHYSICAL_MAC, replacement);
                address = new DeviceAddress(0, FactoryNumbers.PREFIX, FactoryNumbers.ADDRESS_CONTROLLER, replacement);
            }
            previous.put(device, address);
            Integer fixed = reserved.get(address.mac());
            if (fixed != null) device.removeData(IfnAttachments.FACTORY_STATIC_IP);
            else if (device.hasData(IfnAttachments.FACTORY_STATIC_IP))
                fixed = device.getData(IfnAttachments.FACTORY_STATIC_IP);
            if (fixed != null) {
                free.remove(fixed);
                result.put(device.getBlockPos(), fixed);
            }
        }
        free.removeAll(reserved.values());
        previous.forEach((device, old) -> {
            if (!result.containsKey(device.getBlockPos()) && free.remove(old.address()))
                result.put(device.getBlockPos(), old.address());
        });
        previous.forEach((device, old) -> {
            int ip = result.computeIfAbsent(device.getBlockPos(), pos -> free.isEmpty() ? 0 : free.removeFirst());
            var address = new DeviceAddress(ip, FactoryNumbers.PREFIX, FactoryNumbers.ADDRESS_CONTROLLER, old.mac());
            if (!address.equals(device.getData(IfnAttachments.FACTORY_LAN_ADDRESS))) {
                device.setData(IfnAttachments.FACTORY_LAN_ADDRESS, address);
                device.setChanged();
            }
        });
        return result;
    }

    public boolean requestFactoryAddress(BlockEntity device, com.covalent.ifn.factory.FactoryBus bus) {
        long mac = NetworkIdentity.factoryMac(device);
        var held = config().reservedByMac();
        var used = new HashSet<Integer>();
        for (var member : bus.members()) {
            if (!member.pos().equals(device.getBlockPos())) used.add(member.address());
        }
        int ip = held.getOrDefault(mac, 0);
        var old = device.getData(IfnAttachments.FACTORY_LAN_ADDRESS);
        if (ip == 0 && old.present() && !excluded.contains(old.address())
                && pools.stream().anyMatch(pool -> pool.contains(old.address())) && !held.containsValue(old.address()) && !used.contains(old.address()))
            ip = old.address();
        if (ip != 0 && used.contains(ip)) return false;
        if (ip == 0) {
            used.addAll(held.values());
            used.addAll(excluded);
            for (int candidate = FactoryNumbers.POOL_START; candidate <= FactoryNumbers.POOL_END; candidate++) {
                if (used.contains(candidate)) continue;
                for (var pool : pools) if (pool.contains(candidate)) { ip = candidate; break; }
                if (ip != 0) break;
            }
        }
        if (ip == 0) return false;
        device.removeData(IfnAttachments.FACTORY_STATIC_IP);
        device.setData(IfnAttachments.FACTORY_LAN_ADDRESS, new DeviceAddress(ip,
                FactoryNumbers.PREFIX, FactoryNumbers.ADDRESS_CONTROLLER, mac));
        device.setChanged();
        return true;
    }

    public int leaseCount() {
        if (isFactoryModule()) {
            var bus = com.covalent.ifn.factory.FactoryBus.of(level, worldPosition);
            return bus == null ? 0 : (int) bus.members().stream()
                    .filter(m -> m.role() == com.covalent.ifn.factory.FactoryBus.Role.DEVICE && m.address() != 0).count();
        }
        IGrid grid = getMainNode().getGrid();
        RootControllerUnitBlockEntity root = grid == null ? null : RootServerDetector.findRoot(grid);
        return root == null ? 0 : root.leaseCount();
    }

    public int leaseCapacity() {
        IGrid grid = getMainNode().getGrid();
        RootControllerUnitBlockEntity root = grid == null ? null : RootServerDetector.findRoot(grid);
        return root == null ? 0 : root.capacity();
    }

    public String subnetText() {
        if (isFactoryModule()) return FactoryNumbers.subnetText();
        IGrid grid = getMainNode().getGrid();
        RootControllerUnitBlockEntity root = grid == null ? null : RootServerDetector.findRoot(grid);
        if (root == null) return "";
        return DeviceAddress.text(root.subnet()) + "/" + root.prefixLength();
    }

    public String applyConfig(DhcpConfig incoming) {
        IGrid grid = getMainNode().getGrid();
        RootControllerUnitBlockEntity root = grid == null ? null : RootServerDetector.findRoot(grid);
        int subnet = isFactoryModule() ? FactoryNumbers.SUBNET : root == null ? 0 : root.subnet();
        int prefix = isFactoryModule() ? FactoryNumbers.PREFIX : root == null ? DeviceAddress.DEFAULT_PREFIX : root.prefixLength();

        List<DhcpPool> newPools = new ArrayList<>();
        for (DhcpPool pool : incoming.pools()) {
            if (pool.empty()) {
                continue;
            }
            if (pool.start() == 0 || pool.end() == 0) {
                return "地址池的起止地址都要填，或者整行留空";
            }
            if (Integer.compareUnsigned(pool.start(), pool.end()) > 0) {
                return "地址池 " + pool.text() + " 的起始地址比结束地址大";
            }
            if ((isFactoryModule() || root != null) && (!DeviceAddress.sameSubnet(pool.start(), subnet, prefix)
                    || !DeviceAddress.sameSubnet(pool.end(), subnet, prefix))) {
                return "地址池 " + pool.text() + " 不在本网络网段 " + DeviceAddress.text(subnet) + "/" + prefix + " 里";
            }
            if (isFactoryModule() && (pool.start() < FactoryNumbers.POOL_START || pool.end() > FactoryNumbers.POOL_END))
                return "工厂动态地址范围为 192.168.0.7 至 192.168.0.254";
            if (root != null && !isFactoryModule()) {
                var segment = new com.covalent.ifn.net.Ipv4Subnet(subnet,prefix);
                if (!segment.assignable(pool.start()) || !segment.assignable(pool.end()))
                    return "地址池端点不能使用网络地址、网关或广播地址";
            }
            newPools.add(pool);
        }

        List<DhcpReservation> newReservations = new ArrayList<>();
        Map<Long, Integer> seen = new HashMap<>();
        Set<Integer> reservationIps = new HashSet<>();
        for (DhcpReservation reservation : incoming.reservations()) {
            if (reservation.empty()) {
                continue;
            }
            if (reservation.ip() == 0 || reservation.mac() <= 0L || reservation.mac() > 0xffffffffffffL) {
                return "地址保留要把地址和唯一地址都填上，或者整行留空";
            }
            if ((isFactoryModule() || root != null) && !DeviceAddress.sameSubnet(reservation.ip(), subnet, prefix)) {
                return "保留地址 " + reservation.ipText() + " 不在本网络网段里";
            }
            if (root != null && !isFactoryModule() && !new com.covalent.ifn.net.Ipv4Subnet(subnet,prefix).assignable(reservation.ip())) return "不能保留网络地址、网关或广播地址";
            Integer previous = seen.put(reservation.mac(), reservation.ip());
            if (previous != null) {
                return "唯一地址 " + reservation.macText() + " 保留了两个地址";
            }
            if (!reservationIps.add(reservation.ip())) return "保留地址重复：" + reservation.ipText();
            if (isFactoryModule() && (reservation.ip() < FactoryNumbers.POOL_START || reservation.ip() > FactoryNumbers.POOL_END))
                return "工厂保留地址须在 .7 至 .254 之间";
            newReservations.add(reservation);
        }

        List<Integer> newExcluded = new ArrayList<>();
        Set<Integer> seenExcluded = new HashSet<>();
        for (int ip : incoming.excluded()) {
            if (ip == 0) {
                continue;
            }
            if ((isFactoryModule() || root != null) && !DeviceAddress.sameSubnet(ip, subnet, prefix)) {
                return "排除地址 " + DeviceAddress.text(ip) + " 不在本网络网段里";
            }
            if ((isFactoryModule() || root != null)
                    && !new com.covalent.ifn.net.Ipv4Subnet(subnet, prefix).assignable(ip))
                return "不能排除网络地址、网关或广播地址";
            if (seenExcluded.add(ip)) {
                newExcluded.add(ip);
            }
        }

        if (newExcluded.stream().anyMatch(reservationIps::contains)) return "保留地址不能同时加入排除表";
        if (!isFactoryModule() && grid != null) {
            for (var peer : grid.getMachines(DhcpBlockEntity.class)) {
                if (peer == this || peer.isFactoryModule()) continue;
                for (var row : peer.reservations) {
                    if (reservationIps.contains(row.ip()) || seen.containsKey(row.mac()) || seenExcluded.contains(row.ip()))
                        return "同一网络的另一台 DHCP 已经保留了这个 IP 或 MAC";
                }
                if (peer.excluded.stream().anyMatch(reservationIps::contains)) return "同一网络的另一台 DHCP 已排除这个 IP";
            }
        }
        var newlyExcluded = DhcpConfig.addedExclusions(excluded, newExcluded);
        if (!newlyExcluded.isEmpty()) {
            if (isFactoryModule()) revokeFactoryPins(newlyExcluded);
            else if (root != null) revokeExcluded(grid, root, newlyExcluded);
        }
        pools.clear();
        pools.addAll(newPools);
        reservations.clear();
        reservations.addAll(newReservations);
        excluded.clear();
        excluded.addAll(newExcluded);
        updateReservationIndex();
        setChanged();
        if (isFactoryModule()) {
            var panel = com.covalent.ifn.factory.FactoryMultiblock.masterPanel(level, worldPosition);
            if (panel != null) {
                panel.invalidateBus();
                panel.bus();
            }
        } else assignRound();
        return null;
    }

    public void serverTick(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }
        if (--cooldown > 0) {
            return;
        }
        cooldown = TICK_INTERVAL;
        assignRound();
    }

    private boolean canServe() {
        return !isFactoryModule() && getMainNode().isActive()
                && getMainNode().getNode() instanceof appeng.me.GridNode node
                && RootServerDetector.findRoot(node.getGrid()) != null && ChannelGate.reason(node) == ChannelGate.Deny.NONE;
    }

    public boolean blocksManual(int ip, long mac) {
        return config().blocksManual(ip, mac);
    }

    public static boolean networkBlocksManual(IGrid grid, int ip, long mac) {
        boolean pooled = false;
        boolean skipped = false;
        for (var server : grid.getMachines(DhcpBlockEntity.class)) {
            if (server.isFactoryModule()) continue;
            for (var row : server.reservations) {
                if (row.ip() == ip || row.mac() == mac) return true;
            }
            pooled |= server.pools.stream().anyMatch(pool -> pool.contains(ip));
            skipped |= server.excluded.contains(ip);
        }
        return pooled && !skipped;
    }

    public boolean reserves(long mac) {
        return reservations.stream().anyMatch(row -> row.mac() == mac);
    }

    public void forgetReservation(long mac) {
        if (reservations.removeIf(row -> row.mac() == mac)) {
            setChanged();
            updateReservationIndex();
        }
    }

    private void updateReservationIndex() {
        if (level instanceof net.minecraft.server.level.ServerLevel world)
            com.covalent.ifn.net.ReservationIndex.of(world).update(world, worldPosition, reservations);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        updateReservationIndex();
    }

    private final class Offers {
        final RootControllerUnitBlockEntity root;
        final List<DhcpPool> allPools = new ArrayList<>();
        final Map<Long, Integer> preferred = new HashMap<>();
        final Set<Integer> held = new HashSet<>();
        final Set<Integer> skip = new HashSet<>();
        final Set<Long> otherServer = new HashSet<>();
        int range;
        long cursor;

        Offers(RootControllerUnitBlockEntity root) {
            this.root = root;
            for (var server : getMainNode().getGrid().getMachines(DhcpBlockEntity.class)) {
                if (server.isFactoryModule()) continue;
                allPools.addAll(server.pools);
                skip.addAll(server.excluded);
                for (var row : server.reservations) {
                    preferred.put(row.mac(), row.ip());
                    held.add(row.ip());
                    if (server != DhcpBlockEntity.this) otherServer.add(row.mac());
                }
            }
        }

        boolean needsChange(DeviceAddress address, boolean dynamic) {
            Integer fixed = preferred.get(address.mac());
            if (fixed != null) return fixed != address.address();
            return dynamic && (skip.contains(address.address()) || held.contains(address.address())
                    || allPools.stream().noneMatch(pool -> pool.contains(address.address())));
        }

        int offer(long mac, int current) {
            if (otherServer.contains(mac)) return 0;
            Integer fixed = preferred.get(mac);
            var subnet = new com.covalent.ifn.net.Ipv4Subnet(root.subnet(), root.prefixLength());
            if (fixed != null) return subnet.assignable(fixed) && !skip.contains(fixed)
                    && !root.leases().occupiedByOther(mac, fixed) ? fixed : 0;
            if (subnet.assignable(current) && !skip.contains(current) && !held.contains(current)
                    && pools.stream().anyMatch(pool -> pool.contains(current))
                    && !root.leases().occupiedByOther(mac, current)) return current;
            while (range < pools.size()) {
                var pool = pools.get(range);
                cursor = Math.max(cursor, Math.max(Integer.toUnsignedLong(pool.start()), Integer.toUnsignedLong(subnet.base()) + 2));
                long end = Math.min(Integer.toUnsignedLong(pool.end()), Integer.toUnsignedLong(subnet.broadcast()) - 1);
                while (cursor <= end) {
                    int candidate = (int) cursor++;
                    if (!skip.contains(candidate) && !held.contains(candidate)
                            && !root.leases().occupiedByOther(mac, candidate)) return candidate;
                }
                range++;
                cursor = 0;
            }
            return 0;
        }
    }

    public int mobileLease(long mac) {
        if (mac == 0 || !canServe()) return 0;
        var root = RootServerDetector.findRoot(getMainNode().getGrid());
        int ip = new Offers(root).offer(mac, java.util.Objects.requireNonNullElse(root.ipOf(mac), 0));
        return ip != 0 && root.lease(mac, ip) ? ip : 0;
    }

    public boolean requestAddress(BlockEntity device) {
        if (!canServe() || device == this) return false;
        var grid = getMainNode().getGrid();
        var root = RootServerDetector.findRoot(grid);
        long mac = NetworkIdentity.mac(device);
        int ip = new Offers(root).offer(mac, device.getData(IfnAttachments.DEVICE_ADDRESS).address());
        if (ip == 0 || !root.lease(mac, ip)) return false;
        for (var authority : ChannelGate.authorities(grid))
            if (authority != root && authority.leases().ipOf(mac) != null) authority.release(mac);
        device.setData(IfnAttachments.DHCP_LEASE, true);
        device.setData(IfnAttachments.DEVICE_ADDRESS, new DeviceAddress(ip, root.prefixLength(), root.gatewayOf(ip), mac));
        device.setChanged();
        grid.getPathingService().repath();
        return true;
    }

    private static Map<BlockEntity, Boolean> endpoints(IGrid grid) {
        Map<BlockEntity, Boolean> devices = new LinkedHashMap<>();
        for (IGridNode node : grid.getNodes()) {
            BlockEntity be = ChannelGate.blockEntityOf(node.getOwner());
            if (be != null) {
                devices.merge(NetworkIdentity.owner(be, node), ChannelGate.addressEndpoint(node), (a, b) -> a || b);
            }
        }

        for (var head : grid.getMachines(com.covalent.ifn.pool.PoolControllerBlockEntity.class)) {
            for (var connector : head.loadedConnectors()) {
                if (!connector.onlineInPool()) continue;
                for (var remote : connector.subnet().getMachines(FactoryRouterBlockEntity.class)) {
                    if (connector.admits(remote.getMainNode().getNode())) devices.put(remote, true);
                }
            }
        }
        return devices;
    }

    private void revokeFactoryPins(Set<Integer> added) {
        var bus = com.covalent.ifn.factory.FactoryBus.of(level, worldPosition);
        if (bus == null) return;
        for (var member : bus.members()) {
            if (member.role() != com.covalent.ifn.factory.FactoryBus.Role.DEVICE || !added.contains(member.address())) continue;
            var device = level.getBlockEntity(member.pos());
            if (device != null && device.hasData(IfnAttachments.FACTORY_STATIC_IP)) {
                device.removeData(IfnAttachments.FACTORY_STATIC_IP);
                device.setChanged();
            }
        }
    }

    private void revokeExcluded(IGrid grid, RootControllerUnitBlockEntity root, Set<Integer> added) {
        for (var device : endpoints(grid).keySet()) {
            if (!device.hasData(IfnAttachments.DEVICE_ADDRESS)) continue;
            var address = device.getData(IfnAttachments.DEVICE_ADDRESS);
            if (!added.contains(address.address())) continue;
            if (device instanceof ControllerBlockEntity) continue;
            NetworkIdentity.mac(device);
            device.removeData(IfnAttachments.DEVICE_ADDRESS);
            device.setChanged();
        }
        for (var player : level.getServer().getPlayerList().getPlayers()) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (stack.getItem() instanceof com.covalent.ifn.item.FactoryWirelessTerminal terminal
                        && terminal.getLinkedGrid(stack, player.level(), null) == grid) {
                    var lease = root.ipOf(com.covalent.ifn.item.FactoryWirelessTerminal.mac(stack));
                    if (lease != null && added.contains(lease))
                        com.covalent.ifn.item.FactoryWirelessTerminal.clearLease(stack);
                }
            }
        }
        for (var entry : root.leaseSnapshot().entrySet()) {
            if (added.contains(entry.getValue())) root.release(entry.getKey());
        }
        grid.getPathingService().repath();
    }

    private void assignRound() {
        if (!canServe()) return;
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return;
        }
        RootControllerUnitBlockEntity root = RootServerDetector.findRoot(grid);
        if (root == null) {
            return;
        }

        int subnet = root.subnet();
        int prefix = root.prefixLength();
        var offers = new Offers(root);
        var devices = endpoints(grid);
        boolean changed = false;
        int assigned = 0;
        for (Map.Entry<BlockEntity, Boolean> entry : devices.entrySet()) {
            BlockEntity target = entry.getKey();
            if(target instanceof com.covalent.ifn.sequence.SequenceMachine part && !part.needsFactoryAddress()) {
                var stale=target.getData(IfnAttachments.DEVICE_ADDRESS);
                if(stale.present()){root.release(stale.mac());target.setData(IfnAttachments.DEVICE_ADDRESS,DeviceAddress.NONE);changed=true;}
                continue;
            }
            if (target == this || target instanceof RootControllerUnitBlockEntity) {
                continue;
            }

            DeviceAddress address = target.getData(IfnAttachments.DEVICE_ADDRESS);

            if (target instanceof ControllerBlockEntity) {
                if (address.present()) {
                    root.release(address.mac());
                    target.setData(IfnAttachments.DEVICE_ADDRESS, DeviceAddress.NONE);
                    changed = true;
                }
                continue;
            }

            if (!(target instanceof FactoryRouterBlockEntity) && com.covalent.ifn.pool.PoolIp.sharesPoolAddress(target)) {
                if (address.present()) {
                    root.release(address.mac());
                    target.setData(IfnAttachments.DEVICE_ADDRESS, DeviceAddress.NONE);
                    changed = true;
                }
                continue;
            }

            if (!entry.getValue()) {
                if (address.present()) {
                    root.release(address.mac());
                    target.setData(IfnAttachments.DEVICE_ADDRESS, DeviceAddress.NONE);
                    changed = true;
                }
                continue;
            }

            boolean dynamic = target.hasData(IfnAttachments.DHCP_LEASE)
                    ? target.getData(IfnAttachments.DHCP_LEASE)
                    : offers.skip.contains(address.address()) || offers.allPools.stream().anyMatch(pool -> pool.contains(address.address()));
            if (address.present() && !offers.needsChange(address, dynamic)) {
                Integer leased = root.ipOf(address.mac());
                if ((leased == null || leased != address.address())
                        && DeviceAddress.sameSubnet(address.address(), subnet, prefix)
                        && root.lease(address.mac(), address.address())) {
                    changed = true;
                }
                continue;
            }

            if (assigned >= ASSIGN_PER_ROUND) {
                continue;
            }

            long mac = NetworkIdentity.mac(target);
            if (offers.otherServer.contains(mac)) continue;
            int ip = offers.offer(mac, address.address());
            if (ip == 0) {
                if (dynamic && address.present() && (offers.held.contains(address.address()) || offers.skip.contains(address.address())
                        || offers.allPools.stream().noneMatch(pool -> pool.contains(address.address())))) {
                    root.release(mac);
                    target.removeData(IfnAttachments.DEVICE_ADDRESS);
                    target.setChanged();
                    changed = true;
                }
                continue;
            }
            if (!root.lease(mac, ip)) {
                continue;
            }
            target.setData(IfnAttachments.DHCP_LEASE, true);
            target.setData(IfnAttachments.DEVICE_ADDRESS,
                    new DeviceAddress(ip, prefix, root.gatewayOf(ip), mac));
            target.setChanged();

            changed = true;
            assigned++;
        }

        if (changed) {
            grid.getPathingService().repath();
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag poolTags = new ListTag();
        for (DhcpPool pool : pools) {
            CompoundTag one = new CompoundTag();
            one.putInt("start", pool.start());
            one.putInt("end", pool.end());
            poolTags.add(one);
        }
        tag.put("pools", poolTags);
        tag.putBoolean("explicitPools", true);

        ListTag reservationTags = new ListTag();
        for (DhcpReservation reservation : reservations) {
            CompoundTag one = new CompoundTag();
            one.putInt("ip", reservation.ip());
            one.putLong("mac", reservation.mac());
            reservationTags.add(one);
        }
        tag.put("reservations", reservationTags);

        int[] excludedArray = new int[excluded.size()];
        for (int i = 0; i < excludedArray.length; i++) {
            excludedArray[i] = excluded.get(i);
        }
        tag.put("excluded", new IntArrayTag(excludedArray));
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        pools.clear();
        reservations.clear();
        excluded.clear();

        ListTag poolTags = tag.getList("pools", Tag.TAG_COMPOUND);
        for (int i = 0; i < poolTags.size(); i++) {
            CompoundTag one = poolTags.getCompound(i);
            pools.add(new DhcpPool(one.getInt("start"), one.getInt("end")));
        }
        if (pools.isEmpty() && (tag.contains("poolStart") || tag.contains("poolEnd"))) {
            int start = tag.getInt("poolStart");
            int end = tag.getInt("poolEnd");
            if (start != 0 || end != 0) {
                pools.add(new DhcpPool(start, end));
            }
        }

        if (isFactoryModule() && pools.isEmpty() && !tag.getBoolean("explicitPools")) addFactoryDefault();

        ListTag reservationTags = tag.getList("reservations", Tag.TAG_COMPOUND);
        for (int i = 0; i < reservationTags.size(); i++) {
            CompoundTag one = reservationTags.getCompound(i);
            reservations.add(new DhcpReservation(one.getInt("ip"), one.getLong("mac")));
        }

        for (int ip : tag.getIntArray("excluded")) {
            if (ip != 0) {
                excluded.add(ip);
            }
        }
    }
}
