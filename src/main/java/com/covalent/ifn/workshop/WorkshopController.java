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
import java.util.Arrays;
import java.util.List;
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
    public static final int MAX_LENGTH = 120;
    private static final String DEFAULT_SOLVER = "/os/lib/greedy.ls";
    private final String[] sources = new String[9];
    private final long[] revisions = new long[9];
    private final Inspection[] observations = new Inspection[9];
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
            if (kind() != Kind.NETWORK) {
                if (slot < 0 || kind() == Kind.PROCESSING && slot == 0) {
                    Arrays.fill(observations, null);
                    for (int i = 0; i < revisions.length; i++) revisions[i]++;
                } else {
                    observations[slot] = null;
                    revisions[slot]++;
                }
            }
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
    private boolean operatorSlot(int slot) {
        return kind().simulated() && slot >= (kind() == Kind.PROCESSING ? 1 : 0) && slot < slots.size();
    }
    public static boolean accepted(String path) {
        if (path == null || path.length() > MAX_LENGTH) return false;
        if (path.isBlank() || path.equals("@ls") || path.equals(DEFAULT_SOLVER) || path.equals("/os/lib/descent.ls")) return true;
        if (!path.startsWith("/home/") || !path.endsWith(".ls")) return false;
        try { com.covalent.ifn.loom.LoomVolume.path(path); return true; }
        catch (java.io.IOException invalid) { return false; }
    }
    public String operator(int slot) {
        if (!operatorSlot(slot)) return "";
        return sources[slot] == null ? DEFAULT_SOLVER : sources[slot];
    }
    long revision(int slot) { return revisions[slot]; }
    public boolean setOperator(int slot, String source) {
        if (!operatorSlot(slot) || !accepted(source) || level != null && level.isClientSide) return false;
        String path = source.isBlank() ? DEFAULT_SOLVER : source;
        if (!operator(slot).equals(path)) {
            install(slot, path);
            setChanged();
        }
        return true;
    }
    private void install(int slot, String path) {
        sources[slot] = path.isBlank() ? null : path;
        revisions[slot]++;
        observations[slot] = null;
    }
    public record Inspection(List<String> rows, String status, String detail) {}
    void observe(int slot, List<String> rows, String status, String detail) {
        observations[slot] = new Inspection(rows, status, detail);
    }
    public Inspection inspect(int slot) {
        if (!operatorSlot(slot) || slots.getStackInSlot(slot).isEmpty()) return new Inspection(List.of(), "empty", "");
        if (observations[slot] != null) return observations[slot];
        try {
            var pattern = WorkshopRecipe.decode(this, slots.getStackInSlot(slot));
            var recipe = pattern == null ? null : WorkshopRecipe.preview(pattern, level);
            if (recipe != null) {
                var rows = new java.util.ArrayList<String>();
                recipe.inputs().forEach((k,n) -> rows.add("x" + rows.size() + " " + k.getId() + " ×" + n));
                recipe.outputs().forEach((k,n) -> rows.add("out " + k.getId() + " ×" + n));
                return new Inspection(List.copyOf(rows), "ready", operator(slot));
            }
        } catch (RuntimeException invalid) {}
        return new Inspection(List.of(), "recipe", "");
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
        if (kind().simulated()) {
            var programs = new CompoundTag();
            for (int i = 0; i < slots.size(); i++)
                if (sources[i] != null) programs.putString(Integer.toString(i), sources[i]);
            tag.put("solvers", programs);
        }
    }
    @Override public void loadTag(CompoundTag tag, HolderLookup.Provider registry) {
        super.loadTag(tag, registry);
        if (kind().simulated()) {
            var programs = tag.getCompound("solvers");
            for (int i = 0; i < slots.size(); i++) if (operatorSlot(i)) {
                String source = programs.getString(Integer.toString(i));
                install(i, accepted(source) ? source : "");
            }
        }
    }
}
