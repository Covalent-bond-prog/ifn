package com.covalent.ifn.net;

import java.util.Set;

public interface AddressAuthority extends appeng.me.helpers.IGridConnectedBlockEntity {
    LeaseTable leases();

    int prefixLength();

    int gatewayOf(int ip);

    int capacity();

    int subnetRaw();

    int subnet();

    void setChanged();

    default boolean lease(long mac, int ip) {
        if (subnet() == 0 || !new Ipv4Subnet(subnet(),prefixLength()).assignable(ip)) return false;
        LeaseTable table = leases();
        boolean alreadyConflicted = table.isConflicted(ip);
        boolean accepted = table.lease(mac, ip, capacity());
        if (!accepted && !alreadyConflicted && table.isConflicted(ip)) {
            com.covalent.ifn.IfnAdvancement.IP_CONFLICT.awardOwner(getMainNode().getNode());
        }
        setChanged();
        return accepted;
    }

    default int availableSubnet() {
        var grid = getMainNode().getGrid();
        if (grid == null) return 0;
        var authorities = com.covalent.ifn.factory.ChannelGate.authorities(grid);
        for (int octet = 1; octet <= 255; octet++) {
            int base = (10 << 24) | (octet << 16);
            boolean overlap = authorities.stream().anyMatch(a -> a != this && a.subnetRaw() != 0 &&
                    DeviceAddress.sameSubnet(a.subnetRaw(), base, Math.min(16, a.prefixLength())));
            if (!overlap) return base;
        }
        return 0;
    }

    void release(long mac);

    int nextFreeAddress();

    void retain(Set<Long> presentMacs);

    default String authorityName() {
        return "authority";
    }

    default String displayName() {
        return switch (authorityName()) {
            case "root" -> "根服务器";
            case "router" -> "路由器";
            case "switch" -> "交换机";
            default -> authorityName();
        };
    }
}
