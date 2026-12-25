package com.covalent.ifn.workshop;

import appeng.blockentity.crafting.MolecularAssemblerBlockEntity;
import com.covalent.ifn.block.NetworkSwitchBlockEntity;
import com.covalent.ifn.registry.IfnBlocks;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import com.covalent.ifn.api.workshop.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import static com.covalent.ifn.api.workshop.WorkshopMaterials.*;
import static com.covalent.ifn.api.workshop.WorkshopRegistry.*;

public record WorkshopLayout(int cards, int switches, List<WorkshopRoom> rooms, int mounted, int copperPorts) {
    public WorkshopLayout(int cards, int switches, List<WorkshopRoom> rooms) {
        this(cards, switches, rooms, 0, 0);
    }
    public static final WorkshopLayout EMPTY = new WorkshopLayout(0, 0, List.of());
    public static final long MAX_ROUTES = 4_200_000_000L;
    public int sideLimit() { return switch (cards) { case 1 -> 48; case 2 -> 80; case 3 -> 96; default -> 32; }; }
    public int height() { return switch (cards) { case 1 -> 9; case 2 -> 10; case 3 -> 16; default -> 8; }; }
    public long routes(int base) { return routes(base, true); }
    public long routes(int base, boolean rackPower) {
        if (base <= 0) return 0;
        int count = rackPower ? switches : switches - mounted;
        long baseRoutes = (long) base << Math.min(32, count);
        return Math.min(MAX_ROUTES, baseRoutes + (rackPower ? copperPorts : 0));
    }
    private static void setRackPower(Level level, BlockPos pos, boolean powered) {
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof RackBlockEntity rack)
            rack.setPowered(powered);
    }
    public void powerRacks(Level level, boolean powered) {
        for (var room : rooms) if (room.type().id().equals(NETWORK))
            for (var pos : room.devices()) setRackPower(level, pos, powered);
    }

    public void disconnectRemovedRacks(Level level, WorkshopLayout next) {
        if (rooms.equals(next.rooms)) return;
        var retained = new HashSet<BlockPos>();
        for (var room : next.rooms) if (room.type().id().equals(NETWORK)) retained.addAll(room.devices());
        for (var room : rooms) if (room.type().id().equals(NETWORK))
            for (var pos : room.devices()) if (!retained.contains(pos)) setRackPower(level, pos, false);
    }
    public WorkshopLayout { rooms = List.copyOf(rooms); }
    public WorkshopRoom at(BlockPos control) {
        for (var room : rooms) if (room.controllers().contains(control)) return room;
        return null;
    }
    public static void register() {
        var event = new RegisterWorkshopsEvent();
        event.fixture(IfnBlocks.RADIATOR.get(),FAN);
        event.fixture(IfnBlocks.WORKSHOP_LIGHT.get(),LIGHT);
        event.fixture(IfnBlocks.WORKSHOP_STRIP_LIGHT.get(),LIGHT);
        event.fixture(IfnBlocks.WORKSHOP_GRID_LIGHT.get(),LIGHT);
        event.fixture(IfnBlocks.WORKSHOP_RING_LIGHT.get(),LIGHT);
        event.fixture(IfnBlocks.WORKSHOP_RAY_LIGHT.get(),LIGHT);
        event.register(WorkshopType.builder(NETWORK,IfnBlocks.NETWORK_ROOM_CONTROLLER.get(),SHIELDED)
                .placement(WorkshopType.Placement.FLOOR_OR_WALL).controllers(Integer.MAX_VALUE)
                .devices(be -> be instanceof NetworkSwitchBlockEntity || be instanceof RackBlockEntity).build());
        event.register(WorkshopType.builder(CRAFTING,IfnBlocks.CRAFTING_WORKSHOP_CONTROLLER.get(),SOUNDPROOF,SHIELDED)
                .devices(be -> be instanceof MolecularAssemblerBlockEntity
                        || be instanceof com.covalent.ifn.sequence.SequenceMachine machine && !LightningHall.station(machine)).build());
        event.register(WorkshopType.builder(EQUIPMENT,IfnBlocks.EQUIPMENT_CONTROLLER.get(),SHIELDED,REINFORCED)
                .requires(NETWORK).minimum(32,32,22).maximum(32,32,22)
                .devices(be -> be instanceof RackBlockEntity || be instanceof CollectorBlock.Device || display(be))
                .validate(WorkshopLayout::equipmentFloors).build());
        event.register(WorkshopType.builder(SIMULATION,IfnBlocks.SIMULATED_CRAFTING_CONTROLLER.get(),SHIELDED,REINFORCED)
                 .requires(NETWORK,EQUIPMENT).maximum(96,96,30)
                .devices(WorkshopLayout::display).build());
        event.register(WorkshopType.builder(PROCESSING,IfnBlocks.SIMULATED_PROCESSING_CONTROLLER.get(),SHIELDED,SOUNDPROOF,REINFORCED)
                 .requires(NETWORK,EQUIPMENT).maximum(96,96,30)
                .devices(WorkshopLayout::display).build());
        if (IfnBlocks.LIGHTNING) event.register(LightningHall.type());
        if (IfnBlocks.PETROCHEMICAL_CONTROLLER != null) {
            event.register(WorkshopType.builder(PETROCHEMICAL, IfnBlocks.PETROCHEMICAL_CONTROLLER.get(), HEATPROOF, SEALED_PRESSURE)
                    .requires(NETWORK).ceiling(HEATPROOF).minimum(20,20,14).maximum(28,28,14)
                    .devices(WorkshopLayout::display)
                    .validate((level, room) -> Math.min(room.width(), room.depth()) == 20
                            && Math.max(room.width(), room.depth()) == 28).build());
        }
        if (IfnBlocks.PANDORA_CONTROLLER != null) {
            event.register(WorkshopType.builder(PANDORA, IfnBlocks.PANDORA_CONTROLLER.get(), SHIELDED, REINFORCED)
                    .requires(NETWORK).ceiling(SHIELDED).minimum(22,22,14).maximum(22,22,14)
                    .devices(WorkshopLayout::display).build());
        }
        WorkshopRegistry.initialize(event);
    }

    private static boolean equipmentFloors(Level level, WorkshopRoom room) {
        int lifts = 0;
        for (int x=1;x<=32;x++) for (int z=1;z<=32;z++) {
            var pos = room.min().offset(x,-1,z);
            boolean lift = level.getBlockState(pos.above()).is(IfnBlocks.SERVICE_LIFT.get());
            if (lift) lifts++;
            for (int y : new int[]{8,16}) {
                var deck = level.getBlockState(pos.above(y));
                if (!deck.is(IfnBlocks.WORKSHOP_FLOOR.get()) && fixture(deck.getBlock()) == null) return false;
                if (lift && !level.getBlockState(pos.above(y+1)).is(IfnBlocks.SERVICE_LIFT.get())) return false;
            }
        }
        return lifts > 0;
    }

    private static boolean display(BlockEntity be) {
        return be instanceof com.covalent.ifn.display.DisplayHub || be instanceof com.covalent.ifn.display.Projector;
    }

    public static List<BlockEntity> entities(Level level, BlockPos floor, int side, int height) {
        var result = new ArrayList<BlockEntity>();
        int endX = floor.getX() + side, endZ = floor.getZ() + side;
        for (int x = floor.getX() >> 4; x <= (endX - 1) >> 4; x++) {
            for (int z = floor.getZ() >> 4; z <= (endZ - 1) >> 4; z++) {
                if (!(level.getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) continue;
                for (var entity : chunk.getBlockEntities().values()) {
                    var p = entity.getBlockPos();
                    if (!entity.isRemoved() && p.getX() >= floor.getX() && p.getX() < endX && p.getZ() >= floor.getZ()
                            && p.getZ() < endZ && p.getY() > floor.getY() && p.getY() <= floor.getY() + height)
                        result.add(entity);
                }
            }
        }
        return result;
    }

    public static WorkshopLayout scan(Level level, BlockPos floor, int side) {
        var all = entities(level, floor, side, 30);
        var groups = new LinkedHashMap<Shell,List<BlockPos>>();
        var controls = new TreeMap<BlockPos,BlockEntity>();
        for (var entity : all) {
            var type = controller(level.getBlockState(entity.getBlockPos()).getBlock());
            if (entity.getBlockPos().getY()<=floor.getY()+16 && type != null && (!level.isClientSide || type.id().equals(NETWORK))) controls.put(entity.getBlockPos(),entity);
        }
        if (controls.isEmpty()) return EMPTY;
        for (var entry : controls.entrySet()) {
            var type = controller(level.getBlockState(entry.getKey()).getBlock());
            var shell = locate(level, floor, side, entry.getKey(), type);
            if (shell != null) groups.computeIfAbsent(shell, k -> new ArrayList<>()).add(entry.getKey());
        }
        var candidates = new ArrayList<WorkshopRoom>();
        for (var entry : groups.entrySet()) {
            var shell = entry.getKey();
            int height = shell.height(level, floor.getY());
            if (height < shell.type.min().height() || height > shell.type.max().height()) continue;
            var valid = entry.getValue().stream().filter(p -> p.getY() <= floor.getY()+height).toList();
            if (valid.isEmpty() || valid.size() > shell.type.maxControllers()) continue;
            candidates.add(new WorkshopRoom(shell.type,new BlockPos(shell.x1,floor.getY()+1,shell.z1),
                    new BlockPos(shell.x2,floor.getY()+height,shell.z2),valid,List.of()));
        }

        var blocked = new HashSet<WorkshopRoom>();
        for (var outer : candidates) for (var inner : candidates) {
            if (outer != inner && outer.encloses(inner)
                    && (!outer.type().allowsChildren() || inner.type().inside() == null)) blocked.add(inner);
        }
        candidates.removeAll(blocked);
        int cards = 0;
        for (int step = 0; step < 3; step++) {
            int limit = floor.getY() + new WorkshopLayout(cards,0,List.of()).height();
            for (var room : candidates) if (room.type().id().equals(NETWORK))
                for (var pos : room.controllers()) if (pos.getY() <= limit && controls.get(pos) instanceof WorkshopController c)
                    cards = Math.max(cards,c.cards());
        }
        int top = floor.getY() + new WorkshopLayout(cards,0,List.of()).height();
        var pending = new ArrayList<WorkshopRoom>();
        for (var room : candidates) {
            var type = room.type();
            var valid = room.controllers().stream().filter(p -> p.getY() <= top).toList();
            if (valid.isEmpty() || !type.id().equals(EQUIPMENT) && (type.ceiling()!=null && room.max().getY()+1 > top || type.min().height() > top-floor.getY())) continue;

            boolean tall = type.id().equals(EQUIPMENT) || room.max().getY() == floor.getY()+30 && (type.id().equals(SIMULATION) || type.id().equals(PROCESSING));
            int deviceTop = tall ? room.max().getY() : top;
            var devices = new ArrayList<BlockPos>();
            for (var be : all) if (be.getBlockPos().getY()<=deviceTop && room.contains(be.getBlockPos()) && type.device().test(be))
                devices.add(be.getBlockPos());
            devices.sort(null);
            var full = new WorkshopRoom(type,room.min(),room.max().atY(Math.min(deviceTop,room.max().getY())),valid,devices);
            if (type.validator().test(level,full)) pending.add(full);
        }

        var rooms = new ArrayList<WorkshopRoom>();
        var present = new HashSet<net.minecraft.resources.ResourceLocation>();
        var switches = new HashSet<BlockPos>();
        boolean changed;
        do {
            changed = false;
            var it = pending.iterator();
            while (it.hasNext()) {
                var room = it.next();
                var type = room.type();
                if (!present.containsAll(type.requires())) continue;
                if (type.inside()!=null && rooms.stream().noneMatch(parent -> parent.type().allowsChildren()
                        && parent.type().id().equals(type.inside()) && parent.encloses(room))) continue;
                if (type.id().equals(NETWORK)) switches.addAll(room.devices());
                rooms.add(room);
                present.add(type.id());
                it.remove();
                changed = true;
            }
        } while (changed && !pending.isEmpty());
        int legacy = 0, mounted = 0, ports = 0;
        for (var pos : switches) {
            if (level.getBlockEntity(pos) instanceof RackBlockEntity rack) {
                mounted += rack.switches();
                ports += rack.copperPorts();
            } else legacy++;
        }
        return new WorkshopLayout(cards,legacy + mounted,rooms,mounted,ports);
    }

    private static Shell locate(Level level, BlockPos floor, int side, BlockPos controller, WorkshopType type) {
        var layers = type.walls();
        var center = controller.atY(floor.getY()+1);
        var edges = new EnumMap<Direction,BlockPos>(Direction.class);
        boolean adjacent = type.placement()==WorkshopType.Placement.ANY
                || type.placement()==WorkshopType.Placement.FLOOR_OR_WALL && controller.equals(center);
        for (var d : Direction.Plane.HORIZONTAL) {
            var p = center.relative(d);
            while (p.getX() >= floor.getX() && p.getX() < floor.getX()+side
                    && p.getZ() >= floor.getZ() && p.getZ() < floor.getZ()+side) {
                if (matches(level, p, layers.getFirst(), d.getAxis())) {
                    edges.put(d,p);
                    if (p.equals(center.relative(d))) adjacent = true;
                    break;
                }
                p = p.relative(d);
            }
        }
        if (edges.size()!=4 || !adjacent) return null;
        var shell = new Shell(type,edges.get(Direction.WEST).getX(),edges.get(Direction.NORTH).getZ(),
                edges.get(Direction.EAST).getX(),edges.get(Direction.SOUTH).getZ());
        int width=shell.x2-shell.x1-1, depth=shell.z2-shell.z1-1;
        if (width<type.min().width() || depth<type.min().depth() || width>type.max().width() || depth>type.max().depth()) return null;
        int extra = layers.size()-1;
        return shell.x1-extra < floor.getX() || shell.z1-extra < floor.getZ() || shell.x2+extra >= floor.getX()+side
                || shell.z2+extra >= floor.getZ()+side ? null : shell;
    }

    static boolean matches(Level level, BlockPos pos, Wall required, Direction.Axis axis) {
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof WorkshopDoor door)) return required.equals(wall(state.getBlock()));
        if (!door.accepts(required) || state.getValue(WorkshopDoor.FACING).getAxis() != axis) return false;
        var half = state.getValue(WorkshopDoor.HALF);
        var pair = level.getBlockState(half == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER
                ? pos.above() : pos.below());
        return pair.is(door) && pair.getValue(WorkshopDoor.HALF) != half
                && pair.getValue(WorkshopDoor.FACING) == state.getValue(WorkshopDoor.FACING)
                && pair.getValue(WorkshopDoor.HINGE) == state.getValue(WorkshopDoor.HINGE);
    }

    private record Shell(WorkshopType type, int x1, int z1, int x2, int z2) {
        int height(Level level, int y) {
            var layers = type.walls();
            int extra = layers.size()-1;
            var p = new BlockPos.MutableBlockPos();
            for (int x=x1-extra; x<=x2+extra; x++) for (int z=z1-extra; z<=z2+extra; z++) {
                var material = floor(level.getBlockState(p.set(x,y,z)).getBlock());
                if (material == null || !type.floors().contains(material)) return 0;
            }
            int width=x2-x1+1+2*extra, depth=z2-z1+1+2*extra;
            int cap = 0;
            if ((type.id().equals(SIMULATION) || type.id().equals(PROCESSING)) && width==32 && depth==32) cap=31;
            if (type.id().equals(EQUIPMENT)) cap=23;
            if (type.id().equals(CRAFTING) && Math.max(width,depth)==16 && Math.min(width,depth)==8) cap=7;
            boolean open = cap==0 && type.ceiling()==null;
            for (int h=1; h<=(cap==0 ? 16 : cap); h++) {
                for (int i=0; i<layers.size(); i++) {
                    var material = layers.get(i);
                    for (int x=x1-i; x<=x2+i; x++) if (!matches(level, p.set(x,y+h,z1-i), material, Direction.Axis.Z)
                            || !matches(level, p.set(x,y+h,z2+i), material, Direction.Axis.Z)) return open ? h-1 : 0;
                    for (int z=z1-i+1; z<z2+i; z++) if (!matches(level, p.set(x1-i,y+h,z), material, Direction.Axis.X)
                            || !matches(level, p.set(x2+i,y+h,z), material, Direction.Axis.X)) return open ? h-1 : 0;
                }
                if (h==cap) return roof(level,p,y+h,layers.getFirst()) ? h-1 : 0;
                if (type.ceiling()!=null && h>type.min().height() && roof(level,p,y+h,type.ceiling())) return h-1;
            }
            return type.ceiling()==null ? 16 : 0;
        }
        boolean roof(Level level, BlockPos.MutableBlockPos p, int y, Wall material) {
            for (int x=x1+1;x<x2;x++) for (int z=z1+1;z<z2;z++) {
                var block = level.getBlockState(p.set(x,y,z)).getBlock();
                if (!material.equals(wall(block)) && fixture(block)==null) return false;
            }
            return true;
        }
    }
}
