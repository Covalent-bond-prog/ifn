package com.covalent.ifn.loom;

import com.covalent.ifn.net.DeviceAddress;
import com.google.gson.Gson;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.*;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.*;

public record EditorDeviceInfo(
        String request, List<Device> devices, String layout, int slots, List<Cell> cells) {
    public record Device(String ip, String type, String name, String pos, int state) {}

    public record Cell(int index, int guiSlot, int x, int y, String item, int count) {}

    public static final Gson JSON = new Gson();
    public static final int PAGE = 48;
    public static final EditorDeviceInfo EMPTY =
            new EditorDeviceInfo("", List.of(), "", 0, List.of());

    public static EditorDeviceInfo inspect(LoomMachine machine, String request) {
        var args = request.split("\t", -1);
        if (args.length != 3 || args[0].length() > 128) return EMPTY;
        var level = machine.router().getLevel();
        var bus = machine.panel().bus();
        var devices = new ArrayList<Device>();
        if (bus == null) return new EditorDeviceInfo(request, devices, "", 0, List.of());
        Direction side = Direction.byName(args[1]);
        boolean exact = side != null || args[1].equals("model");
        int offset;
        try {
            offset = Math.clamp(Integer.parseInt(args[2]), 0, 65535);
        } catch (NumberFormatException invalid) {
            return EMPTY;
        }
        BlockEntity target = null;
        var selector = args[0];
        for (var member : bus.members()) {
            var pos = member.pos();
            if (!member.needsAddress() || !bus.locallyAddressable(member) || !level.isLoaded(pos))
                continue;
            var ip = DeviceAddress.text(member.address());
            var state = level.getBlockState(pos);
            var type = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            var coords = pos.getX() + "," + pos.getY() + "," + pos.getZ();
            String field =
                    selector.startsWith("type:")
                            ? "type:" + type
                            : selector.startsWith("pos:")
                                    ? "pos:" + coords
                                    : selector.startsWith("name:")
                                            ? "name:" + member.name()
                                            : "ip:" + ip;
            if (!field.startsWith(selector)) continue;
            if (exact && !field.equals(selector)) continue;
            String name = member.name();
            devices.add(
                    new Device(
                            ip,
                            type,
                            name.substring(0, Math.min(80, name.length())),
                            coords,
                            Block.getId(state)));
            target = level.getBlockEntity(pos);
            if (devices.size() == PAGE) break;
        }
        if (devices.size() != 1 || side == null || target == null)
            return new EditorDeviceInfo(request, devices, "", 0, List.of());
        var handler =
                level.getCapability(Capabilities.ItemHandler.BLOCK, target.getBlockPos(), side);
        if (handler == null) return new EditorDeviceInfo(request, devices, "", 0, List.of());
        int total = Math.min(65536, handler.getSlots());
        var cells = new ArrayList<Cell>();
        String layout = "";
        int[] physical =
                target instanceof WorldlyContainer sided ? sided.getSlotsForFace(side) : null;
        List<?> mekSlots = List.of();
        if (target.getType() == BlockEntityType.BARREL
                || target instanceof ChestBlockEntity && total == 27) layout = "generic_9x3";
        else if (target instanceof ChestBlockEntity && total == 54) layout = "generic_9x6";
        else if (target instanceof ShulkerBoxBlockEntity && total == 27) layout = "shulker_box";
        else if (target instanceof BrewingStandBlockEntity) layout = "brewing_stand";
        else if (target instanceof appeng.blockentity.misc.InscriberBlockEntity)
            layout = "inscriber";
        else if (target instanceof AbstractFurnaceBlockEntity)
            layout =
                    target instanceof SmokerBlockEntity
                            ? "smoker"
                            : target instanceof BlastFurnaceBlockEntity
                                    ? "blast_furnace"
                                    : "furnace";
        else if (target instanceof HopperBlockEntity) layout = "hopper";
        else if (target instanceof DispenserBlockEntity) layout = "generic_3x3";
        else if (devices.getFirst().type().startsWith("mekanism:")) {
            try {
                var slots =
                        target.getClass()
                                .getMethod("getInventorySlots", Direction.class)
                                .invoke(target, side);
                if (slots instanceof List<?> list && list.size() == total) {
                    mekSlots = list;
                    layout = "mekanism";
                }
            } catch (ReflectiveOperationException ignored) {
            }
        }
        for (int i = offset; i < Math.min(total, offset + PAGE); i++) {
            var stack = handler.getStackInSlot(i);
            int x = -1, y = -1;
            if (target instanceof appeng.blockentity.misc.InscriberBlockEntity press) {
                int slot = total == 4 ? i : total == 2 ? i + 2 : side == press.getTop() ? 0 : 1;
                x =
                        switch (slot) {
                            case 0, 1 -> 39;
                            case 2 -> 63;
                            default -> 113;
                        };
                y =
                        switch (slot) {
                            case 0 -> 23;
                            case 1 -> 55;
                            case 2 -> 39;
                            default -> 40;
                        };
            } else if (!mekSlots.isEmpty()) {
                try {
                    var slot =
                            (Slot)
                                    mekSlots.get(i)
                                            .getClass()
                                            .getMethod("createContainerSlot")
                                            .invoke(mekSlots.get(i));
                    if (slot != null) {
                        x = slot.x;
                        y = slot.y;
                    }
                } catch (ReflectiveOperationException ignored) {
                }
            }
            int guiSlot = physical == null ? i : i < physical.length ? physical[i] : -1;
            cells.add(
                    new Cell(
                            i,
                            guiSlot,
                            x,
                            y,
                            BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                            stack.getCount()));
        }
        return new EditorDeviceInfo(request, devices, layout, total, cells);
    }
}
