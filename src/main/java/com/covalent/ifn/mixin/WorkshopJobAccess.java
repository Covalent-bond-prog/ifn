package com.covalent.ifn.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.crafting.execution.ElapsedTimeTracker;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.inv.ListCraftingInventory;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ExecutingCraftingJob.class)
public interface WorkshopJobAccess {
    @Accessor("tasks") Map<IPatternDetails, ?> ifn$tasks();
    @Accessor("waitingFor") ListCraftingInventory ifn$waiting();
    @Accessor("timeTracker") ElapsedTimeTracker ifn$tracker();
}
