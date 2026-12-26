package com.covalent.ifn.loom;

import com.covalent.ifn.block.*;
import com.covalent.ifn.factory.FactoryPattern;
import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.storage.FactoryVolumes;
import com.google.gson.JsonParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public record LoomMachine(FactoryControllerPanelBlockEntity panel, FactoryRouterBlockEntity router,
                          FactoryDriveBlockEntity drive, MemorySlotBlockEntity memorySlot) {
    public static LoomMachine at(FactoryRouterBlockEntity router) throws IOException {
        return router.hardware().locate(router);
    }

    boolean valid(com.covalent.ifn.factory.FactoryShape shape) {
        var level = router.getLevel();
        return level != null && !router.isRemoved() && !panel.isRemoved() && !drive.isRemoved() && !memorySlot.isRemoved()
                && panel.master() && panel.formed() && panel.machine() != null && shape.equals(panel.shape())
                && level.isLoaded(router.getBlockPos()) && level.isLoaded(panel.getBlockPos())
                && level.isLoaded(drive.getBlockPos()) && level.isLoaded(memorySlot.getBlockPos());
    }

    static LoomMachine find(FactoryRouterBlockEntity router) throws IOException {
        var level = router.getLevel();
        if (!(level instanceof ServerLevel) || router.isRemoved()) throw new IOException("E_FACTORY_OFFLINE");
        var pos = router.getBlockPos();
        for (var p : net.minecraft.core.BlockPos.betweenClosed(pos.offset(-3,-1,-3),pos.offset(3,1,3))) {
            if (!level.isLoaded(p) || !(level.getBlockEntity(p) instanceof FactoryControllerPanelBlockEntity head)
                    || !head.master() || !head.formed() || head.machine()==null || head.shape()==null) continue;
            var shape = head.shape();
            var parts = FactoryPattern.parts(shape.origin(),shape.rotation());
            if (!parts.contains(pos)) continue;
            FactoryDriveBlockEntity drive = null;
            MemorySlotBlockEntity memory = null;
            for (var part : parts) {
                if (!level.isLoaded(part)) throw new IOException("E_FACTORY_OFFLINE");
                var member = level.getBlockEntity(part);
                if (member instanceof FactoryDriveBlockEntity d) drive = d;
                if (member instanceof MemorySlotBlockEntity slot) memory = slot;
            }
            if (drive != null && memory != null) return new LoomMachine(head, router, drive, memory);
        }
        throw new IOException("E_FACTORY_OFFLINE");
    }

    private static Path metadata(ServerLevel level, UUID machine) {
        return level.getServer().getWorldPath(LevelResource.ROOT).resolve("factory/machines")
                .resolve(machine.toString()).resolve("machine.json");
    }

    public static void recordOwner(ServerLevel level, UUID machine, UUID owner) {
        var path = metadata(level,machine);
        try {
            Files.createDirectories(path.getParent());
            var json = new com.google.gson.JsonObject();
            json.addProperty("version",1);
            json.addProperty("uuid",machine.toString());
            json.addProperty("owner",owner.toString());
            Files.writeString(path,json.toString(),StandardOpenOption.CREATE_NEW);
        } catch (FileAlreadyExistsException alreadyOwned) {
        } catch (IOException ex) { com.mojang.logging.LogUtils.getLogger().error("Cannot store Loom machine owner",ex); }
    }

    public boolean canWrite(UUID player) throws IOException {
        var path = metadata((ServerLevel)router.getLevel(),panel.machine());
        if (!Files.exists(path)) {
            var node=router.getMainNode().getNode();
            if(node==null || !player.equals(node.getOwningPlayerProfileId())) return false;
            recordOwner((ServerLevel)router.getLevel(),panel.machine(),player);
            if(!Files.exists(path)) return false;
        }
        try { return player.toString().equals(JsonParser.parseString(Files.readString(path)).getAsJsonObject().get("owner").getAsString()); }
        catch (RuntimeException ex) { throw new IOException("E_MACHINE_CONFIG"); }
    }

    public record Mount(UUID id, String name, LoomVolume volume) {}
    public Mount mount(String name) throws IOException {
        LoomVolume.path(name);
        boolean data = name.equals("/data") || name.startsWith("/data/");
        if (data) router.services().require("storage");
        var stack = drive.getInternalInventory().getStackInSlot(data ? 1 : 0);
        if (!(stack.getItem() instanceof FactoryDiskItem disk) || FactoryDiskItem.id(stack)==null)
            throw new IOException(data ? "NO VOLUME B:" : "NO VOLUME A:");
        UUID id = FactoryDiskItem.id(stack);
        if (data && id.equals(FactoryDiskItem.id(drive.getInternalInventory().getStackInSlot(0))))
            throw new IOException("E_DUP_VOLUME");
        var file = FactoryVolumes.image(((ServerLevel)router.getLevel()).getServer(),id);
        return new Mount(id, data ? name.length()==5 ? "/" : name.substring(5) : name,
                new LoomVolume(file,disk.capacity(),!data));
    }

    public int memory() {
        return memorySlot.totalBytes();
    }

    public int usedMemory() {
        var hw = status();
        if (!hw.powered()) return 0;
        int reserved = com.covalent.ifn.factory.FactoryNumbers.MEMORY_BASE_USED;
        if (hw.ready()) reserved += router.hardware().shellBytes() + ScriptJobs.reservedBytes(this) + router.loom().reservedBytes(this);
        return Math.min(hw.memory(), reserved);
    }

    public LoomHardware.Status status() { return router.hardware().status(this); }
    public LoomHardware.Compute compute() { return router.hardware().compute(this); }

    public appeng.api.networking.IGrid mainGrid() {
        if (!router.getMainNode().isActive()) return null;
        var pool = com.covalent.ifn.pool.PoolIp.findPoolController(router);
        return pool == null ? router.getMainNode().getGrid() : pool.getMainNode().getGrid();
    }
}
