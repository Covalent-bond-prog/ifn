package com.covalent.ifn.mixin;

import appeng.api.config.Actionable;
import appeng.api.networking.energy.IEnergyService;
import appeng.crafting.execution.CraftingCpuLogic;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.me.service.CraftingService;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import com.covalent.ifn.workshop.WorkshopBridge;
import java.util.LinkedHashSet;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CraftingCpuLogic.class)
public abstract class WorkshopCraftingMixin {
    @Shadow @Final private CraftingCPUCluster cluster;
    @Shadow private ExecutingCraftingJob job;
    @Shadow @Final private ListCraftingInventory inventory;

    @Inject(method = "executeCrafting", at = @At("HEAD"), cancellable = true)
    private void ifn$workshop(int operations, CraftingService service, IEnergyService energy, Level level,
                              CallbackInfoReturnable<Integer> result) {
        if (job == null || operations <= 0 || cluster.getGrid() == null) return;
        var grid = cluster.getGrid();
        var routers = grid.getMachines(FactoryRouterBlockEntity.class);
        var pools = grid.getMachines(PoolControllerBlockEntity.class);
        if (routers.isEmpty() && pools.isEmpty()) return;
        var bridges = new LinkedHashSet<WorkshopBridge>();
        for (var router : routers) if (router.loom().workshops().active()) bridges.add(router.loom().workshops());
        for (var pool : pools) pool.loomPrograms().collectWorkshops(bridges);
        if (bridges.isEmpty()) return;
        var expected = job;
        var access = (WorkshopJobAccess) expected;
        var tasks = access.ifn$tasks().entrySet().iterator();
        while (tasks.hasNext()) {
            var task = tasks.next();
            var progress = (WorkshopProgressAccess) task.getValue();
            long remaining = progress.ifn$remaining();
            if (remaining <= 0) continue;
            var pattern = task.getKey();
            var batch = WorkshopBridge.dispatch(bridges,cluster,pattern,remaining,inventory,access.ifn$waiting(),energy,
                    () -> job == expected && access.ifn$tasks().get(pattern) == progress && progress.ifn$remaining() == remaining);
            if (batch == null) continue;
            if (remaining == batch.count()) tasks.remove();
            else progress.ifn$remaining(remaining - batch.count());
            for (var product : batch.products().entrySet())
                access.ifn$waiting().insert(product.getKey(),product.getValue(),Actionable.MODULATE);
            for (var item : batch.returns().entrySet())
                ((WorkshopTimeAccess) access.ifn$tracker()).ifn$containers(item.getValue(),item.getKey().getType());
            cluster.markDirty();
            result.setReturnValue(1);
            return;
        }
    }
}
