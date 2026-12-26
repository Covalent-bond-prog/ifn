package com.covalent.ifn.block;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.blockentity.networking.ControllerBlockEntity;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.FactoryNumbers;
import com.covalent.ifn.net.NetworkTopology;
import com.covalent.ifn.net.AddressAuthority;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.net.NetworkIdentity;
import com.covalent.ifn.net.DhcpConfig;
import com.covalent.ifn.net.DhcpPool;
import com.covalent.ifn.net.DhcpReservation;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DhcpService {
    private final appeng.blockentity.AEBaseBlockEntity host;
    private final appeng.me.helpers.IGridConnectedBlockEntity network;
    private boolean automatic;

    public DhcpService(appeng.blockentity.AEBaseBlockEntity host) {
        this.host = host;
        this.network = (appeng.me.helpers.IGridConnectedBlockEntity) host;
        if (isFactoryModule()) addFactoryDefault();
        automatic = host instanceof com.covalent.ifn.net.AddressAuthority;
    }

    public static DhcpService of(BlockEntity be) {
        if (be instanceof DhcpBlockEntity server) return server.dhcp();
        if (be instanceof NetworkRouterBlockEntity router && router.routing()) return router.dhcp();
        if (be instanceof RootControllerUnitBlockEntity root && root.overloaded()) return root.dhcp();
        return null;
    }

    public BlockPos getBlockPos() { return host.getBlockPos(); }
    public Level getLevel() { return host.getLevel(); }
    public IGrid serviceGrid() {
        return host instanceof NetworkRouterBlockEntity router ? router.lan() : network.getMainNode().getGrid();
    }

    public com.covalent.ifn.net.AddressAuthority authority() {
        if (host instanceof com.covalent.ifn.net.AddressAuthority own) return own;
        return NetworkTopology.authority(serviceGrid());
    }

    public static List<DhcpService> servers(IGrid grid) {
        var result = new ArrayList<DhcpService>();
        if (grid == null) return result;
        var root = NetworkTopology.authority(grid);
        if (root instanceof BlockEntity be && of(be) != null) result.add(of(be));
        for (var segment : NetworkTopology.domain(grid)) {
            for (var server : segment.getMachines(DhcpBlockEntity.class)) {
                if (!server.isFactoryModule()) result.add(server.dhcp());
            }
        }
        return result;
    }

    public boolean customRanges() {
        return !automatic && (!pools.isEmpty() || !reservations.isEmpty() || !excluded.isEmpty());
    }

    public void refreshDefaults() {
        if (!automatic) return;
        var owner = authority();
        int base = owner.subnet();
        pools.clear();
        if (base != 0) {
            var subnet = new com.covalent.ifn.net.Ipv4Subnet(base, owner.prefixLength());
            pools.add(new DhcpPool(base + 2, subnet.broadcast() - 1));
        }
    }

    private static final int TICK_INTERVAL = 40;
    private static final int ASSIGN_PER_ROUND = 8;

    private int cooldown;
    private final List<DhcpPool> pools = new ArrayList<>();
    private final List<DhcpReservation> reservations = new ArrayList<>();
    private final List<Integer> excluded = new ArrayList<>();

    private void addFactoryDefault() {
        pools.add(new DhcpPool(FactoryNumbers.POOL_START, FactoryNumbers.POOL_END));
    }

    public DhcpConfig config() {
        if (automatic && pools.isEmpty()) refreshDefaults();
        return new DhcpConfig(new ArrayList<>(pools), new ArrayList<>(reservations), new ArrayList<>(excluded));
    }

    public boolean isFactoryModule() {
        return host.getBlockState().getBlock() == com.covalent.ifn.registry.IfnBlocks.FACTORY_DHCP.get();
    }

    public Map<BlockPos, Integer> factoryLeases(List<BlockEntity> devices) {
        return factoryLeases(devices, 0);
    }

    private int extension(long routes) {
        return pools.size() == 1 && pools.getFirst().equals(new DhcpPool(FactoryNumbers.POOL_START, FactoryNumbers.POOL_END))
                ? (int)Math.clamp(routes - 253, 0, 96 * 96 * 16) : 0;
    }
    private static int overflowAddress(int index) {
        return 0xAC10_0002 + (index / 253) * 256 + index % 253;
    }
    private static boolean extended(int ip, int limit) {
        int offset = ip - 0xAC10_0002;
        return offset >= 0 && (offset & 255) < 253 && (offset >>> 8) * 253 + (offset & 255) < limit;
    }
    private static int gateway(int ip) {
        return ip == 0 ? FactoryNumbers.ADDRESS_CONTROLLER : (ip & ~255) | 1;
    }
    public Map<BlockPos, Integer> factoryLeases(List<BlockEntity> devices, long routes) {
        var result = new LinkedHashMap<BlockPos, Integer>();
        if (!isFactoryModule() || getLevel() == null || getLevel().isClientSide) return result;
        var free = new java.util.LinkedHashSet<Integer>();
        var ranges = pools;
        for (int ip = FactoryNumbers.POOL_START; ip <= FactoryNumbers.POOL_END; ip++) {
            for (var range : ranges) if (range.contains(ip)) { free.add(ip); break; }
        }
        int extra = extension(routes);
        for (int i=0; i<Math.min(devices.size(),extra); i++) free.add(overflowAddress(i));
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
        for (var old : previous.values()) if (extended(old.address(),extra)) free.add(old.address());
        free.removeAll(excluded);
        free.removeAll(result.values());
        free.removeAll(reserved.values());
        previous.forEach((device, old) -> {
            if (!result.containsKey(device.getBlockPos()) && free.remove(old.address()))
                result.put(device.getBlockPos(), old.address());
        });
        previous.forEach((device, old) -> {
            int ip = result.computeIfAbsent(device.getBlockPos(), pos -> free.isEmpty() ? 0 : free.removeFirst());
            var address = new DeviceAddress(ip, FactoryNumbers.PREFIX, gateway(ip), old.mac());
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
                && (extended(old.address(), extension(bus.routerSlots())) || pools.stream().anyMatch(pool -> pool.contains(old.address()))) && !held.containsValue(old.address()) && !used.contains(old.address()))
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
        if (ip == 0) {
            int limit = extension(bus.routerSlots());
            for (int i=0; i<limit; i++) if (!used.contains(overflowAddress(i))) { ip=overflowAddress(i); break; }
        }
        if (ip == 0) return false;
        device.removeData(IfnAttachments.FACTORY_STATIC_IP);
        device.setData(IfnAttachments.FACTORY_LAN_ADDRESS, new DeviceAddress(ip,
                FactoryNumbers.PREFIX, gateway(ip), mac));
        device.setChanged();
        return true;
    }

    public int leaseCount() {
        if (isFactoryModule()) {
            var bus = com.covalent.ifn.factory.FactoryBus.of(getLevel(), getBlockPos());
            return bus == null ? 0 : (int) bus.members().stream()
                    .filter(m -> m.role() == com.covalent.ifn.factory.FactoryBus.Role.DEVICE && m.address() != 0).count();
        }
        IGrid grid = serviceGrid();
        AddressAuthority root = authority();
        return root == null ? 0 : root.leases().size();
    }

    public int leaseCapacity() {
        AddressAuthority root = authority();
        return root == null ? 0 : (int) Math.min(Integer.MAX_VALUE, (1L << (32 - root.prefixLength())) - 3);
    }

    public String subnetText() {
        if (isFactoryModule()) return FactoryNumbers.subnetText();
        IGrid grid = serviceGrid();
        AddressAuthority root = authority();
        if (root == null) return "";
        return DeviceAddress.text(root.subnet()) + "/" + root.prefixLength();
    }

    public String applyConfig(DhcpConfig incoming) {
        return applyConfig(incoming, null);
    }

    public String applyConfig(DhcpConfig incoming, net.minecraft.world.entity.player.Player viewer) {
        IGrid grid = serviceGrid();
        AddressAuthority root = authority();
        int subnet = isFactoryModule() ? FactoryNumbers.SUBNET : root == null ? 0 : root.subnet();
        int prefix = isFactoryModule() ? FactoryNumbers.PREFIX : root == null ? DeviceAddress.DEFAULT_PREFIX : root.prefixLength();

        List<DhcpPool> newPools = new ArrayList<>();
        for (DhcpPool pool : incoming.pools()) {
            if (pool.empty()) {
                continue;
            }
            if (pool.start() == 0 || pool.end() == 0) {
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.incomplete_pool");
            }
            if (Integer.compareUnsigned(pool.start(), pool.end()) > 0) {
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.pool") + pool.text() + com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.starts_after_its_end_address");
            }
            if ((isFactoryModule() || root != null) && (!DeviceAddress.sameSubnet(pool.start(), subnet, prefix)
                    || !DeviceAddress.sameSubnet(pool.end(), subnet, prefix))) {
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.pool") + pool.text() + com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.is_outside_subnet") + DeviceAddress.text(subnet) + "/" + prefix + com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.suffix_4");
            }
            if (isFactoryModule() && (pool.start() < FactoryNumbers.POOL_START || pool.end() > FactoryNumbers.POOL_END))
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.factory_pool_range");
            if (root != null && !isFactoryModule()) {
                var segment = new com.covalent.ifn.net.Ipv4Subnet(subnet,prefix);
                if (!segment.assignable(pool.start()) || !segment.assignable(pool.end()))
                    return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.reserved_endpoint");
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
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.enter_both_ip_and_mac_or_leave_the_row_empty");
            }
            if ((isFactoryModule() || root != null) && !DeviceAddress.sameSubnet(reservation.ip(), subnet, prefix)) {
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.reserved_ip") + reservation.ipText() + com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.is_outside_this_subnet");
            }
            if (root != null && !isFactoryModule() && !new com.covalent.ifn.net.Ipv4Subnet(subnet,prefix).assignable(reservation.ip())) return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.invalid_reservation");
            Integer previous = seen.put(reservation.mac(), reservation.ip());
            if (previous != null) {
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.mac") + reservation.macText() + com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.has_two_reservations");
            }
            if (!reservationIps.add(reservation.ip())) return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.duplicate_reservation") + reservation.ipText();
            if (isFactoryModule() && (reservation.ip() < FactoryNumbers.POOL_START || reservation.ip() > FactoryNumbers.POOL_END))
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.factory_reservations_must_be_in_7_254");
            newReservations.add(reservation);
        }

        List<Integer> newExcluded = new ArrayList<>();
        Set<Integer> seenExcluded = new HashSet<>();
        for (int ip : incoming.excluded()) {
            if (ip == 0) {
                continue;
            }
            if ((isFactoryModule() || root != null) && !DeviceAddress.sameSubnet(ip, subnet, prefix)) {
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.excluded_ip") + DeviceAddress.text(ip) + com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.is_outside_this_subnet");
            }
            if ((isFactoryModule() || root != null)
                    && !new com.covalent.ifn.net.Ipv4Subnet(subnet, prefix).assignable(ip))
                return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.invalid_exclusion");
            if (seenExcluded.add(ip)) {
                newExcluded.add(ip);
            }
        }

        if (newExcluded.stream().anyMatch(reservationIps::contains)) return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.reserved_and_excluded");
        if (!isFactoryModule() && grid != null) {
            for (var peer : servers(grid)) {
                if (peer == this || peer.isFactoryModule()) continue;
                for (var row : peer.reservations) {
                    if (reservationIps.contains(row.ip()) || seen.containsKey(row.mac()) || seenExcluded.contains(row.ip()))
                        return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.peer_reservation");
                }
                if (peer.excluded.stream().anyMatch(reservationIps::contains)) return com.covalent.ifn.IfnText.text(viewer, "dhcp.ifn.another_dhcp_server_excluded_this_ip");
            }
        }
        var newlyExcluded = DhcpConfig.addedExclusions(excluded, newExcluded);
        if (!newlyExcluded.isEmpty()) {
            if (isFactoryModule()) revokeFactoryPins(newlyExcluded);
            else if (root != null) revokeExcluded(grid, root, newlyExcluded);
        }
        automatic = false;
        pools.clear();
        pools.addAll(newPools);
        reservations.clear();
        reservations.addAll(newReservations);
        excluded.clear();
        excluded.addAll(newExcluded);
        updateReservationIndex();
        host.setChanged();
        if (isFactoryModule()) {
            var panel = com.covalent.ifn.factory.FactoryMultiblock.masterPanel(getLevel(), getBlockPos());
            if (panel != null) {
                panel.invalidateBus();
                panel.bus();
            }
        } else assignRound();
        return null;
    }

    public void tick() {
        if (getLevel().isClientSide) {
            return;
        }
        if (--cooldown > 0) {
            return;
        }
        cooldown = TICK_INTERVAL;
        if (automatic && pools.isEmpty()) refreshDefaults();
        assignRound();
    }

    private boolean canServe() {
        return !isFactoryModule() && network.getMainNode().isActive()
                && network.getMainNode().getNode() instanceof appeng.me.GridNode node
                && serviceGrid() != null && authority() != null
                && (host instanceof RootControllerUnitBlockEntity root ? root.globalActive() : ChannelGate.reason(node) == ChannelGate.Deny.NONE)
                && (!(host instanceof NetworkRouterBlockEntity router) || router.routing() && router.uplinkReady());
    }

    public boolean blocksManual(int ip, long mac) {
        return config().blocksManual(ip, mac);
    }

    public static boolean networkBlocksManual(IGrid grid, int ip, long mac) {
        boolean pooled = false;
        boolean skipped = false;
        for (var server : servers(grid)) {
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
            host.setChanged();
            updateReservationIndex();
        }
    }

    public void updateReservationIndex() {
        if (getLevel() instanceof net.minecraft.server.level.ServerLevel world)
            com.covalent.ifn.net.ReservationIndex.of(world).update(world, getBlockPos(), reservations);
    }



    private final class Offers {
        final AddressAuthority root;
        final List<DhcpPool> allPools = new ArrayList<>();
        final Map<Long, Integer> preferred = new HashMap<>();
        final Set<Integer> held = new HashSet<>();
        final Set<Integer> skip = new HashSet<>();
        final Set<Long> otherServer = new HashSet<>();
        int range;
        long cursor;

        Offers(AddressAuthority root) {
            this.root = root;
            for (var server : servers(serviceGrid())) {
                if (server.isFactoryModule()) continue;
                allPools.addAll(server.pools);
                skip.addAll(server.excluded);
                for (var row : server.reservations) {
                    preferred.put(row.mac(), row.ip());
                    held.add(row.ip());
                    if (server != DhcpService.this) otherServer.add(row.mac());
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
        var root = authority();
        int ip = new Offers(root).offer(mac, java.util.Objects.requireNonNullElse(root.leases().ipOf(mac), 0));
        return ip != 0 && root.lease(mac, ip) ? ip : 0;
    }

    public boolean requestAddress(BlockEntity device) {
        if (!canServe() || device == host) return false;
        var grid = serviceGrid();
        var root = authority();
        long mac = NetworkIdentity.mac(device);
        int ip = new Offers(root).offer(mac, device.getData(IfnAttachments.DEVICE_ADDRESS).address());
        if (ip == 0 || !root.lease(mac, ip)) return false;
        for (var authority : ChannelGate.authorities(grid))
            if (authority != root && authority.leases().ipOf(mac) != null) authority.release(mac);
        device.setData(IfnAttachments.DHCP_LEASE, true);
        device.setData(IfnAttachments.DEVICE_ADDRESS, new DeviceAddress(ip, root.prefixLength(), root.gatewayOf(ip), mac));
        device.setChanged();
        NetworkTopology.repath(grid);
        return true;
    }

    private static Map<BlockEntity, Boolean> endpoints(IGrid grid) {
        Map<BlockEntity, Boolean> devices = new LinkedHashMap<>();
        for (var segment : NetworkTopology.domain(grid)) for (IGridNode node : segment.getNodes()) {
            if (NetworkTopology.localPort(node)) continue;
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
        var bus = com.covalent.ifn.factory.FactoryBus.of(getLevel(), getBlockPos());
        if (bus == null) return;
        for (var member : bus.members()) {
            if (member.role() != com.covalent.ifn.factory.FactoryBus.Role.DEVICE || !added.contains(member.address())) continue;
            var device = getLevel().getBlockEntity(member.pos());
            if (device != null && device.hasData(IfnAttachments.FACTORY_STATIC_IP)) {
                device.removeData(IfnAttachments.FACTORY_STATIC_IP);
                device.setChanged();
            }
        }
    }

    private void revokeExcluded(IGrid grid, AddressAuthority root, Set<Integer> added) {
        for (var device : endpoints(grid).keySet()) {
            if (!device.hasData(IfnAttachments.DEVICE_ADDRESS)) continue;
            var address = device.getData(IfnAttachments.DEVICE_ADDRESS);
            if (!added.contains(address.address())) continue;
            if (device instanceof ControllerBlockEntity) continue;
            NetworkIdentity.mac(device);
            device.removeData(IfnAttachments.DEVICE_ADDRESS);
            device.setChanged();
        }
        for (var player : getLevel().getServer().getPlayerList().getPlayers()) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (stack.getItem() instanceof com.covalent.ifn.item.FactoryWirelessTerminal terminal
                        && terminal.getLinkedGrid(stack, player.level(), null) == grid) {
                    var lease = root.leases().ipOf(com.covalent.ifn.item.FactoryWirelessTerminal.mac(stack));
                    if (lease != null && added.contains(lease))
                        com.covalent.ifn.item.FactoryWirelessTerminal.clearLease(stack);
                }
            }
        }
        for (var entry : root.leases().snapshot().entrySet()) {
            if (added.contains(entry.getValue())) root.release(entry.getKey());
        }
        NetworkTopology.repath(grid);
    }

    public void releaseDynamicEndpoints() {
        var grid = serviceGrid();
        if (!(host instanceof NetworkRouterBlockEntity router) || grid == null) return;
        var previous = NetworkTopology.authority(grid);
        for (var segment : NetworkTopology.downstream(router)) {
            for (var node : segment.getNodes()) {
                if (!ChannelGate.addressEndpoint(node)) continue;
                var be = ChannelGate.blockEntityOf(node.getOwner());
                if (be == null || !be.getData(IfnAttachments.DHCP_LEASE)) continue;
                var addr = be.getData(IfnAttachments.DEVICE_ADDRESS);
                if (previous != null && addr.present()) previous.release(addr.mac());
                be.removeData(IfnAttachments.DEVICE_ADDRESS);
                be.setChanged();
            }
        }
    }

    public static void assignJoining(IGrid grid, List<IGridNode> joining) {
        var devices = new LinkedHashMap<BlockEntity, Boolean>();
        for (var node : joining) {
            var be = ChannelGate.blockEntityOf(node.getOwner());
            if (be == null || be.isRemoved() || be instanceof ControllerBlockEntity || be instanceof DhcpBlockEntity) continue;
            var owner = NetworkIdentity.owner(be, node);
            if (owner != null && !owner.getData(IfnAttachments.DEVICE_ADDRESS).present()) devices.put(owner, true);
        }
        if (devices.isEmpty()) return;
        for (var server : servers(grid)) {
            if (!server.canServe()) continue;
            if (server.automatic && server.pools.isEmpty()) server.refreshDefaults();
            if (server.pools.isEmpty() && server.reservations.isEmpty()) continue;
            server.assign(devices, true);
            devices.keySet().removeIf(be -> be.getData(IfnAttachments.DEVICE_ADDRESS).present());
            if (devices.isEmpty()) break;
        }
    }

    private void assignRound() {
        if (canServe()) assign(endpoints(serviceGrid()), false);
    }

    private void assign(Map<BlockEntity, Boolean> devices, boolean joining) {
        IGrid grid = serviceGrid();
        if (grid == null) {
            return;
        }
        AddressAuthority root = authority();
        if (root == null) {
            return;
        }

        int subnet = root.subnet();
        int prefix = root.prefixLength();
        var offers = new Offers(root);
        if (!joining && host instanceof NetworkRouterBlockEntity) root.retain(devices.keySet().stream().map(NetworkIdentity::existing).filter(mac -> mac != 0).collect(java.util.stream.Collectors.toSet()));
        boolean changed = false;
        int assigned = 0;
        for (Map.Entry<BlockEntity, Boolean> entry : devices.entrySet()) {
            BlockEntity target = entry.getKey();
            if(target instanceof com.covalent.ifn.sequence.SequenceMachine part && !part.needsFactoryAddress()) {
                var stale=target.getData(IfnAttachments.DEVICE_ADDRESS);
                if(stale.present()){root.release(stale.mac());target.setData(IfnAttachments.DEVICE_ADDRESS,DeviceAddress.NONE);changed=true;}
                continue;
            }
            if (target == host || target instanceof RootControllerUnitBlockEntity) {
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
                Integer leased = root.leases().ipOf(address.mac());
                if (leased == null || leased != address.address()) {
                    if (!DeviceAddress.sameSubnet(address.address(), subnet, prefix)
                            || !root.lease(address.mac(), address.address())) continue;
                    changed = true;
                }
                int gateway = root.gatewayOf(address.address());
                if (address.prefix() != prefix || address.gateway() != gateway) {
                    target.setData(IfnAttachments.DEVICE_ADDRESS,
                            new DeviceAddress(address.address(), prefix, gateway, address.mac()));
                    target.setChanged();
                }
                continue;
            }

            if (!joining && assigned >= ASSIGN_PER_ROUND) {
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

        if (changed && !joining) {
            NetworkTopology.repath(grid);
        }
    }

    public void save(CompoundTag tag) {
        tag.putBoolean("automaticPools", automatic);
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

    public void load(CompoundTag tag) {
        if (tag.contains("automaticPools")) automatic = tag.getBoolean("automaticPools");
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
