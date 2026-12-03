package com.covalent.ifn.item;

import net.minecraft.world.item.Item;

public class MemoryCardItem extends Item {

    private final String tier;
    private final long capacityBytes;
    private final int ioPerTick;

    public MemoryCardItem(String tier, long capacityBytes, int ioPerTick, Properties properties) {
        super(properties);
        this.tier = tier;
        this.capacityBytes = capacityBytes;
        this.ioPerTick = ioPerTick;
    }

    public String tier() {
        return tier;
    }

    public long capacityBytes() {
        return capacityBytes;
    }

    public int ioPerTick() {
        return ioPerTick;
    }
}
