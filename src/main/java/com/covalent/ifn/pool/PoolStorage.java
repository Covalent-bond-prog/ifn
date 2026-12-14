package com.covalent.ifn.pool;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.storage.MEStorage;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public class PoolStorage implements MEStorage {

    private final PoolControllerBlockEntity controller;

    public PoolStorage(PoolControllerBlockEntity controller) {
        this.controller = controller;
    }


    @Override
    public Component getDescription() {
        return Component.translatable("storage.ifn.pool", controller.boundConnectorCount());
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (MEStorage s : subStorages()) {
            s.getAvailableStacks(out);
        }
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        long remaining = amount;
        for (MEStorage s : subStorages()) {
            if (remaining <= 0) break;
            remaining -= s.insert(what, remaining, mode, source);
        }
        return amount - remaining;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        long extracted = 0;
        for (MEStorage s : subStorages()) {
            if (extracted >= amount) break;
            extracted += s.extract(what, amount - extracted, mode, source);
        }
        return extracted;
    }


    private List<MEStorage> subStorages() {
        List<MEStorage> result = new ArrayList<>();
        Level level = controller.getLevel();
        if (level == null || level.isClientSide) return result;

        var grids = new java.util.HashSet<IGrid>();
        for (var connector : controller.loadedConnectors()) {
            IGrid subnet = connector.subnet();
            if (subnet != null && connector.onlineInPool() && grids.add(subnet)) {
                MEStorage inventory = connector.admittedStorage();
                if (inventory != null) result.add(inventory);
            }
        }
        return result;
    }
}
