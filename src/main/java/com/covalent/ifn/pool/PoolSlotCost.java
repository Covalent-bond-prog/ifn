package com.covalent.ifn.pool;

import appeng.blockentity.crafting.CraftingBlockEntity;
import appeng.me.cluster.IAECluster;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import net.minecraft.core.registries.BuiltInRegistries;

final class PoolSlotCost {
    static int of(IAECluster cluster) {
        String type = cluster.getClass().getName();
        boolean quantum = type.equals("net.pedroksl.advanced_ae.common.cluster.AdvCraftingCPUCluster");
        boolean eco = switch (type) {
            case "cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster",
                 "cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster",
                 "cn.dancingsnow.neoecoae.multiblock.cluster.NEStorageCluster" -> true;
            default -> false;
        };
        if (!(cluster instanceof CraftingCPUCluster) && !quantum && !eco) return 1;
        long slots = 0;
        var parts = cluster.getBlockEntities();
        while (parts.hasNext()) {
            var part = parts.next();
            var id = BuiltInRegistries.BLOCK.getKey(part.getBlockState().getBlock());
            if (quantum) {
                if (!id.toString().equals("advanced_ae:quantum_structure")) slots++;
            } else if (eco && id.getNamespace().equals("neoecoae")) {
                String name = id.getPath();
                if (name.contains("_system_l") || name.endsWith("_network_switch")
                        || name.equals("eco_drive") || name.equals("computation_drive")) slots++;
                else if (name.equals("crafting_pattern_bus")) {
                    try {
                        slots += (int) part.getClass().getMethod("getPatternSlotCount").invoke(part);
                    } catch (ReflectiveOperationException | LinkageError ex) {
                        return Integer.MAX_VALUE;
                    }
                }
            } else if (part instanceof CraftingBlockEntity unit
                    && (unit.getStorageBytes() > 0 || unit.getAcceleratorThreads() > 0)) slots++;
        }
        return (int) Math.clamp(slots, 1L, Integer.MAX_VALUE);
    }

    private PoolSlotCost() {}
}
