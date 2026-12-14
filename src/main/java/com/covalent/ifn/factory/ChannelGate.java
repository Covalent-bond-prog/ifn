package com.covalent.ifn.factory;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.me.GridNode;
import appeng.parts.AEBasePart;
import com.covalent.ifn.net.AddressAuthority;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.pool.PoolConnectorBlockEntity;
import com.covalent.ifn.item.FactoryWirelessTerminal;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

public final class ChannelGate {

    public enum Deny {
        NONE,
        NO_AUTHORITY,
        PROTOCOL_CONFLICT,
        NO_IP,
        NOT_LEASED,
        CONFLICT
    }

    private static boolean forced = false;

    public static void setForced(boolean value) {
        forced = value;
    }

    public static boolean isForced() {
        return forced;
    }

    public static boolean shouldDeny(GridNode node) {
        return reason(node) != Deny.NONE;
    }

    public static boolean addressingEnabled(IGrid grid) {
        return forced || RootServerDetector.isRootServer(grid);
    }

    public static boolean addressEndpoint(IGridNode node) {
        Object owner = node.getOwner();
        return !(owner instanceof appeng.api.implementations.parts.ICablePart)
                && !(owner instanceof com.covalent.ifn.block.FactoryCableBlockEntity)
                && blockEntityOf(owner) != null;
    }

    public static boolean blocksWork(IGridNode node) {
        if (!(node instanceof GridNode n) || !addressEndpoint(n)) return false;
        IGrid grid = n.getInternalGrid();
        if (grid.getMachineNodes(com.covalent.ifn.block.FactoryCableBlockEntity.class).iterator().hasNext()) {
            BlockEntity device = blockEntityOf(n.getOwner());
            FactoryBus bus = FactoryBus.atDevice(device.getLevel(), device.getBlockPos());
            if (bus != null && bus.memberAt(device.getBlockPos()).needsAddress())
                return !bus.locallyAddressable(device.getBlockPos());
        }
        boolean poolSubnet = false;
        for (var connector : grid.getMachines(PoolConnectorBlockEntity.class)) {
            var main = connector.getMainNode().getGrid();
            if (connector.subnet() == grid && main != null && main != grid && addressingEnabled(main)) {
                poolSubnet = true;
                if (connector.admits(n)) return n.getOwner() instanceof FactoryRouterBlockEntity && shouldDeny(n);
            }
        }
        if (poolSubnet) return true;
        return addressingEnabled(grid) && shouldDeny(n);
    }

    public static boolean requiresProtocol(IGridNode node) {
        var owner = node.getOwner();
        if (owner instanceof PoolConnectorBlockEntity connector)
            return connector.getMainNode().getNode() == node && connector.controllerPos() != null;
        return owner instanceof com.covalent.ifn.block.DnsServerBlockEntity || owner instanceof AddressAuthority || owner instanceof FactoryRouterBlockEntity
                || owner instanceof PoolControllerBlockEntity
                || owner instanceof DhcpBlockEntity dhcp && !dhcp.isFactoryModule();
    }

    public static int addressOwners(IGrid grid, int address) {
        Set<BlockEntity> owners = new HashSet<>();
        for (IGridNode node : grid.getNodes()) {
            BlockEntity be = blockEntityOf(node.getOwner());
            if (be == null) {
                continue;
            }
            DeviceAddress other = be.getData(IfnAttachments.DEVICE_ADDRESS);
            if (other.present() && other.address() == address && com.covalent.ifn.net.NetworkIdentity.owner(be,node) == be) {
                owners.add(be);
            }
        }
        return owners.size();
    }

    public static Deny reason(GridNode node) {
        IGrid grid = node.getInternalGrid();
        if (node.getOwner() instanceof FactoryRouterBlockEntity) {
            for (var connector : grid.getMachines(PoolConnectorBlockEntity.class)) {
                if (connector.subnet() == grid && connector.admits(node)) {
                    grid = connector.getMainNode().getGrid();
                    break;
                }
            }
        }
        if (!RootServerDetector.isRootServer(grid)) {
            if (requiresProtocol(node)) return Deny.PROTOCOL_CONFLICT;
            if (!forced) return Deny.NONE;
        }
        BlockEntity owner = blockEntityOf(node.getOwner());
        if (owner instanceof PoolConnectorBlockEntity connector) {
            if (node != connector.getMainNode().getNode() || connector.controllerPos() == null) return Deny.NONE;
            var pool = connector.controller();
            if (pool == null || !connector.inPool() || pool.getMainNode().getGrid() != grid) return Deny.NOT_LEASED;
            return pool.getMainNode().getNode() instanceof GridNode head ? reason(head) : Deny.NO_IP;
        }

        List<AddressAuthority> authorities = authorities(grid);
        if (authorities.isEmpty()) {
            return Deny.NO_AUTHORITY;
        }
        DeviceAddress address = owner == null ? null : com.covalent.ifn.net.NetworkIdentity.owner(owner, node).getData(IfnAttachments.DEVICE_ADDRESS);
        if(owner instanceof com.covalent.ifn.sequence.SequenceMachine member) {
            var core=member.controller();
            if(core!=null && core!=member && core.getMainNode().getGrid()==grid) address=core.getData(IfnAttachments.DEVICE_ADDRESS);
        }
        if (address == null || !address.present()) {
            return Deny.NO_IP;
        }
        boolean conflicted = false;
        for (AddressAuthority authority : authorities) {
            if (!DeviceAddress.sameSubnet(address.address(), authority.subnet(), authority.prefixLength())) {
                continue;
            }
            Integer leased = authority.leases().ipOf(address.mac());
            if (leased != null && leased == address.address()) {
                if (!authority.leases().isConflicted(address.address())) {
                    return Deny.NONE;
                }
                conflicted = true;
            }
        }
        return conflicted ? Deny.CONFLICT : Deny.NOT_LEASED;
    }

    public static List<AddressAuthority> authorities(IGrid grid) {
        List<AddressAuthority> result = new ArrayList<>();
        for (Class<?> type : grid.getMachineClasses()) {
            if (AddressAuthority.class.isAssignableFrom(type)) {
                for (IGridNode node : grid.getMachineNodes(type))
                    result.add((AddressAuthority) node.getOwner());
            }
        }
        return result;
    }

    public static DeviceAddress addressOf(GridNode node) {
        return addressOfOwner(node.getOwner());
    }

    public static DeviceAddress addressOfOwner(Object owner) {
        BlockEntity be = blockEntityOf(owner);
        return be == null ? null : be.getData(IfnAttachments.DEVICE_ADDRESS);
    }

    public static void prune(IGrid grid) {
        List<AddressAuthority> authorities = authorities(grid);
        if (authorities.isEmpty()) {
            return;
        }
        var present = new java.util.HashMap<Long, Integer>();
        visitAddresses(grid, present::put);
        for (var authority : authorities) {
            authority.retain(present.keySet());
        }
        var root = RootServerDetector.findRoot(grid);
        if (root == null) return;
        var excluded = new HashSet<Integer>();
        for (var server : grid.getMachines(DhcpBlockEntity.class))
            if (!server.isFactoryModule()) excluded.addAll(server.config().excluded());
        for (var node : grid.getNodes()) {
            var device = blockEntityOf(node.getOwner());
            if (device == null || !device.hasData(IfnAttachments.DEVICE_ADDRESS)) continue;
            boolean bootstrap = device instanceof DhcpBlockEntity server && !server.isFactoryModule();
            boolean manual = !device.hasData(IfnAttachments.DHCP_LEASE) || !device.getData(IfnAttachments.DHCP_LEASE);
            if (!bootstrap && !manual) continue;
            var address = device.getData(IfnAttachments.DEVICE_ADDRESS);
            if (!address.present() || root.ipOf(address.mac()) != null
                    || !DeviceAddress.sameSubnet(address.address(), root.subnet(), root.prefixLength())) continue;
            if (!device.hasData(IfnAttachments.DHCP_LEASE) && excluded.contains(address.address())) continue;
            root.lease(address.mac(), address.address());
        }
    }

    public static void visitAddresses(IGrid grid, BiConsumer<Long, Integer> visitor) {
        for (IGridNode node : grid.getNodes()) {
            var be = blockEntityOf(node.getOwner());
            if (be == null || be.isRemoved() || !addressEndpoint(node)
                    || com.covalent.ifn.net.NetworkIdentity.owner(be, node) != be) continue;
            DeviceAddress address = be.getData(IfnAttachments.DEVICE_ADDRESS);
            if (address != null && address.present()) {
                visitor.accept(address.mac(), address.address());
            }
        }
        for (var head : grid.getMachines(PoolControllerBlockEntity.class)) {
            for (var connector : head.loadedConnectors()) {
                if (!connector.onlineInPool()) continue;
                for (var remote : connector.subnet().getMachines(FactoryRouterBlockEntity.class)) {
                    var address = remote.getData(IfnAttachments.DEVICE_ADDRESS);
                    if (address.present() && connector.admits(remote.getMainNode().getNode())) {
                        visitor.accept(address.mac(), address.address());
                    }
                }
            }
        }
        for (var player : grid.getPivot().getLevel().getServer().getPlayerList().getPlayers()) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (stack.getItem() instanceof FactoryWirelessTerminal mobile && mobile.getLinkedGrid(stack, player.level(), null) == grid) {
                    var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                    visitor.accept(tag.getLong("mac"), tag.getInt("ip"));
                }
            }
        }
    }

    public static BlockEntity blockEntityOf(Object owner) {
        if (owner instanceof BlockEntity be) {
            return be;
        }
        if (owner instanceof AEBasePart part) {
            return part.getBlockEntity();
        }
        return null;
    }

    private ChannelGate() {
    }
}
