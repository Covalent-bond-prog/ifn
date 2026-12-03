package com.covalent.ifn.loom;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.*;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.io.IOException;
import java.util.concurrent.Future;

public record LoomPlanner(IGrid grid, String backend, Future<ICraftingPlan> result) {
    public static LoomPlanner begin(Level level, IGrid grid, IActionSource source, AEKey target, long amount) throws IOException {
        if (grid==null) throw new IOException("E_NO_NETWORK");
        if (amount<=0) throw new IOException("E_RANGE");
        String backend="AE2";
        var strategy=CalculationStrategy.REPORT_MISSING_ITEMS;
        if (ModList.get().isLoaded("neoecoae")) {
            try {
                var settingsClass=Class.forName("cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings");
                Object settings=settingsClass.getMethod("of",IGrid.class).invoke(null,grid);
                boolean fast=settings!=null && (boolean)settingsClass.getMethod("neoecoae$isFastPlannerEnabled").invoke(settings);
                boolean eligible=fast && (boolean)settingsClass.getMethod("neoecoae$hasComputationHost",IActionSource.class).invoke(settings,source);
                if (eligible) {
                    var optionsClass=Class.forName("cn.dancingsnow.neoecoae.api.me.planning.ECOPlannerOptions");
                    Object options=optionsClass.getMethod("from",settingsClass).invoke(null,settings);
                    var service=Class.forName("cn.dancingsnow.neoecoae.crafting.planner.ECOPlanningService");
                    @SuppressWarnings("unchecked")
                    var future=(Future<ICraftingPlan>)service.getMethod("begin",Level.class,IGrid.class,IActionSource.class,
                            AEKey.class,long.class,CalculationStrategy.class,optionsClass).invoke(null,level,grid,source,target,amount,strategy,options);
                    return new LoomPlanner(grid,"Neo ECO",future);
                }
                backend += fast ? " (no eligible ECO host)" : " (ECO fast planner off)";
            } catch (ReflectiveOperationException | LinkageError ex) {
                throw new IOException("E_ECO_PLANNER_API: "+ex.getClass().getSimpleName(),ex);
            }
        }
        var anchor = grid.getPivot();
        var requester = new ICraftingSimulationRequester() {
            public IActionSource getActionSource() { return source; }
            public appeng.api.networking.IGridNode getGridNode() { return anchor; }
        };
        return new LoomPlanner(grid,backend,grid.getCraftingService().beginCraftingCalculation(level,requester,target,amount,strategy));
    }
}
