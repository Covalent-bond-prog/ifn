package com.covalent.ifn.workshop;

import net.minecraft.world.item.Item;

public final class Platform extends Item {
    public final int rate;
    public Platform(int rate) {
        super(new Properties().stacksTo(16));
        this.rate = rate;
    }
}
