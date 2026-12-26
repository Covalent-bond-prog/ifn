package com.covalent.ifn.mixin;

import appeng.api.stacks.AEKeyType;
import appeng.crafting.execution.ElapsedTimeTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ElapsedTimeTracker.class)
public interface WorkshopTimeAccess {
    @Invoker("addMaxItems") void ifn$containers(long count, AEKeyType type);
}
