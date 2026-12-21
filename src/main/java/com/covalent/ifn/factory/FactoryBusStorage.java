package com.covalent.ifn.factory;

import appeng.api.config.Actionable;
import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class FactoryBusStorage implements MEStorage {

    private final List<IChestOrDrive> drives;

    public FactoryBusStorage(List<IChestOrDrive> drives) {
        this.drives = List.copyOf(drives);
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (IChestOrDrive drive : drives) {
            if (drive instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) continue;
            for (int slot = 0; slot < drive.getCellCount(); slot++) {
                MEStorage cell = drive.getCellInventory(slot);
                if (cell != null) {
                    cell.getAvailableStacks(out);
                }
            }
        }
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        MEStorage.checkPreconditions(what, amount, mode, source);
        long remaining = amount;
        long moved = 0L;
        for (IChestOrDrive drive : drives) {
            if (drive instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) continue;
            for (int slot = 0; slot < drive.getCellCount() && remaining > 0; slot++) {
                MEStorage cell = drive.getCellInventory(slot);
                if (cell == null) {
                    continue;
                }
                long step = cell.insert(what, remaining, mode, source);
                if (step > 0) {
                    moved += step;
                    remaining -= step;
                }
            }
            if (remaining <= 0) {
                break;
            }
        }
        return moved;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        MEStorage.checkPreconditions(what, amount, mode, source);
        long remaining = amount;
        long moved = 0L;
        for (IChestOrDrive drive : drives) {
            if (drive instanceof net.minecraft.world.level.block.entity.BlockEntity be && be.isRemoved()) continue;
            for (int slot = 0; slot < drive.getCellCount() && remaining > 0; slot++) {
                MEStorage cell = drive.getCellInventory(slot);
                if (cell == null) {
                    continue;
                }
                long step = cell.extract(what, remaining, mode, source);
                if (step > 0) {
                    moved += step;
                    remaining -= step;
                }
            }
            if (remaining <= 0) {
                break;
            }
        }
        return moved;
    }

    @Override
    public Component getDescription() {
        return Component.translatable("storage.ifn.factory_bus");
    }
}
