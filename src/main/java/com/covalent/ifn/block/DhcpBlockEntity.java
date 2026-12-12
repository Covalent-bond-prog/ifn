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
        var ranges = effectivePools(FactoryNumbers.SUBNET);
        for (int ip = FactoryNumbers.POOL_START; ip <= FactoryNumbers.POOL_END; ip++) {
            for (var range : ranges) if (range.contains(ip)) { free.add(ip); break; }
        }
        free.removeAll(excluded);
        var macs = new HashSet<Long>();
        var previous = new LinkedHashMap<BlockEntity, DeviceAddress>();
        var reserved = config().reservedByMac();
        for (var device : devices) {
            var address = device.getData(IfnAttachments.FACTORY_LAN_ADDRESS);
            if (!address.present() || !macs.add(address.mac())) {
                long mac;
                do { mac = DeviceAddress.randomMac(); } while (reserved.containsKey(mac) || !macs.add(mac));
                address = new DeviceAddress(0, FactoryNumbers.PREFIX, FactoryNumbers.ADDRESS_CONTROLLER, mac);
            }
            previous.put(device, address);
            Integer fixed = reserved.get(address.mac());
            if (fixed != null && free.remove(fixed)) result.put(device.getBlockPos(), fixed);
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
            if (reservation.ip() == 0 || reservation.mac() == 0L) {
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
            if (seenExcluded.add(ip)) {
                newExcluded.add(ip);
            }
        }

        pools.clear();
        pools.addAll(newPools);
        reservations.clear();
        reservations.addAll(newReservations);
        excluded.clear();
        excluded.addAll(newExcluded);
        setChanged();
        assignRound();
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

    private List<DhcpPool> effectivePools(int subnet) {
        if (!pools.isEmpty()) {
            return List.copyOf(pools);
        }
        if (isFactoryModule()) {
            return List.of(new DhcpPool(FactoryNumbers.POOL_START,
                    FactoryNumbers.POOL_END));
        }
        return List.of(new DhcpPool(subnet | 0x64, subnet | 0xFE));
    }

    public int mobileLease(long mac) {
        if (isFactoryModule()) return 0;
        var grid=getMainNode().getGrid();if(grid==null || mac==0)return 0;
        var root=RootServerDetector.findRoot(grid);if(root==null)return 0;
        Integer old=root.ipOf(mac);if(old!=null)return old;
        var range=effectivePools(root.subnet());var used=new HashSet<>(root.leaseSnapshot().values());
        var skip=new HashSet<>(excluded);var reserved=new HashSet<Integer>();int ip=0;
        for(var v:reservations){reserved.add(v.ip());if(v.mac()==mac && assignable(v.ip(),range,used,skip,root))ip=v.ip();}
        if(ip==0)ip=nextFree(range,used,skip,reserved,root);
        return ip!=0 && root.lease(mac,ip)?ip:0;
    }
    private void assignRound() {
        if (isFactoryModule()) return;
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
        List<DhcpPool> available = effectivePools(subnet);
        Set<Integer> used = new HashSet<>(root.leaseSnapshot().values());
        Set<Integer> excludedSet = new HashSet<>(excluded);
        Set<Integer> reservedIps = new HashSet<>();
        Map<Long, Integer> reservedByMac = new HashMap<>();
        for (DhcpReservation reservation : reservations) {
            if (reservation.ip() != 0) {
                reservedIps.add(reservation.ip());
            }
            if (reservation.mac() != 0L && reservation.ip() != 0) {
                reservedByMac.put(reservation.mac(), reservation.ip());
            }
        }

        Map<BlockEntity, Boolean> devices = new LinkedHashMap<>();
        for (IGridNode node : grid.getNodes()) {
            BlockEntity be = ChannelGate.blockEntityOf(node.getOwner());
            if (be != null) {
                devices.merge(be, ChannelGate.addressEndpoint(node), (a, b) -> a || b);
            }
        }

        for(var head:grid.getMachines(com.covalent.ifn.pool.PoolControllerBlockEntity.class))for(var connector:head.loadedConnectors())
            if(connector.onlineInPool())for(var remote:connector.subnet().getMachines(FactoryRouterBlockEntity.class))
                if(connector.admits(remote.getMainNode().getNode()))devices.put(remote,true);
        boolean changed = false;
        int assigned = 0;
        for (Map.Entry<BlockEntity, Boolean> entry : devices.entrySet()) {
            BlockEntity target = entry.getKey();
            if(target instanceof com.covalent.ifn.sequence.SequenceMachine part && !part.needsFactoryAddress()) {
                var stale=target.getData(IfnAttachments.DEVICE_ADDRESS);
                if(stale.present()){root.release(stale.mac());target.setData(IfnAttachments.DEVICE_ADDRESS,DeviceAddress.NONE);changed=true;}
                continue;
            }
            if (target instanceof RootControllerUnitBlockEntity) {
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

            if (address.present()) {
                used.add(address.address());
                Integer leased = root.ipOf(address.mac());
                if ((leased == null || leased != address.address())
                        && DeviceAddress.sameSubnet(address.address(), subnet, prefix)
                        && root.lease(address.mac(), address.address())) {
                    changed = true;
                }
                continue;
            }

            if (assigned >= ASSIGN_PER_ROUND) {
                break;
            }

            long mac = freshMac(root, reservedByMac);
            int ip = reservedByMac.getOrDefault(mac, 0);
            if (ip != 0 && !assignable(ip, available, used, excludedSet,root)) {
                ip = 0;
            }
            if (ip == 0) {
                ip = nextFree(available, used, excludedSet, reservedIps,root);
            }
            if (ip == 0) {
                break;
            }
            if (!root.lease(mac, ip)) {
                continue;
            }
            target.setData(IfnAttachments.DEVICE_ADDRESS,
                    new DeviceAddress(ip, prefix, root.gatewayOf(ip), mac));
            used.add(ip);
            changed = true;
            assigned++;
        }

        if (changed) {
            grid.getPathingService().repath();
        }
    }

    private long freshMac(RootControllerUnitBlockEntity root, Map<Long, Integer> reservedByMac) {
        for (int attempt = 0; attempt < 64; attempt++) {
            long mac = DeviceAddress.randomMac();
            if (!reservedByMac.containsKey(mac) && root.ipOf(mac) == null) {
                return mac;
            }
        }
        return DeviceAddress.randomMac();
    }

    private static boolean assignable(int ip, List<DhcpPool> pools, Set<Integer> used, Set<Integer> excluded, RootControllerUnitBlockEntity root) {
        if (!new com.covalent.ifn.net.Ipv4Subnet(root.subnet(),root.prefixLength()).assignable(ip)) {
            return false;
        }
        if (used.contains(ip) || excluded.contains(ip)) {
            return false;
        }
        for (DhcpPool pool : pools) {
            if (pool.contains(ip)) {
                return true;
            }
        }
        return false;
    }

    private int nextFree(List<DhcpPool> pools, Set<Integer> used, Set<Integer> excluded,
                         Set<Integer> reservedIps, RootControllerUnitBlockEntity root) {
        var subnet = new com.covalent.ifn.net.Ipv4Subnet(root.subnet(),root.prefixLength());
        for (DhcpPool pool : pools) {
            int start = pool.start();
            int end = pool.end();
            if (start == 0) {
                continue;
            }
            for (long n = Integer.toUnsignedLong(start); n <= Integer.toUnsignedLong(end); n++) {
                int ip = (int)n;
                if (!subnet.assignable(ip)) {
                    continue;
                }
                if (used.contains(ip) || excluded.contains(ip) || reservedIps.contains(ip)) {
                    continue;
                }
                return ip;
            }
        }
        return 0;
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
