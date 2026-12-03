package com.covalent.ifn.storage;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.ISaveProvider;
import appeng.api.storage.cells.StorageCell;
import com.covalent.ifn.item.FactoryDiskItem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.UUID;

public final class FactoryDiskCell implements StorageCell {

    private final ItemStack stack;
    private final ISaveProvider host;
    private final UUID diskId;
    private final net.minecraft.server.MinecraftServer server;

    public FactoryDiskCell(ItemStack stack, @Nullable ISaveProvider host) {
        this.stack = stack;
        this.host = host;
        var current = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        this.server = host instanceof BlockEntity be && be.getLevel() instanceof ServerLevel world ? world.getServer()
                : host != null && current != null && current.isSameThread() ? current : null;
        UUID existing = FactoryDiskItem.id(stack);
        boolean fresh = existing == null;
        if (existing == null && server != null) {
            existing = FactoryDiskItem.ensureId(stack);
            host.saveChanges();
        }
        this.diskId = existing;
        Path image = image();
        if (image != null && fresh) {
            FactoryVolumes.format(image, capacity());
        }
    }

    public long capacity() {
        return stack.getItem() instanceof FactoryDiskItem item ? item.capacity() : 0L;
    }

    @Nullable
    private Path image() {
        if (diskId == null || server == null) {
            return null;
        }
        return FactoryVolumes.image(server, diskId);
    }

    private long used() {
        Path image = image();
        return image == null ? 0L : FactoryVolumes.used(image);
    }

    public long usedBytes() {
        return used();
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        MEStorage.checkPreconditions(what, amount, mode, source);
        return 0L;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        MEStorage.checkPreconditions(what, amount, mode, source);
        return 0L;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        long used = used();
        if (used > 0) {
            out.add(StorageDataKey.INSTANCE, used);
        }
    }

    @Override
    public Component getDescription() {
        return Component.translatable("ifn.cell.factory_disk");
    }

    @Override
    public CellState getStatus() {
        long used = used();
        if (used <= 0) {
            return CellState.EMPTY;
        }
        return used >= capacity() ? CellState.FULL : CellState.NOT_EMPTY;
    }

    @Override
    public double getIdleDrain() {
        return 0.5;
    }

    @Override
    public void persist() {
        if (host != null) {
            host.saveChanges();
        }
    }
}
