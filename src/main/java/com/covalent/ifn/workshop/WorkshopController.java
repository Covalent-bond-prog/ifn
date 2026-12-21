package com.covalent.ifn.workshop;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.inventories.InternalInventory;
import appeng.blockentity.AEBaseInvBlockEntity;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.filter.IAEItemFilter;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.registry.IfnBlockEntities;
import com.covalent.ifn.registry.IfnItems;
import java.math.BigInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import static com.covalent.ifn.workshop.WorkshopBlock.Kind;

public final class WorkshopController extends AEBaseInvBlockEntity {
    private final AppEngInternalInventory slots;
    private BlockPos owner;
    private int clientCards;
    private int bits = 1;
    private long tick = Long.MIN_VALUE;
    private BigInteger spent = BigInteger.ZERO;
    private BigInteger lastBatch = BigInteger.ZERO;
    private int published;

    public WorkshopController(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.WORKSHOP.get(), pos, state);
        slots = new AppEngInternalInventory(this, kind() == Kind.NETWORK ? 3 : 9, 1, new IAEItemFilter() {
            @Override public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
                if (kind() == Kind.NETWORK) return stack.is(IfnItems.RANGE_CARD.get());
                if (kind() == Kind.PROCESSING && slot == 0) return stack.getItem() instanceof BlockItem;
                return PatternDetailsHelper.isEncodedPattern(stack);
            }
        });
    }
    @Override public AppEngInternalInventory getInternalInventory() { return slots; }
    public Kind kind() { return ((WorkshopBlock)getBlockState().getBlock()).kind; }
    public void bind(FactoryControllerPanelBlockEntity candidate) {
        if (owner != null && owner.compareTo(candidate.getBlockPos()) < 0 && panel() != null) return;
        owner = candidate.getBlockPos();
    }
    public FactoryControllerPanelBlockEntity panel() {
        if (owner == null || level == null || !level.isLoaded(owner)
                || !(level.getBlockEntity(owner) instanceof FactoryControllerPanelBlockEntity panel)
                || panel.shape() == null) return null;
        var layout = panel.shape().layout();
        if (kind().simulated() && layout.rooms().stream().noneMatch(r -> r.type().id().equals(com.covalent.ifn.api.workshop.WorkshopRegistry.NETWORK) && r.loaded(level)
                && r.controllers().stream().anyMatch(p -> level.getBlockEntity(p) instanceof WorkshopController c && c.kind()==Kind.NETWORK && c.panel()==panel))) return null;
        var room = layout.at(worldPosition);
        return room != null && room.type().controller() == getBlockState().getBlock() && room.loaded(level) ? panel : null;
    }
    public int cards() {
        if (kind() != Kind.NETWORK) return 0;
        if (level != null && level.isClientSide) return clientCards;
        int count = 0;
        for (var stack : slots) if (stack.is(IfnItems.RANGE_CARD.get())) count++;
        return count;
    }
    @Override public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        if (level != null && !level.isClientSide) {
            if (kind() == Kind.NETWORK) markForUpdate();
            setChanged();
        }
    }
    @Override protected void writeToStream(RegistryFriendlyByteBuf buf) {
        super.writeToStream(buf);
        buf.writeByte(cards());
    }
    @Override protected boolean readFromStream(RegistryFriendlyByteBuf buf) {
        boolean changed = super.readFromStream(buf);
        int before = clientCards;
        clientCards = buf.readUnsignedByte();
        return changed || before != clientCards;
    }
    public int bits() { return bits; }
    public void tune() {
        if (!kind().simulated()) return;
        bits = bits == 8 ? 1 : bits * 2;
        setChanged();
    }
    public void published(int count) { published = count; }
    public int published() { return published; }
    public BigInteger lastBatch() { return lastBatch; }
    public BigInteger remaining(int assemblers) {
        if (tick != level.getGameTime()) { spent = BigInteger.ZERO; tick = level.getGameTime(); }
        var cap = kind().simulated() ? WorkshopMath.U64 : BigInteger.valueOf(assemblers);
        return cap.subtract(spent).max(BigInteger.ZERO);
    }
    public void account(long quantity) {
        lastBatch = BigInteger.valueOf(quantity);
        spent = spent.add(lastBatch);
    }
    @Override public void saveAdditional(CompoundTag tag, HolderLookup.Provider registry) {
        super.saveAdditional(tag, registry);
        tag.putInt("bits", bits);
    }
    @Override public void loadTag(CompoundTag tag, HolderLookup.Provider registry) {
        super.loadTag(tag, registry);
        bits = switch (tag.getInt("bits")) { case 2,4,8 -> tag.getInt("bits"); default -> 1; };
    }
}
