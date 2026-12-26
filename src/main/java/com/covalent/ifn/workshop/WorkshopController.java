package com.covalent.ifn.workshop;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.inventories.InternalInventory;
import appeng.blockentity.AEBaseInvBlockEntity;
import appeng.blockentity.crafting.MolecularAssemblerBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.filter.IAEItemFilter;
import com.covalent.ifn.api.workshop.WorkshopRoom;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.sequence.SequenceMachine;
import com.covalent.ifn.registry.IfnBlockEntities;
import com.covalent.ifn.registry.IfnItems;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import static com.covalent.ifn.workshop.WorkshopBlock.Kind;

public final class WorkshopController extends AEBaseInvBlockEntity implements com.covalent.ifn.factory.IFactoryDevice {
    private final ServiceNode service = new ServiceNode(this);
    private final com.covalent.ifn.sequence.AssemblyService assemblyService = new com.covalent.ifn.sequence.AssemblyService(this);
    public ServiceNode service() { return service; }
    public com.covalent.ifn.sequence.AssemblyService assemblyService() { return assemblyService; }
    @Override public boolean needsFactoryAddress() { return true; }
    @Override public String factoryDeviceName() { return getBlockState().getBlock().getName().getString(); }
    @Override public boolean triggerEvent(int id, int data) {
        if (id == 87 && kind() == Kind.CRAFTING) return assemblyService.motion(data);
        if (id == 88 && kind().service()) return service.pulse(data);
        return super.triggerEvent(id, data);
    }
    @Override public void addAdditionalDrops(net.minecraft.world.level.Level world, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(world, pos, drops);
        service.drops(drops);
        if (kind() == Kind.CRAFTING) assemblyService.drops(drops);
    }
    @Override public void clearContent() {
        super.clearContent();
        service.clear();
        if (kind() == Kind.CRAFTING) assemblyService.clear();
    }
    private final AppEngInternalInventory slots;
    private BlockPos owner;
    private AssemblyBoost assembly = AssemblyBoost.NONE;
    private WorkshopRoom assemblyRoom;
    private long nextThunder;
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
        int size = switch (kind()) { case NETWORK -> 3; case CRAFTING, SIMULATION, PROCESSING, EQUIPMENT, LIGHTNING -> 0; default -> 9; };
        slots = new AppEngInternalInventory(this, size, 1, new IAEItemFilter() {
            @Override public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
                if (kind() == Kind.NETWORK) return stack.is(IfnItems.RANGE_CARD.get());
                if (kind().processing() && slot == 0) return WorkshopRecipe.acceptsDevice(kind(), stack);
                return PatternDetailsHelper.isEncodedPattern(stack);
            }
        });
    }
    @Override public AppEngInternalInventory getInternalInventory() { return slots; }
    public Kind kind() { return ((WorkshopBlock)getBlockState().getBlock()).kind; }
    @Override public void setRemoved() { service.unload(); super.setRemoved(); }
    @Override public void onChunkUnloaded() { service.unload(); super.onChunkUnloaded(); }
    public void bind(FactoryControllerPanelBlockEntity candidate) {
        if (owner != null && owner.compareTo(candidate.getBlockPos()) < 0 && panel() != null) return;
        owner = candidate.getBlockPos();
        if (kind() == Kind.CRAFTING) assemblyRoom=candidate.shape().layout().at(worldPosition);
        if (kind() == Kind.LIGHTNING) {
            var room = candidate.shape().layout().at(worldPosition);
            if (room != null && room.loaded(level)) for (var pos : room.devices())
                if (level.getBlockEntity(pos) instanceof SequenceMachine machine && LightningHall.station(machine))
                    machine.bindWorkshop(worldPosition);
        }
    }

    public boolean lightningReady(SequenceMachine machine) {
        if (kind() != Kind.LIGHTNING || isRemoved() || !LightningHall.station(machine)
                || machine.isRemoved() || machine.getLevel() != level) return false;
        var panel = panel();
        return panel != null && Collections.binarySearch(panel.shape().layout().at(worldPosition).devices(), machine.getBlockPos()) >= 0
                && level.getBlockEntity(machine.getBlockPos()) == machine && panel.power().powered();
    }

    public boolean lightningSoundproof() {
        if (kind() != Kind.LIGHTNING) return false;
        var panel = panel();
        if (panel == null) return false;
        var shape = panel.shape();
        return LightningHall.soundproof(level, shape, shape.layout().at(worldPosition));
    }

    void tickLightning() {
        long now = level.getGameTime();
        if (now < nextThunder) return;
        var panel = panel();
        if (panel == null || !panel.power().powered()) {
            nextThunder = now + 20;
            return;
        }
        var shape = panel.shape();
        var room = shape.layout().at(worldPosition);
        if (LightningHall.soundproof(level,shape,room)) {
            nextThunder = now + 20;
            return;
        }
        nextThunder = now + 80 + level.random.nextInt(61);
        var center = room.min().offset((room.width()+1)/2, room.height()/3, (room.depth()+1)/2);
        level.playSound(null, center, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.BLOCKS,
                1.6F, 0.85F + level.random.nextFloat() * 0.25F);
    }

    public record AssemblyBoost(int assemblers, int speedCards, int machines) {
        public static final AssemblyBoost NONE = new AssemblyBoost(0, 0, 0);
        public static final int MAX_PARALLEL_BONUS = 4;
        public int parallel() { return Math.min(MAX_PARALLEL_BONUS, assemblers); }
        public int speedPercent() { return Math.min(4, speedCards) * 25; }
    }

    private void bindAssembly(WorkshopRoom room) {
        assemblyRoom = room;
        assembly = AssemblyBoost.NONE;
        if (room == null || !room.loaded(level)) return;
        int assemblers = 0, speedCards = 0, machines = 0;
        for (var pos : room.devices()) {
            var device = level.getBlockEntity(pos);
            if (device instanceof MolecularAssemblerBlockEntity assembler) {
                assemblers++;
                speedCards += assembler.getUpgrades().getInstalledUpgrades(AEItems.SPEED_CARD);
            } else if (device instanceof SequenceMachine machine && machine.kind().faces != 0) {
                machine.bindWorkshop(worldPosition);
                if (machine.controller() == machine && insideAssembly(machine.structure())) machines++;
            }
        }
        assembly = new AssemblyBoost(assemblers, speedCards, machines);
    }

    private boolean insideAssembly(List<BlockPos> parts) {
        for (var part : parts) if (!assemblyRoom.contains(part)) return false;
        return !parts.isEmpty();
    }

    AssemblyBoost assembly() { return assembly; }

    public AssemblyBoost boostFor(List<BlockPos> parts) {
        if (assembly.assemblers() == 0 || !insideAssembly(parts)) return AssemblyBoost.NONE;
        var panel = panel();
        return panel != null && panel.power().powered() ? assembly : AssemblyBoost.NONE;
    }
    public FactoryControllerPanelBlockEntity panel() {
        if (owner == null || level == null || !level.isLoaded(owner)
                || !(level.getBlockEntity(owner) instanceof FactoryControllerPanelBlockEntity panel)
                || panel.shape() == null) return null;
        var layout = panel.shape().layout();
        if ((kind().simulated() || kind()==Kind.EQUIPMENT) && layout.rooms().stream().noneMatch(r -> r.type().id().equals(com.covalent.ifn.api.workshop.WorkshopRegistry.NETWORK) && r.loaded(level)
                && r.controllers().stream().anyMatch(p -> level.getBlockEntity(p) instanceof WorkshopController c && c.kind()==Kind.NETWORK && c.panel()==panel))) return null;
        if (kind().inference() && layout.rooms().stream().noneMatch(r -> r.type().id().equals(com.covalent.ifn.api.workshop.WorkshopRegistry.EQUIPMENT)
                && r.loaded(level) && r.controllers().stream().anyMatch(p -> level.getBlockEntity(p) instanceof WorkshopController c
                && c.kind()==Kind.EQUIPMENT && c.panel()==panel))) return null;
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
                if (slot < 0 || kind().processing() && slot == 0) {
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
        return kind().simulated() && slot >= (kind().processing() ? 1 : 0) && slot < slots.size();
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
    private static String amount(appeng.api.stacks.AEKey key, long n) {
        return key.getId() + " ×" + n + (key instanceof appeng.api.stacks.AEFluidKey ? " mB" : "");
    }
    public Inspection inspect(int slot) {
        if (!operatorSlot(slot) || slots.getStackInSlot(slot).isEmpty()) return new Inspection(List.of(), "empty", "");
        if (observations[slot] != null) return observations[slot];
        try {
            var pattern = WorkshopRecipe.decode(this, slots.getStackInSlot(slot));
            var recipe = pattern == null ? null : WorkshopRecipe.preview(pattern, level);
            if (recipe != null) {
                var rows = new java.util.ArrayList<String>();
                recipe.inputs().forEach((k,n) -> rows.add("x" + rows.size() + " " + amount(k,n)));
                recipe.outputs().forEach((k,n) -> rows.add("out " + amount(k,n)));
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
        if (kind().service()) tag.put("service", service.save(registry));
        if (kind() == Kind.CRAFTING) tag.put("assemblyService", assemblyService.save(registry));
        if (kind().simulated()) {
            var programs = new CompoundTag();
            for (int i = 0; i < slots.size(); i++)
                if (sources[i] != null) programs.putString(Integer.toString(i), sources[i]);
            tag.put("solvers", programs);
        }
    }
    @Override public void loadTag(CompoundTag tag, HolderLookup.Provider registry) {
        super.loadTag(tag, registry);
        if (kind().service()) {
            service.load(tag.getCompound("service"), registry);

            if (!tag.contains("service")) for (int i = 0; i < 9; i++)
                service.recover(ItemStack.parseOptional(registry, tag.getCompound("inv").getCompound("item" + i)));
        }
        if (kind() == Kind.CRAFTING) assemblyService.load(tag.getCompound("assemblyService"), registry);
        if (kind().simulated()) {
            var programs = tag.getCompound("solvers");
            for (int i = 0; i < slots.size(); i++) if (operatorSlot(i)) {
                String source = programs.getString(Integer.toString(i));
                install(i, accepted(source) ? source : "");
            }
        }
    }
}
