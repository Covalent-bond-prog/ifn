package com.covalent.ifn.workshop;

import appeng.api.inventories.InternalInventory;
import appeng.blockentity.AEBaseInvBlockEntity;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.filter.IAEItemFilter;
import com.covalent.ifn.registry.IfnBlockEntities;
import com.covalent.ifn.registry.IfnItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

public final class RackBlockEntity extends AEBaseInvBlockEntity {
    public static final int UNITS = 8;
    public static final int PASSIVE = 6, LEGACY = 7, LIVE = 8;
    private final AppEngInternalInventory inventory = new AppEngInternalInventory(this, UNITS, 1, new IAEItemFilter() {
        @Override public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
            return fits(slot, stack);
        }
    });
    static long revision;
    private boolean powered, computing;
    @Override public void setRemoved() {
        if (level!=null && !level.isClientSide) revision++;
        super.setRemoved();
    }
    public void computing(boolean value) {
        if (computing != value) { computing = value; markForUpdate(); }
    }
    private int clientFaces;

    public RackBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.RACK.get(), pos, state);
    }
    @Override public AppEngInternalInventory getInternalInventory() { return inventory; }

    public static int height(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        if (stack.getItem() instanceof Platform || stack.getItem() instanceof RackSwitchItem || stack.is(IfnItems.NETWORK_SWITCH.get())) return RackSwitchItem.UNITS;
        return stack.getItem() instanceof BlockItem && !stack.is(IfnItems.RACK.get()) ? 1 : 0;
    }

    public int anchor(int unit) {
        if (unit < 0 || unit >= UNITS) return -1;
        return unit > 0 && height(inventory.getStackInSlot(unit - 1)) == RackSwitchItem.UNITS ? unit - 1 : unit;
    }
    public boolean fits(int unit, ItemStack stack) {
        int size = height(stack);
        if (size == 0 || unit < 0 || unit > UNITS - size || anchor(unit) != unit) return false;
        for (int i = unit; i < unit + size; i++) if (!inventory.getStackInSlot(i).isEmpty()) return false;
        return true;
    }
    public int mount(int unit, ItemStack stack) {
        if (unit < 0 || unit >= UNITS) return -1;
        if (!fits(unit, stack)) {
            if (height(stack) != RackSwitchItem.UNITS || !fits(unit - 1, stack)) return -1;
            unit--;
        }
        inventory.setItemDirect(unit, stack.copyWithCount(1));
        return unit;
    }
    public ItemStack eject(int unit) {
        int slot = anchor(unit);
        return slot < 0 ? ItemStack.EMPTY : inventory.extractItem(slot, 1, false);
    }
    public void setPowered(boolean active) {
        if (powered == active) return;
        powered = active;
        if (switches() != 0) markForUpdate();
    }
    public boolean running(int unit) {
        int slot = anchor(unit);
        return slot >= 0 && (inventory.getStackInSlot(slot).getItem() instanceof Platform ? computing : powered) && height(inventory.getStackInSlot(slot)) == RackSwitchItem.UNITS;
    }
    public int switches() {
        int total = 0;
        for (var stack : inventory) if (!(stack.getItem() instanceof Platform) && height(stack) == RackSwitchItem.UNITS) total++;
        return total;
    }
    public int copperPorts() {
        int total = 0;
        for (var stack : inventory) if (stack.getItem() instanceof RackSwitchItem item) total += item.model().copperPorts;
        return total;
    }
    private int faces(boolean active) {
        int mask = 0;
        for (int i = 0; i < UNITS; i++) {
            var stack = inventory.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            int face = stack.getItem() instanceof RackSwitchItem item ? item.model().ordinal() + 1
                    : stack.is(IfnItems.NETWORK_SWITCH.get()) ? LEGACY : PASSIVE;
            if (stack.getItem() instanceof Platform) face = computing ? 14 : 8;
            else if (active && face != PASSIVE) face |= LIVE;
            mask |= face << (4 * i);
        }
        return mask;
    }
    @Override public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        if (level != null && !level.isClientSide) { revision++; markForUpdate(); }
    }
    @Override protected void writeToStream(RegistryFriendlyByteBuf buf) {
        super.writeToStream(buf);
        buf.writeInt(faces(powered));
    }
    @Override protected boolean readFromStream(RegistryFriendlyByteBuf buf) {
        boolean changed = super.readFromStream(buf);
        int old = clientFaces;
        clientFaces = buf.readInt();
        return changed || old != clientFaces;
    }
    @Override public ModelData getModelData() {
        return super.getModelData().derive().with(SlotFaces.CONTENTS, clientFaces).build();
    }
}
