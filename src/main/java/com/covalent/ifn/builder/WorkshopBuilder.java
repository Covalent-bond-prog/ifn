package com.covalent.ifn.builder;

import appeng.api.networking.GridFlags;
import appeng.api.orientation.BlockOrientation;
import appeng.block.IOwnerAwareBlockEntity;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import com.covalent.ifn.block.FactoryCableBlock;
import com.covalent.ifn.block.FactoryCableBlockEntity;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.factory.FactoryFloorScan;
import com.covalent.ifn.factory.FactoryPattern;
import com.covalent.ifn.factory.FactoryShape;
import com.covalent.ifn.factory.IFactoryDevice;
import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.registry.IfnBlockEntities;
import com.covalent.ifn.registry.IfnBlocks;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

public final class WorkshopBuilder extends AENetworkedBlockEntity implements IFactoryDevice {
    private static final int CHECKS = 128;
    private String blueprint = WorkshopPlan.names().getFirst();
    private String status = "idle";
    private boolean automatic, running;
    private int progress, total, checked;
    private UUID factory;
    private GameProfile operator;
    private Direction startedFacing;
    private BlockPos target;
    private WorkshopPlan plan;
    private long retryAt;
    private ItemStack pendingReturn = ItemStack.EMPTY;
    private boolean returnToNetwork;
    private final BuilderStock alpha = new BuilderStock();

    public boolean acceptsMaterial(Item item) { return WorkshopPlan.accepts(item); }
    public int stock(Item item) { return alpha.count(item); }
    public ItemStack insertAlpha(ItemStack stack, boolean simulate) {
        if (automatic || isRemoved() || level == null || level.isClientSide) return stack;
        return deposit(stack, simulate);
    }
    ItemStack refundAlpha(ItemStack stack) { return deposit(stack, false); }
    private ItemStack deposit(ItemStack stack, boolean simulate) {
        var remainder = alpha.insert(stack, simulate);
        if (!simulate && remainder.getCount() < stack.getCount()) {
            retryAt = 0;
            setChanged();
        }
        return remainder;
    }
    public ItemStack extractAlpha(Item item, int amount, boolean simulate) {
        if (isRemoved() || level == null || level.isClientSide) return ItemStack.EMPTY;
        var taken = alpha.extract(item, amount, simulate);
        if (!simulate && !taken.isEmpty()) {
            retryAt = 0;
            setChanged();
        }
        return taken;
    }

    public WorkshopBuilder(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.WORKSHOP_BUILDER.get(), pos, state);
        getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL).setIdlePowerUsage(1).setVisualRepresentation(state.getBlock());
    }
    @Override public String factoryDeviceName() { return getBlockState().getBlock().getName().getString(); }
    @Override public boolean needsFactoryAddress() { return true; }
    public boolean automatic() { return automatic; }
    public void setAutomatic(boolean enabled) {
        if (level == null || level.isClientSide || automatic == enabled) return;
        automatic = enabled;
        retryAt = 0;
        sync();
    }
    public boolean running() { return running; }
    public String status() { return pendingReturn.isEmpty() ? status : "returning"; }
    public String blueprint() { return blueprint; }
    public int progress() { return progress; }
    public int total() { return total; }
    public Direction facing() { return getFront(); }
    public int width() { return WorkshopPlan.width(blueprint); }
    public int depth() { return WorkshopPlan.depth(blueprint); }
    public int height() { return WorkshopPlan.height(blueprint); }
    public BlockPos target() { return running && target != null ? target : worldPosition; }
    public int layer() { return running ? target().getY() - worldPosition.getY() + 2 : 0; }
    private BlockPos near() {
        return worldPosition.below().relative(facing().getOpposite()).relative(facing().getCounterClockWise(), 1 - width()/2);
    }
    private BlockPos far() {
        return near().relative(facing().getOpposite(), depth()-1).relative(facing().getCounterClockWise(), width()-1)
                .above(height()-1);
    }
    public BlockPos minCorner() { return BlockPos.min(near(), far()); }
    public BlockPos maxCorner() { return BlockPos.max(near(), far()); }

    private Direction portSide() {
        if (level != null) for (var side : Direction.values()) {
            var pos = worldPosition.relative(side);
            if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof FactoryCableBlock) return side;
        }
        return null;
    }
    @Override public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        var side = portSide();
        return side == null ? Set.of() : Set.of(side);
    }
    void refreshPort() { onGridConnectableSidesChanged(); }
    @Override public void onReady() {
        refreshPort();
        super.onReady();
    }

    private LoomMachine machine() {
        if (!(level instanceof ServerLevel) || isRemoved() || !getMainNode().isActive()) return null;
        var side = portSide();
        if (side == null) return null;
        var port = worldPosition.relative(side);
        if (!(level.getBlockEntity(port) instanceof FactoryCableBlockEntity cable)
                || cable.getMainNode().getGrid() != getMainNode().getGrid()) return null;
        var controller = cable.controllerPos();
        if (controller == null || !level.isLoaded(controller)
                || !(level.getBlockEntity(controller) instanceof FactoryControllerPanelBlockEntity panel)
                || !panel.master() || !panel.formed() || panel.machine() == null) return null;
        var shape = panel.shape();
        if (shape == null || !FactoryBus.inside(worldPosition, shape) || !FactoryBus.inside(port, shape)
                || worldPosition.getY() != shape.floorMin().getY() + 1
                || !FactoryFloorScan.floor(level, worldPosition.below())) return null;
        var parts = FactoryPattern.parts(shape.origin(), shape.rotation());
        for (var part : parts) if (!level.isLoaded(part)) return null;
        for (int i : new int[]{0, 3}) {
            if (!(level.getBlockEntity(parts.get(i)) instanceof FactoryRouterBlockEntity router)) continue;
            try {
                var host = LoomMachine.at(router);
                if (host.panel() != panel || !panel.power().powered()) return null;
                var bus = panel.bus();
                var member = bus.memberAt(worldPosition);
                return member != null && member.needsAddress() && member.channels() == 1 && bus.locallyAddressable(member)
                        && bus.connected(port) ? host : null;
            } catch (IOException offline) { return null; }
        }
        return null;
    }
    public boolean online(LoomMachine host) { return host != null && host.equals(machine()); }
    private static boolean authorized(LoomMachine host, UUID id) {
        try { return host.canWrite(id); }
        catch (IOException denied) { return false; }
    }
    private void sync() {
        setChanged();
        markForClientUpdate();
    }
    private void show(ServerPlayer player, String message) {
        if (player == null || player.connection == null) return;
        Component material = message.equals("returning") ? pendingReturn.getHoverName()
                : message.equals("materials") && plan != null && progress < total
                ? plan.steps().get(progress).state().getBlock().getName() : Component.translatable("gui.ifn.builder.none");
        Component title = blueprint.equals("lightning_quiet") ? Component.translatable("gui.ifn.builder.lightning_quiet")
                : WorkshopPlan.controller(blueprint).getName();
        player.displayClientMessage(Component.translatable("gui.ifn.builder.info", title,
                progress, total, Component.translatable("gui.ifn.builder." + message), material,
                Component.translatable("gui.ifn.builder." + (automatic ? "auto" : "manual"))), true);
    }

    public void interact(ServerPlayer player, boolean cycle) {
        if (level != player.serverLevel() || !player.mayBuild() || player.isSpectator()
                || !level.mayInteract(player, worldPosition)) { show(player, "permission"); return; }

        if (running && !cycle && player.getUUID().equals(operator.getId())) { stop("paused"); show(player, status); return; }
        var host = machine();
        if (host == null) { show(player, "offline"); return; }
        if (!authorized(host, player.getUUID())) { show(player, "permission"); return; }
        if (running) {
            if (!cycle) stop("paused");
        } else if (cycle) {
            var names = WorkshopPlan.names();
            blueprint = names.get((names.indexOf(blueprint) + 1) % names.size());
            progress = total = 0;
            status = "idle";
            sync();
        } else {
            if (startedFacing != facing() || !host.panel().machine().equals(factory) || status.equals("complete"))
                progress = 0;
            factory = host.panel().machine();
            operator = player.getGameProfile();
            startedFacing = facing();
            running = true;
            prepare();
            sync();
        }
        show(player, status());
    }

    private void prepare() {
        plan = WorkshopPlan.create(blueprint, worldPosition, startedFacing);
        total = plan.steps().size();
        progress = Math.clamp(progress, 0, total);
        checked = 0;
        target = plan.minCorner();
        retryAt = 0;
        status = "checking";
    }
    private void stop(String reason) {
        running = false;
        status = reason;
        plan = null;
        sync();
    }
    private void suspend(String reason) {
        retryAt = level.getGameTime() + 10;
        if (!status.equals(reason)) {
            status = reason;
            sync();
        }
    }
    private boolean within(FactoryShape shape) {
        var low = plan.minCorner();
        var high = plan.maxCorner();
        var floor = shape.floorMin();

        boolean tallHall = blueprint.equals("equipment") || blueprint.equals("craft") || blueprint.equals("process");
        return low.getY() == floor.getY() && low.getX() >= floor.getX() && low.getZ() >= floor.getZ()
                && high.getX() < floor.getX() + shape.floorSide() && high.getZ() < floor.getZ() + shape.floorSide()
                && (tallHall || high.getY() <= floor.getY() + shape.height())
                && level.isInWorldBounds(low) && level.isInWorldBounds(high)
                && level.getWorldBorder().isWithinBounds(low) && level.getWorldBorder().isWithinBounds(high);
    }
    private boolean loaded(ServerLevel server) {

        var min = plan.minCorner().offset(-1, 0, -1);
        var max = plan.maxCorner().offset(1, 0, 1);
        for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++)
            for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++)
                if (server.getChunkSource().getChunkNow(x, z) == null) return false;
        return true;
    }

    void tick() {
        if (!(level instanceof ServerLevel server)) return;
        if (!getMainNode().isActive() && (level.getGameTime() + worldPosition.hashCode()) % 80 == 0) refreshPort();
        if ((!running && pendingReturn.isEmpty()) || level.getGameTime() < retryAt) return;
        String previous = status();
        if (!pendingReturn.isEmpty()) retryReturn(server);
        else advance(server);
        if (!status().equals(previous) && operator != null)
            show(server.getServer().getPlayerList().getPlayer(operator.getId()), status());
    }

    private ServerPlayer player(ServerLevel server) {
        var player = server.getServer().getPlayerList().getPlayer(operator.getId());
        return player == null || player.serverLevel() != server ? FakePlayerFactory.get(server, operator) : player;
    }

    private void retryReturn(ServerLevel server) {
        retryAt = level.getGameTime() + 10;
        var host = machine();
        if (host == null || operator == null || !host.panel().machine().equals(factory)) return;
        var player = player(server);
        if (!player.mayBuild() || player.isSpectator() || !server.mayInteract(player, worldPosition)) return;
        var supply = new BuilderSupply(server, this, player, host, returnToNetwork);
        int count = pendingReturn.getCount();
        pendingReturn = supply.give(pendingReturn);
        if (pendingReturn.isEmpty()) retryAt = 0;
        if (pendingReturn.getCount() != count) sync();
    }

    private void refund(BuilderSupply supply, ItemStack stack) {
        returnToNetwork = supply.automatic;
        pendingReturn = supply.give(stack);
        if (pendingReturn.isEmpty()) return;

        if (isRemoved()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), pendingReturn);
            pendingReturn = ItemStack.EMPTY;
            return;
        }
        retryAt = level.getGameTime() + 10;
        sync();
    }

    private void advance(ServerLevel server) {
        if (startedFacing != facing()) { stop("paused"); return; }
        var host = machine();
        if (host == null) { suspend("offline"); return; }
        if (!factory.equals(host.panel().machine())) { stop("permission"); return; }
        if (plan == null) {
            if (!authorized(host, operator.getId())) { stop("permission"); return; }
            prepare();
        }
        if (!within(host.panel().shape())) { stop("bounds"); return; }
        if (!loaded(server)) { suspend("unloaded"); return; }
        var player = player(server);
        if (!player.mayBuild() || player.isSpectator() || !server.mayInteract(player, worldPosition)) {
            stop("permission");
            return;
        }
        if (checked < total) {
            boolean verifying = progress == total;
            int limit = Math.min(total, checked + CHECKS);
            while (checked < limit) {
                var step = plan.steps().get(checked);
                target = step.pos();
                if (!matches(step)) {
                    if (verifying) {
                        progress = checked;
                        stop("incomplete");
                        return;
                    }
                    if (!available(step)) { stop("blocked"); return; }
                    if (checked < progress) progress = checked;
                }
                checked++;
            }
            if (verifying && checked == total) {
                host.panel().invalidateBus();
                stop("complete");
            } else update(verifying ? "verifying" : "checking");
            return;
        }
        BuilderSupply supply = null;

        int placements = plan.width() * plan.depth() <= 128 ? 2 : 4;
        int limit = Math.min(total, progress + placements);
        while (progress < limit) {
            var step = plan.steps().get(progress);
            target = step.pos();
            if (!matches(step)) {
                if (!available(step)) { stop("blocked"); return; }
                if (supply == null) supply = new BuilderSupply(server, this, player, host, automatic);
                if (!place(step, player, supply)) return;
            }
            progress++;
            if (!pendingReturn.isEmpty()) break;
        }

        if (progress == total) checked = 0;
        update(progress == total ? "verifying" : "running");
    }
    private void update(String next) {
        boolean changed = !status.equals(next);
        status = next;
        setChanged();
        if (changed || level.getGameTime() % 4 == 0) markForClientUpdate();
    }

    private static boolean matches(BlockState current, BlockState desired) {
        if (!current.is(desired.getBlock())) return false;
        if (desired.hasProperty(HORIZONTAL_FACING) && current.getValue(HORIZONTAL_FACING) != desired.getValue(HORIZONTAL_FACING))
            return false;
        return !desired.hasProperty(DOOR_HINGE) || current.getValue(DOOR_HINGE) == desired.getValue(DOOR_HINGE)
                && current.getValue(DOUBLE_BLOCK_HALF) == desired.getValue(DOUBLE_BLOCK_HALF);
    }
    private boolean matches(WorkshopPlan.Step step) {
        return matches(level.getBlockState(step.pos()), step.state())
                && (!step.door() || matches(level.getBlockState(step.upper()), step.upperState()));
    }
    private boolean available(WorkshopPlan.Step step) {
        var current = level.getBlockState(step.pos());
        if (step.pos().getY() == plan.minCorner().getY() && step.state().is(IfnBlocks.WORKSHOP_FLOOR.get()))
            return current.is(IfnBlocks.FACTORY_FLOOR.get());
        return current.isAir() && (!step.door() || level.getBlockState(step.upper()).isAir());
    }

    private boolean place(WorkshopPlan.Step step, ServerPlayer player, BuilderSupply supply) {
        var pos = step.pos();
        var wanted = new ItemStack(step.state().getBlock());
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, Direction.UP, wanted)
                || step.door() && (!level.mayInteract(player, step.upper()) || !player.mayUseItemAt(step.upper(), Direction.UP, wanted))) {
            stop("permission");
            return false;
        }
        var old = level.getBlockState(pos);
        if (old.isAir() && (!level.isUnobstructed(step.state(), pos, CollisionContext.empty())
                || step.door() && !level.isUnobstructed(step.upperState(), step.upper(), CollisionContext.empty()))) {
            stop("blocked");
            return false;
        }
        var taken = wanted.isEmpty() ? ItemStack.EMPTY : supply.take(wanted);
        if (taken.isEmpty()) { suspend("materials"); return false; }
        if (taken.getCount() != 1 || !ItemStack.isSameItemSameComponents(taken, wanted)) {
            refund(supply, taken);
            suspend("materials");
            return false;
        }
        boolean committed = false;
        try {
            if (!old.isAir() && NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, old, player)).isCanceled()) {
                stop("permission");
                return false;
            }
            if (isRemoved() || !available(step)) { stop("blocked"); return false; }
            var lower = BlockSnapshot.create(level.dimension(), level, pos);
            var upper = step.door() ? BlockSnapshot.create(level.dimension(), level, step.upper()) : null;
            int flags = Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
            try {
                if (!level.setBlock(pos, step.state(), flags)
                        || upper != null && !level.setBlock(step.upper(), step.upperState(), flags)) {
                    stop("blocked");
                    return false;
                }
                boolean denied = upper == null ? EventHooks.onBlockPlace(player, lower, Direction.UP)
                        : EventHooks.onMultiBlockPlace(player, List.of(lower, upper), Direction.UP);
                if (denied || !matches(step)) { stop(denied ? "permission" : "blocked"); return false; }
                committed = true;
            } finally {
                if (!committed) {
                    if (upper != null) upper.restore(flags | Block.UPDATE_CLIENTS);
                    lower.restore(flags | Block.UPDATE_CLIENTS);
                }
            }
            if (!old.isAir()) refund(supply, new ItemStack(old.getBlock()));
            if (level.getBlockEntity(pos) instanceof IOwnerAwareBlockEntity owned) owned.setOwner(player);
            var chunk = level.getChunkAt(pos);
            level.markAndNotifyBlock(pos, chunk, old, level.getBlockState(pos), Block.UPDATE_ALL, 512);
            if (upper != null) level.markAndNotifyBlock(step.upper(), chunk, upper.getState(),
                    level.getBlockState(step.upper()), Block.UPDATE_ALL, 512);
            return true;
        } finally {
            if (!committed) refund(supply, taken);
        }
    }

    @Override public void addAdditionalDrops(Level world, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(world, pos, drops);
        alpha.drops(drops);
        if (!pendingReturn.isEmpty()) drops.add(pendingReturn.copy());
    }
    @Override public void clearContent() {
        super.clearContent();
        alpha.clear();
        pendingReturn = ItemStack.EMPTY;
        setChanged();
    }

    @Override public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("blueprint", blueprint);
        tag.putString("status", status);
        tag.putBoolean("automatic", automatic);
        tag.put("alpha", alpha.save());
        tag.putBoolean("returnToNetwork", returnToNetwork);
        tag.putBoolean("building", running);
        tag.putInt("progress", progress);
        tag.putInt("total", total);
        if (!pendingReturn.isEmpty()) tag.put("pendingReturn", pendingReturn.save(registries));
        if (factory != null && operator != null && startedFacing != null) {
            tag.putUUID("factory", factory);
            tag.putUUID("operator", operator.getId());
            tag.putString("operatorName", operator.getName());
            tag.putString("startedFacing", startedFacing.getName());
        }
    }
    @Override public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        plan = null;
        retryAt = 0;
        pendingReturn = ItemStack.parseOptional(registries, tag.getCompound("pendingReturn"));
        boolean valid = WorkshopPlan.names().contains(tag.getString("blueprint"));
        blueprint = valid ? tag.getString("blueprint") : WorkshopPlan.names().getFirst();
        automatic = tag.getBoolean("automatic");
        alpha.load(tag.getCompound("alpha"));
        returnToNetwork = tag.getBoolean("returnToNetwork");
        factory = tag.hasUUID("factory") ? tag.getUUID("factory") : null;
        operator = tag.hasUUID("operator") && !tag.getString("operatorName").isBlank()
                ? new GameProfile(tag.getUUID("operator"), tag.getString("operatorName")) : null;
        startedFacing = Direction.byName(tag.getString("startedFacing"));
        total = valid ? Math.clamp(tag.getInt("total"), 0, width() * height() * depth()) : 0;
        progress = Math.clamp(tag.getInt("progress"), 0, total);
        running = valid && tag.getBoolean("building") && factory != null && operator != null
                && startedFacing != null && startedFacing.getAxis().isHorizontal();
        status = running ? "checking" : tag.getString("status").equals("complete") && total > 0 && progress == total
                ? "complete" : tag.getString("status").equals("incomplete") ? "incomplete" : progress > 0 ? "paused" : "idle";
    }
    @Override protected void writeToStream(RegistryFriendlyByteBuf buf) {
        super.writeToStream(buf);
        buf.writeUtf(blueprint).writeUtf(status()).writeBoolean(automatic).writeBoolean(running);
        buf.writeVarInt(progress).writeVarInt(total).writeBlockPos(target());
    }
    @Override protected boolean readFromStream(RegistryFriendlyByteBuf buf) {
        super.readFromStream(buf);
        blueprint = buf.readUtf();
        status = buf.readUtf();
        automatic = buf.readBoolean();
        running = buf.readBoolean();
        progress = buf.readVarInt();
        total = buf.readVarInt();
        target = buf.readBlockPos();
        return true;
    }
}
