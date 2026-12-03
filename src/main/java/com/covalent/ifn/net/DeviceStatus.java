package com.covalent.ifn.net;

import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.FactoryBus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public enum DeviceStatus {
    OFFLINE("offline"),
    MISSING_UPLINK("no_uplink"),
    NOT_ADDRESSABLE("not_addressable"),
    DUPLICATE("duplicate"),
    PROTOCOL_CONFLICT("protocol_conflict"),
    ONLINE("online");

    private final String key;

    DeviceStatus(String key) {
        this.key = "ifn.state." + key;
    }

    public String key() {
        return key;
    }

    public static Component component(CompoundTag data) {
        return Component.translatable(data.getString("deviceState"));
    }

    public static DeviceStatus of(FactoryBus.DeviceState state) {
        return switch (state) {
            case OFFLINE -> OFFLINE;
            case MISSING_CHANNEL, MISSING_UPLINK -> MISSING_UPLINK;
            case MISSING_ADDRESS -> NOT_ADDRESSABLE;
            case UPLINK_OCCUPIED -> DUPLICATE;
            case ONLINE -> ONLINE;
        };
    }

    public static DeviceStatus of(boolean powered, boolean uplink, boolean needsAddress,
                                  boolean addressed, boolean channel, boolean conflict, ChannelGate.Deny deny) {
        if (!powered) return OFFLINE;
        if (deny == ChannelGate.Deny.PROTOCOL_CONFLICT) return PROTOCOL_CONFLICT;
        if (conflict || deny == ChannelGate.Deny.CONFLICT) return DUPLICATE;
        if (!uplink || deny == ChannelGate.Deny.NO_AUTHORITY) return MISSING_UPLINK;
        if (deny == ChannelGate.Deny.NO_IP || deny == ChannelGate.Deny.NOT_LEASED) return NOT_ADDRESSABLE;
        if (!channel) return MISSING_UPLINK;
        return needsAddress && !addressed ? NOT_ADDRESSABLE : ONLINE;
    }
}
