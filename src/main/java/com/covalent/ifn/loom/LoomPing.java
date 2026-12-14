package com.covalent.ifn.loom;

import appeng.api.networking.IGrid;

import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.factory.FactoryNumbers;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.pool.PoolControllerBlockEntity;

import net.minecraft.world.level.block.entity.BlockEntity;

import java.io.IOException;
import java.util.*;

public final class LoomPing {
    private LoomPing() {}

    public static int ipv4(String address) throws IOException {
        if (!address.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))
            throw new IOException("E_IP");
        try {
            int ip = DeviceAddress.parse(address);
            if (ip != 0) return ip;
        } catch (IllegalArgumentException invalid) {
        }
        throw new IOException("E_IP");
    }

    public static String probe(LoomMachine local, IGrid grid, int ip) throws IOException {
        String dest = DeviceAddress.text(ip);
        if ((ip >>> 24)==127) return dest + " · loopback";
        if (local != null) {
            var bus = local.panel().bus();
            var matching =
                    bus.members().stream()
                            .filter(m -> m.address() == ip && m.needsAddress())
                            .toList();
            if (matching.size() > 1) throw new IOException("E_IP_CONFLICT · " + dest);
            if (!matching.isEmpty()) {
                var m = matching.getFirst();
                if (bus.stateOf(m.pos()) != FactoryBus.DeviceState.ONLINE
                        || !local.router().getLevel().isLoaded(m.pos()))
                    throw new IOException("E_NO_ROUTE · " + dest);
                if (m.role() == FactoryBus.Role.DEVICE
                        && local.router().getLevel().getBlockEntity(m.pos())
                                instanceof appeng.me.helpers.IGridConnectedBlockEntity device) {
                    var node = device.getMainNode().getNode();
                    if (node != null && !node.isPowered())
                        throw new IOException("E_NO_ROUTE · " + dest);
                }
                return dest + " · LAN · " + m.name();
            }
            if (DeviceAddress.sameSubnet(ip, FactoryNumbers.SUBNET, FactoryNumbers.PREFIX))
                throw new IOException("E_NO_ROUTE · " + dest);
        }
        if (grid == null) throw new IOException("E_NO_NETWORK");
        Set<BlockEntity> owners = new HashSet<>();
        boolean online = false;
        IGrid destination = null;
        for (var segment : com.covalent.ifn.net.NetworkTopology.reachable(grid)) {
            for (var node : segment.getNodes()) {
                if (com.covalent.ifn.net.NetworkTopology.localPort(node)) continue;
                var addr = ChannelGate.addressOfOwner(node.getOwner());
                if (addr == null || !addr.present() || addr.address() != ip) continue;
                owners.add(ChannelGate.blockEntityOf(node.getOwner()));
                destination = segment;
                online |= node.isActive() && !ChannelGate.blocksWork(node);
            }
            for (var pool : segment.getMachines(PoolControllerBlockEntity.class))
                for (var connector : pool.loadedConnectors()) {
                    if (!connector.onlineInPool()) continue;
                    for (var router : connector.subnet().getMachines(FactoryRouterBlockEntity.class)) {
                        var node = router.getMainNode().getNode();
                        if (node == null || !connector.admits(node)) continue;
                        var addr = ChannelGate.addressOfOwner(router);
                        if (addr.present() && addr.address() == ip) {
                            owners.add(router);
                            destination = segment;
                            online |= node.isActive() && !ChannelGate.blocksWork(node);
                        }
                    }
                }
        }
        if (owners.size() > 1) throw new IOException("E_IP_CONFLICT · " + dest);
        if (!online || !com.covalent.ifn.net.NetworkTopology.forward(grid, destination, com.covalent.ifn.net.NetworkIdentity.mac(owners.iterator().next()), ip)) throw new IOException("E_NO_ROUTE · " + dest);
        return dest
                + " · WAN · "
                + owners.iterator().next().getBlockState().getBlock().getName().getString();
    }
}
