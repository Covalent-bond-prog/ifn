package com.covalent.ifn.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "appeng.crafting.execution.ExecutingCraftingJob$TaskProgress")
public interface WorkshopProgressAccess {
    @Accessor("value") long ifn$remaining();
    @Accessor("value") void ifn$remaining(long value);
}
