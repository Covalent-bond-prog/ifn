package com.covalent.ifn.factory;

import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public final class FactoryPattern {

    public enum Kind { CASING, NET, ENERGY_IN, ENERGY_OUT, DRIVE, MEM_SLOT, PANEL }

    private record Slot(int x, int y, int z, Kind kind) {
    }

    private static final List<Slot> SLOTS = List.of(
            new Slot(0, 0, 0, Kind.NET),
            new Slot(1, 0, 0, Kind.ENERGY_IN),
            new Slot(2, 0, 0, Kind.ENERGY_OUT),
            new Slot(3, 0, 0, Kind.NET),
            new Slot(0, 0, 1, Kind.CASING),
            new Slot(1, 0, 1, Kind.DRIVE),
            new Slot(2, 0, 1, Kind.MEM_SLOT),
            new Slot(3, 0, 1, Kind.CASING),
            new Slot(0, 1, 0, Kind.CASING),
            new Slot(1, 1, 0, Kind.PANEL),
            new Slot(2, 1, 0, Kind.PANEL),
            new Slot(3, 1, 0, Kind.CASING),
            new Slot(0, 1, 1, Kind.CASING),
            new Slot(1, 1, 1, Kind.CASING),
            new Slot(2, 1, 1, Kind.CASING),
            new Slot(3, 1, 1, Kind.CASING)
    );

    public record Result(boolean formed, BlockPos origin, int rotation, List<String> problems, FactoryFloorScan.Result floor) {
    }

    public static Result validate(Level level, BlockPos clicked) {
        return validate(level, clicked, null);
    }

    public static Result validate(Level level, BlockPos clicked, net.minecraft.world.entity.player.Player viewer) {
        List<String> best = null;
        for (int rotation = 0; rotation < 4; rotation++) {
            for (int panelX : new int[]{1, 2}) {
                int[] off = rot(panelX, 0, rotation);
                BlockPos origin = new BlockPos(clicked.getX() - off[0], clicked.getY() - 1, clicked.getZ() - off[1]);
                List<String> problems = check(level, origin, rotation, viewer);
                if (problems.isEmpty()) {
                    var floor = FactoryFloorScan.scan(level, origin.below());
                    if (floor.ok()) return new Result(true, origin, rotation, List.of(), floor);
                    problems.add(com.covalent.ifn.IfnText.text(viewer, "structure.ifn.invalid_floor") + floor.problem());
                }
                if (best == null || problems.size() < best.size()) {
                    best = problems;
                }
            }
        }
        return new Result(false, null, 0, best == null ? List.of(com.covalent.ifn.IfnText.text(viewer, "structure.ifn.inspect_panel")) : best, null);
    }

    private static List<String> check(Level level, BlockPos origin, int rotation, net.minecraft.world.entity.player.Player viewer) {
        List<String> problems = new ArrayList<>();
        int routerCount = 0;
        int dhcpCount = 0;
        int driveCount = 0;
        int memoryCount = 0;

        for (Slot s : SLOTS) {
            int[] off = rot(s.x(), s.z(), rotation);
            BlockPos pos = origin.offset(off[0], s.y(), off[1]);
            if (!level.isLoaded(pos)) return List.of("Unloaded factory part " + pos.toShortString());
            Block block = level.getBlockState(pos).getBlock();

            switch (s.kind()) {
                case CASING -> {
                    if (block != IfnBlocks.FACTORY_CASING.get()) {
                        problems.add(mismatch(viewer, level, pos, com.covalent.ifn.IfnText.text(viewer, "structure.ifn.me_factory_casing")));
                    }
                }
                case ENERGY_IN, ENERGY_OUT -> {
                    if (!(block instanceof com.covalent.ifn.block.EnergyHatchBlock)) {
                        problems.add(mismatch(viewer, level, pos, com.covalent.ifn.IfnText.text(viewer, "structure.ifn.me_factory_energy_input_or_output_hatch")));
                    }
                }
                case DRIVE, MEM_SLOT -> {
                    if (block != IfnBlocks.FACTORY_DRIVE.get() && block != IfnBlocks.MEMORY_SLOT.get()) {
                        problems.add(mismatch(viewer, level, pos, com.covalent.ifn.IfnText.text(viewer, "structure.ifn.me_factory_drive_or_memory_slot")));
                    } else {
                        if (block == IfnBlocks.FACTORY_DRIVE.get()) {
                            driveCount++;
                        } else {
                            memoryCount++;
                        }
                        checkFrontOutward(level, pos, rotation, problems, viewer);
                    }
                }
                case PANEL -> {
                    if (block != IfnBlocks.FACTORY_CONTROLLER_PANEL.get()) {
                        problems.add(mismatch(viewer, level, pos, com.covalent.ifn.IfnText.text(viewer, "structure.ifn.me_factory_controller_panel")));
                    }
                }
                case NET -> {
                    if (isRouter(block)) {
                        routerCount++;
                    } else if (block == IfnBlocks.FACTORY_DHCP.get()) {
                        dhcpCount++;
                    } else {
                        problems.add(mismatch(viewer, level, pos, com.covalent.ifn.IfnText.text(viewer, "structure.ifn.router_or_dhcp")));
                    }
                }
            }
            if (problems.size() >= 6) {
                return problems;
            }
        }

        if (routerCount != 1 || dhcpCount != 1) {
            problems.add(com.covalent.ifn.IfnText.text(viewer, "structure.ifn.router_count")
                    + routerCount + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.routers_and") + dhcpCount + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.dhcp_units"));
        }
        if (driveCount != 1 || memoryCount != 1) {
            problems.add(com.covalent.ifn.IfnText.text(viewer, "structure.ifn.drive_count") + driveCount + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.drives_and")
                    + memoryCount + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.memory_slots"));
        }

        for (Slot s : SLOTS) {
            if (s.y() != 0) continue;
            int[] off = rot(s.x(), s.z(), rotation);
            BlockPos below = origin.offset(off[0], -1, off[1]);
            if (!FactoryFloorScan.floor(level, below)) {
                problems.add(com.covalent.ifn.IfnText.text(viewer, "structure.ifn.floor_required") + below.toShortString()
                        + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.found") + level.getBlockState(below).getBlock().getName().getString());
                if (problems.size() >= 8) break;
            }
        }

        return problems;
    }

    private static void checkFrontOutward(Level level, BlockPos pos, int rotation, List<String> problems, net.minecraft.world.entity.player.Player viewer) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof appeng.api.orientation.IOrientableBlock orientable)) {
            return;
        }
        net.minecraft.core.Direction outward = outward(rotation);
        net.minecraft.core.Direction front = orientable.getOrientationStrategy().getFacing(state);
        if (front != outward) {
            problems.add(pos.toShortString() + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.suffix_15") + state.getBlock().getName().getString()
                    + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.must_face") + directionName(outward, viewer) + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.outward_currently_facing")
                    + directionName(front, viewer) + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.rotate_with_a_wrench"));
            return;
        }
        BlockPos frontPos = pos.relative(outward);
        if (!level.isLoaded(frontPos)) { problems.add("Unloaded front " + frontPos.toShortString()); return; }
        BlockState frontState = level.getBlockState(frontPos);
        if (!frontState.isAir()) {
            problems.add(frontPos.toShortString() + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.is_blocked_by") + frontState.getBlock().getName().getString()
                    + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.clear_the_space_in_front_of") + state.getBlock().getName().getString() + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.suffix_21"));
        }
    }

    private static net.minecraft.core.Direction outward(int rotation) {
        return switch (rotation) {
            case 0 -> net.minecraft.core.Direction.SOUTH;
            case 1 -> net.minecraft.core.Direction.EAST;
            case 2 -> net.minecraft.core.Direction.NORTH;
            default -> net.minecraft.core.Direction.WEST;
        };
    }

    static net.minecraft.core.Direction front(int rotation) {
        return outward(rotation).getOpposite();
    }

    private static String directionName(net.minecraft.core.Direction direction, net.minecraft.world.entity.player.Player viewer) {
        return switch (direction) {
            case NORTH -> com.covalent.ifn.IfnText.text(viewer, "structure.ifn.north");
            case SOUTH -> com.covalent.ifn.IfnText.text(viewer, "structure.ifn.south");
            case EAST -> com.covalent.ifn.IfnText.text(viewer, "structure.ifn.east");
            case WEST -> com.covalent.ifn.IfnText.text(viewer, "structure.ifn.west");
            default -> direction.getName();
        };
    }

    private static String mismatch(net.minecraft.world.entity.player.Player viewer, Level level, BlockPos pos, String expected) {
        return pos.toShortString() + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.requires") + expected + com.covalent.ifn.IfnText.text(viewer, "structure.ifn.found_27")
                + level.getBlockState(pos).getBlock().getName().getString() + "”";
    }

    public static List<BlockPos> parts(BlockPos origin, int rotation) {
        List<BlockPos> result = new ArrayList<>(SLOTS.size());
        for (Slot s : SLOTS) {
            int[] off = rot(s.x(), s.z(), rotation);
            result.add(origin.offset(off[0], s.y(), off[1]));
        }
        return result;
    }

    private static boolean isRouter(Block block) {
        return block == IfnBlocks.FACTORY_ROUTER_L3.get()
                || block == IfnBlocks.FACTORY_ROUTER_L6.get()
                || block == IfnBlocks.FACTORY_ROUTER_L9.get()
                || block == IfnBlocks.FACTORY_ROUTER_MAX.get();
    }

    private static String label(Slot s) {
        return "slot " + s.x() + "," + s.y() + "," + s.z();
    }

    private static int[] rot(int x, int z, int r) {
        return switch (r) {
            case 0 -> new int[]{x, z};
            case 1 -> new int[]{z, 3 - x};
            case 2 -> new int[]{3 - x, 1 - z};
            default -> new int[]{1 - z, x};
        };
    }

    private FactoryPattern() {
    }
}
