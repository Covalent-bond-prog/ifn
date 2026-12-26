package com.covalent.ifn.block;

import appeng.api.inventories.InternalInventory;
import appeng.blockentity.AEBaseInvBlockEntity;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.filter.IAEItemFilter;
import com.covalent.ifn.factory.FactoryNumbers;
import com.covalent.ifn.factory.IFactoryDevice;
import com.covalent.ifn.item.MemoryCardItem;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidType;

public class MemorySlotBlockEntity extends AEBaseInvBlockEntity implements IFactoryDevice {

    public static final int SLOT_COUNT = 4;

    private final AppEngInternalInventory card =
            new AppEngInternalInventory(this, SLOT_COUNT, 1, new MemoryCardFilter());

    private long transferTick = Long.MIN_VALUE;
    private long spentMilliUnits;

    public MemorySlotBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.MEMORY_SLOT.get(), pos, state);
    }

    public AppEngInternalInventory cardInventory() {
        return this.card;
    }

    @Override
    public InternalInventory getInternalInventory() {
        return this.card;
    }

    @Override
    public String factoryDeviceName() {
        return this.getBlockState().getBlock().getName().getString();
    }

    @Override
    public boolean needsFactoryAddress() {
        return true;
    }

    public long capacityBytes() {
        long total = 0L;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (this.card.getStackInSlot(slot).getItem() instanceof MemoryCardItem item) {
                total += item.capacityBytes();
            }
        }
        return total;
    }

    public int ioPerTick() {
        int total = 0;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (this.card.getStackInSlot(slot).getItem() instanceof MemoryCardItem item) {
                total += item.ioPerTick();
            }
        }
        return total;
    }

    public long transferAllowance(long requested, boolean items) {
        long tick = level.getGameTime();
        if (transferTick != tick) {
            transferTick = tick;
            spentMilliUnits = 0;
        }
        long remaining = Math.max(0, (long) ioPerTick() * FluidType.BUCKET_VOLUME - spentMilliUnits);
        return Math.min(requested, items ? remaining / FluidType.BUCKET_VOLUME : remaining);
    }

    public void recordTransfer(long moved, boolean items) {
        spentMilliUnits += items ? moved * FluidType.BUCKET_VOLUME : moved;
    }

    private int clientCards;

    public int cardFaces() {
        int mask = 0;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (card.getStackInSlot(slot).getItem() instanceof MemoryCardItem item) {
                int index = 1 + Long.numberOfTrailingZeros(item.capacityBytes() / 1024) / 2;
                mask |= index << (4 * slot);
            }
        }
        return mask;
    }
    @Override public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        if (level != null && !level.isClientSide) markForUpdate();
    }
    @Override protected void writeToStream(net.minecraft.network.RegistryFriendlyByteBuf buf) {
        super.writeToStream(buf);
        buf.writeShort(cardFaces());
    }
    @Override protected boolean readFromStream(net.minecraft.network.RegistryFriendlyByteBuf buf) {
        boolean changed = super.readFromStream(buf);
        int old = clientCards;
        clientCards = buf.readUnsignedShort();
        return changed || old != clientCards;
    }
    @Override public net.neoforged.neoforge.client.model.data.ModelData getModelData() {
        return super.getModelData().derive().with(com.covalent.ifn.workshop.SlotFaces.CONTENTS, clientCards).build();
    }

    public int cardCount() {
        int count = 0;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (this.card.getStackInSlot(slot).getItem() instanceof MemoryCardItem) {
                count++;
            }
        }
        return count;
    }

    public boolean hasCard() {
        return cardCount() > 0;
    }

    public String tierName() {
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (this.card.getStackInSlot(slot).getItem() instanceof MemoryCardItem item) {
                return cardCount() > 1 ? "× " + cardCount() : item.tier();
            }
        }
        return "-";
    }

    public int totalBytes() {
        return Math.toIntExact(FactoryNumbers.ONBOARD_BYTES + capacityBytes());
    }

    public long usedBytes() {
        if (level == null || level.isClientSide) return 0;
        var panel = com.covalent.ifn.factory.FactoryMultiblock.masterPanel(level, getBlockPos());
        if (panel == null || panel.shape() == null) return 0;
        var shape = panel.shape();
        for (var part : com.covalent.ifn.factory.FactoryPattern.parts(shape.origin(), shape.rotation())) {
            if (level.isLoaded(part) && level.getBlockEntity(part) instanceof FactoryRouterBlockEntity router) {
                try {
                    var machine = com.covalent.ifn.loom.LoomMachine.at(router);
                    return machine.memorySlot() == this ? machine.usedMemory() : 0;
                } catch (java.io.IOException offline) { return 0; }
            }
        }
        return 0;
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        if (!tag.contains("inv") && tag.contains("card")) {
            this.card.readFromNBT(tag, "card", registries);
        }
    }

    private static final class MemoryCardFilter implements IAEItemFilter {
        @Override
        public boolean allowInsert(InternalInventory inventory, int slot, ItemStack stack) {
            return stack.getItem() instanceof MemoryCardItem;
        }
    }
}
