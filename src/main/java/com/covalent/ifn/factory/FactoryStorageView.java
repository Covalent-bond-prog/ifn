package com.covalent.ifn.factory;

import appeng.api.config.Actionable;
import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

public final class FactoryStorageView implements MEStorage {

    private final IChestOrDrive drive;

    private FactoryStorageView(IChestOrDrive drive) {
        this.drive = drive;
    }

    public static MEStorage of(Level level, BlockPos anyPart) {
        return new FactoryStorageView(findDrive(level, anyPart));
    }

    private static IChestOrDrive findDrive(Level level, BlockPos anyPart) {
        FactoryControllerPanelBlockEntity panel = FactoryMultiblock.masterPanel(level, anyPart);
        if (panel == null || panel.shape() == null) {
            return null;
        }
        FactoryShape shape = panel.shape();
        List<BlockPos> parts = FactoryPattern.parts(shape.origin(), shape.rotation());
        for (BlockPos part : parts) {
            BlockEntity be = level.getBlockEntity(part);
            if (be instanceof IChestOrDrive drive) {
                return drive;
            }
        }
        return null;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        if (drive == null) {
            return;
        }
        for (int i = 0; i < drive.getCellCount(); i++) {
            MEStorage cell = drive.getCellInventory(i);
            if (cell != null) {
                cell.getAvailableStacks(out);
            }
        }
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        MEStorage.checkPreconditions(what, amount, mode, source);
        if (drive == null) {
            return 0L;
        }
        long remaining = amount;
        long moved = 0L;
        for (int i = 0; i < drive.getCellCount() && remaining > 0; i++) {
            MEStorage cell = drive.getCellInventory(i);
            if (cell == null) {
                continue;
            }
            long step = cell.insert(what, remaining, mode, source);
            if (step > 0) {
                moved += step;
                remaining -= step;
            }
        }
        return moved;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        MEStorage.checkPreconditions(what, amount, mode, source);
        if (drive == null) {
            return 0L;
        }
        long remaining = amount;
        long moved = 0L;
        for (int i = 0; i < drive.getCellCount() && remaining > 0; i++) {
            MEStorage cell = drive.getCellInventory(i);
            if (cell == null) {
                continue;
            }
            long step = cell.extract(what, remaining, mode, source);
            if (step > 0) {
                moved += step;
                remaining -= step;
            }
        }
        return moved;
    }

    @Override
    public Component getDescription() {
        return Component.translatable("ifn.terminal.factory");
    }
}
