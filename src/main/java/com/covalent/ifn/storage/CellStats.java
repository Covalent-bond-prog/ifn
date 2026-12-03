package com.covalent.ifn.storage;

import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.cells.StorageCell;
import appeng.me.cells.BasicCellInventory;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Method;

public final class CellStats {

    public static final CellStats EMPTY = new CellStats(0L, 0L, 0, 0, 0, 0L);

    public final long totalBytes;
    public final long usedBytes;
    public final int slots;
    public final int usedSlots;
    public final int factoryDisks;
    public final long amount;

    private CellStats(long totalBytes, long usedBytes, int slots, int usedSlots, int factoryDisks, long amount) {
        this.totalBytes = totalBytes;
        this.usedBytes = usedBytes;
        this.slots = slots;
        this.usedSlots = usedSlots;
        this.factoryDisks = factoryDisks;
        this.amount = amount;
    }

    public boolean hasBytes() {
        return totalBytes > 0L;
    }

    public static CellStats of(IChestOrDrive drive) {
        if (drive == null) {
            return EMPTY;
        }
        long total = 0L;
        long used = 0L;
        long amount = 0L;
        int usedSlots = 0;
        int factoryDisks = 0;
        for (int slot = 0; slot < drive.getCellCount(); slot++) {
            StorageCell cell = drive.getOriginalCellInventory(slot);
            if (cell == null) {
                continue;
            }
            usedSlots++;
            if (cell instanceof BasicCellInventory basic) {
                total += Math.max(0L, basic.getTotalBytes());
                used += Math.max(0L, basic.getUsedBytes());
            } else if (cell instanceof FactoryDiskCell disk) {
                total += Math.max(0L, disk.capacity());
                used += Math.max(0L, disk.usedBytes());
                factoryDisks++;
            } else {
                KeyCounter counter = new KeyCounter();
                cell.getAvailableStacks(counter);
                for (var entry : counter) {
                    amount += entry.getLongValue();
                }
            }
        }
        return new CellStats(total, used, drive.getCellCount(), usedSlots, factoryDisks, amount);
    }

    public static CellStats ofNeoEco(BlockEntity blockEntity) {
        if (blockEntity == null || !blockEntity.getClass().getName().startsWith("cn.dancingsnow.neoecoae.")) {
            return null;
        }
        try {
            Method getCell = blockEntity.getClass().getMethod("getCellInventory");
            Object cell = getCell.invoke(blockEntity);
            if (!(cell instanceof StorageCell)) {
                return new CellStats(0L, 0L, 1, 0, 0, 0L);
            }
            long total = readLong(cell, "getTotalBytes");
            long used = readLong(cell, "getUsedBytes");
            if (total < 0L || used < 0L) {
                return null;
            }
            return new CellStats(total, used, 1, 1, 0, 0L);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private static long readLong(Object target, String method) throws ReflectiveOperationException {
        try {
            return invokeLong(target.getClass().getMethod(method), target);
        } catch (NoSuchMethodException | IllegalAccessException first) {
            Class<?> face = Class.forName("cn.dancingsnow.neoecoae.api.storage.IECOStorageCell");
            if (face.isInstance(target)) {
                return invokeLong(face.getMethod(method), target);
            }
            throw first;
        }
    }

    private static long invokeLong(Method method, Object target) throws ReflectiveOperationException {
        Object value = method.invoke(target);
        return value instanceof Number number ? number.longValue() : -1L;
    }
}
