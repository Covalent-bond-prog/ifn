package com.covalent.ifn.builder;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import com.covalent.ifn.loom.LoomMachine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class BuilderSupply {
    private final WorkshopBuilder unit;
    private final IActionSource actor;
    private final IGrid main;
    private final MEStorage local;
    final boolean automatic;

    BuilderSupply(ServerLevel level, WorkshopBuilder unit, ServerPlayer player, LoomMachine host, boolean automatic) {
        this.unit = unit;
        this.automatic = automatic;
        actor = IActionSource.ofPlayer(player, host.router());
        main = automatic ? host.mainGrid() : null;
        local = automatic ? host.panel().bus().storage(level) : null;
    }

    ItemStack take(ItemStack wanted) {
        if (!automatic) return unit.extractAlpha(wanted.getItem(), 1, false);
        var key = AEItemKey.of(wanted);
        if (main != null && StorageHelper.poweredExtraction(main.getEnergyService(),
                main.getStorageService().getInventory(), key, 1, actor) == 1) return wanted;
        return local.extract(key, 1, Actionable.MODULATE, actor) == 1 ? wanted : ItemStack.EMPTY;
    }

    ItemStack give(ItemStack stack) {
        if (!automatic) return unit.refundAlpha(stack);
        var key = AEItemKey.of(stack);
        if (main != null) stack.shrink((int)StorageHelper.poweredInsert(main.getEnergyService(),
                main.getStorageService().getInventory(), key, stack.getCount(), actor));
        if (!stack.isEmpty()) stack.shrink((int)local.insert(key, stack.getCount(), Actionable.MODULATE, actor));
        return stack;
    }
}
