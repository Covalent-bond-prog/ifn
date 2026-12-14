package com.covalent.ifn.item;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.function.BooleanSupplier;

public interface LinkStormTarget {
    boolean ifn$bookHit(DamageSource source, BooleanSupplier hit);

    void ifn$detonate(LivingEntity attacker, int level);
}
