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
        LeaseTable table = leases();
        boolean alreadyConflicted = table.isConflicted(ip);
        boolean accepted = table.lease(mac, ip, capacity());
        if (!accepted && !alreadyConflicted && table.isConflicted(ip)) {
            com.covalent.ifn.IfnAdvancement.IP_CONFLICT.awardOwner(getMainNode().getNode());
        }
        setChanged();
        return accepted;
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
