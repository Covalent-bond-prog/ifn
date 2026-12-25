package com.covalent.ifn.block;

import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.factory.FactoryShape;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

public class FactoryControllerPanelBlockEntity extends BlockEntity {
    private static final String TAG_MACHINE = "machine";
    private static final String TAG_MASTER = "master";
    private static final String TAG_FORMED = "formed";
    private static final String TAG_ORIGIN = "origin";
    private static final String TAG_ROTATION = "rotation";
    private static final String TAG_FLOOR_SIDE = "floor_side";
    private static final String TAG_FLOOR_MIN = "floor_min";

    private final com.covalent.ifn.factory.FactoryEnergy power=new com.covalent.ifn.factory.FactoryEnergy(this);
    public com.covalent.ifn.factory.FactoryEnergy power() {return power;}
    private UUID machine;
    private boolean master;
    private boolean formed;
    private BlockPos origin;
    private int rotation;
    private int floorSide;
    private BlockPos floorMin;
    private com.covalent.ifn.workshop.WorkshopLayout layout = com.covalent.ifn.workshop.WorkshopLayout.EMPTY;
    private int cooldown;
    private boolean rackPower;
    public boolean rackPower() { return rackPower; }
    private void switchRackPower(boolean on) {
        if (rackPower == on) return;
        rackPower = on;
        layout.powerRacks(level, on);
        if (layout.mounted() != 0) invalidateBus();
    }

    private transient FactoryBus cachedBus;
    private java.util.List<appeng.api.implementations.blockentities.IChestOrDrive> mounted = java.util.List.of();
    private transient long cachedBusTick = Long.MIN_VALUE;

    public FactoryControllerPanelBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.FACTORY_CONTROLLER_PANEL.get(), pos, state);
    }

    public UUID machine() {
        return machine;
    }

    public boolean master() {
        return master;
    }

    public boolean formed() {
        return formed;
    }

    public FactoryShape shape() {
        return formed && origin != null ? new FactoryShape(origin, rotation, floorSide, floorMin, layout) : null;
    }

    public void adopt(UUID id, boolean isMaster) {
        this.machine = id;
        this.master = isMaster;
        setChanged();
    }

    public void setMaster(boolean value) {
        if (this.master != value) {
            this.master = value;
            setChanged();
        }
    }

    public void markFormed(FactoryShape shape) {
        this.formed = true;
        this.origin = shape.origin();
        this.rotation = shape.rotation();
        this.floorSide = shape.floorSide();
        this.floorMin = shape.floorMin();
        if (rackPower) layout.disconnectRemovedRacks(level, shape.layout());
        this.layout = shape.layout();
        if (rackPower) layout.powerRacks(level, true);
        bindWorkshops();
        invalidateBus();
        setChanged();
        sync();
    }

    public FactoryShape lastFootprint() {
        return origin == null ? null : new FactoryShape(origin,rotation,floorSide,floorMin,layout);
    }
    public void clearFormed() {
        this.origin = null;
        suspendFloor();
    }
    public void suspendFloor() {
        switchRackPower(false);
        this.formed = false;
        mounted = java.util.List.of();
        this.layout = com.covalent.ifn.workshop.WorkshopLayout.EMPTY;
        invalidateBus();
        setChanged();
        sync();
    }

    public void invalidateBus() {
        if (cachedBus != null) cachedBus.unbindNetwork(level, worldPosition);
        cachedBus = null;
    }
    @Override public void setRemoved() {
        switchRackPower(false);
        invalidateBus();
        super.setRemoved();
    }
    @Override public void onChunkUnloaded() {
        switchRackPower(false);
        invalidateBus();
        super.onChunkUnloaded();
    }

    public FactoryBus bus() {
        if (this.level == null || !this.formed || this.origin == null || this.floorMin == null) {
            return null;
        }
        long now = this.level.getGameTime();
        if (this.cachedBus == null || now < this.cachedBusTick || now - this.cachedBusTick >= 20L) {
            invalidateBus();
            this.cachedBus = FactoryBus.of(this.level, shape());
            this.cachedBus.bindNetwork(level, worldPosition);
            this.cachedBusTick = now;
        }
        return this.cachedBus;
    }

    public void serverTick() {
        if (level == null || level.isClientSide) {
            return;
        }
        switchRackPower(master && formed && power.powered());
        if (--cooldown > 0) {
            return;
        }
        int interval = FactoryMultiblock.REFRESH_INTERVAL;
        cooldown = interval - Math.floorMod(level.getGameTime() + worldPosition.hashCode(), interval);
        var oldLayout = layout;
        FactoryMultiblock.refresh(level, worldPosition);
        if (master && formed) {

            if (oldLayout == layout) {
                bindWorkshops();
                if (rackPower) layout.powerRacks(level, true);
            }
            var drives = bus().mountedDrives();
            if (!drives.equals(mounted)) {
                mounted = drives;
                FactoryMultiblock.requestRouterUpdate(level, shape());
            }
        }
    }

    private void bindWorkshops() {
        for (var room : layout.rooms()) for (var pos : room.controllers()) {
            if (!level.isLoaded(pos)) continue;
            var be = level.getBlockEntity(pos);
            if (be instanceof com.covalent.ifn.workshop.WorkshopController c) {
                c.bind(this);
                if ((c.kind().simulated() || c.kind()==com.covalent.ifn.workshop.WorkshopBlock.Kind.EQUIPMENT)) for (var device : room.devices()) {
                    if (level.isLoaded(device)) com.covalent.ifn.display.DisplayLink.bind(level.getBlockEntity(device), pos);
                }
            }
            else if (be instanceof com.covalent.ifn.api.workshop.WorkshopControllerHost host) host.bindWorkshop(worldPosition);
        }
    }

    private void sync() {
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TAG_FORMED, formed);
        tag.putInt(TAG_FLOOR_SIDE, floorSide);
        if (machine != null) {
            tag.putUUID(TAG_MACHINE, machine);
        }
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        var energy=new CompoundTag();power.save(energy);tag.put("factoryEnergy",energy);
        if (machine != null) {
            tag.putUUID(TAG_MACHINE, machine);
        }
        tag.putBoolean(TAG_MASTER, master);
        tag.putBoolean(TAG_FORMED, formed);
        if (origin != null) {
            tag.putLong(TAG_ORIGIN, origin.asLong());
            tag.putInt(TAG_ROTATION, rotation);
            tag.putInt(TAG_FLOOR_SIDE, floorSide);
            tag.putLong(TAG_FLOOR_MIN, floorMin.asLong());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        power.load(tag.getCompound("factoryEnergy"));
        machine = tag.contains(TAG_MACHINE) ? tag.getUUID(TAG_MACHINE) : null;
        master = tag.getBoolean(TAG_MASTER);
        formed = tag.getBoolean(TAG_FORMED);
        origin = tag.contains(TAG_ORIGIN) ? BlockPos.of(tag.getLong(TAG_ORIGIN)) : null;
        rotation = tag.getInt(TAG_ROTATION);
        floorSide = tag.getInt(TAG_FLOOR_SIDE);
        floorMin = tag.contains(TAG_FLOOR_MIN) ? BlockPos.of(tag.getLong(TAG_FLOOR_MIN)) : null;
        invalidateBus();
    }
}
