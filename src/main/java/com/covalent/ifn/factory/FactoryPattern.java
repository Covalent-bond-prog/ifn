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
        List<String> best = null;
        for (int rotation = 0; rotation < 4; rotation++) {
            for (int panelX : new int[]{1, 2}) {
                int[] off = rot(panelX, 0, rotation);
                BlockPos origin = new BlockPos(clicked.getX() - off[0], clicked.getY() - 1, clicked.getZ() - off[1]);
                List<String> problems = check(level, origin, rotation);
                if (problems.isEmpty()) {
                    var floor = FactoryFloorScan.scan(level, origin.below());
                    if (floor.ok()) return new Result(true, origin, rotation, List.of(), floor);
                    problems.add("脚下地板不合法：" + floor.problem());
                }
                if (best == null || problems.size() < best.size()) {
                    best = problems;
                }
            }
        }
        return new Result(false, null, 0, best == null ? List.of("没有找到控制器：请对着控制器面板右键") : best, null);
    }

    private static List<String> check(Level level, BlockPos origin, int rotation) {
        List<String> problems = new ArrayList<>();
        int routerCount = 0;
        int dhcpCount = 0;
        int driveCount = 0;
        int memoryCount = 0;

        for (Slot s : SLOTS) {
            int[] off = rot(s.x(), s.z(), rotation);
            BlockPos pos = origin.offset(off[0], s.y(), off[1]);
            Block block = level.getBlockState(pos).getBlock();

            switch (s.kind()) {
                case CASING -> {
                    if (block != IfnBlocks.FACTORY_CASING.get()) {
                        problems.add(mismatch(level, pos, "ME 集成工厂机壳"));
                    }
                }
                case ENERGY_IN, ENERGY_OUT -> {
                    if (!(block instanceof com.covalent.ifn.block.EnergyHatchBlock)) {
                        problems.add(mismatch(level, pos, "ME 集成工厂能源输入仓或输出仓"));
                    }
                }
                case DRIVE, MEM_SLOT -> {
                    if (block != IfnBlocks.FACTORY_DRIVE.get() && block != IfnBlocks.MEMORY_SLOT.get()) {
                        problems.add(mismatch(level, pos, "ME 集成工厂驱动器或内存插槽"));
                    } else {
                        if (block == IfnBlocks.FACTORY_DRIVE.get()) {
                            driveCount++;
                        } else {
                            memoryCount++;
                        }
                        checkFrontOutward(level, pos, rotation, problems);
                    }
                }
                case PANEL -> {
                    if (block != IfnBlocks.FACTORY_CONTROLLER_PANEL.get()) {
                        problems.add(mismatch(level, pos, "ME 集成工厂控制器面板"));
                    }
                }
                case NET -> {
                    if (isRouter(block)) {
                        routerCount++;
                    } else if (block == IfnBlocks.FACTORY_DHCP.get()) {
                        dhcpCount++;
                    } else {
                        problems.add(mismatch(level, pos, "工厂路由器（任意档）或 集成工厂 DHCP 单元"));
                    }
                }
            }
            if (problems.size() >= 6) {
                return problems;
            }
        }

        if (routerCount != 1 || dhcpCount != 1) {
            problems.add("两个网络位要恰好 1 台工厂路由器 + 1 台集成工厂 DHCP 单元（现在是 "
                    + routerCount + " 台路由器、" + dhcpCount + " 台 DHCP）");
        }
        if (driveCount != 1 || memoryCount != 1) {
            problems.add("驱动器与内存插槽要各一台（现在是 " + driveCount + " 台驱动器、"
                    + memoryCount + " 个内存插槽）");
        }

        for (Slot s : SLOTS) {
            if (s.y() != 0) continue;
            int[] off = rot(s.x(), s.z(), rotation);
            BlockPos below = origin.offset(off[0], -1, off[1]);
            if (level.getBlockState(below).getBlock() != IfnBlocks.FACTORY_FLOOR.get()) {
                problems.add("控制器下面这 8 格必须是工厂地板：" + below.toShortString()
                        + " 现在是 " + level.getBlockState(below).getBlock().getName().getString());
                if (problems.size() >= 8) break;
            }
        }

        return problems;
    }

    private static void checkFrontOutward(Level level, BlockPos pos, int rotation, List<String> problems) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof appeng.api.orientation.IOrientableBlock orientable)) {
            return;
        }
        net.minecraft.core.Direction outward = outward(rotation);
        net.minecraft.core.Direction front = orientable.getOrientationStrategy().getFacing(state);
        if (front != outward) {
            problems.add(pos.toShortString() + " 的「" + state.getBlock().getName().getString()
                    + "」正面要朝" + directionName(outward) + "（朝外），现在朝"
                    + directionName(front) + "：用扳手转一下");
            return;
        }
        BlockPos frontPos = pos.relative(outward);
        BlockState frontState = level.getBlockState(frontPos);
        if (!frontState.isAir()) {
            problems.add(frontPos.toShortString() + " 被「" + frontState.getBlock().getName().getString()
                    + "」挡住：「" + state.getBlock().getName().getString() + "」正面要朝外（正面对空位）");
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

    private static String directionName(net.minecraft.core.Direction direction) {
        return switch (direction) {
            case NORTH -> "北";
            case SOUTH -> "南";
            case EAST -> "东";
            case WEST -> "西";
            default -> direction.getName();
        };
    }

    private static String mismatch(Level level, BlockPos pos, String expected) {
        return pos.toShortString() + " 要「" + expected + "」，现在是「"
                + level.getBlockState(pos).getBlock().getName().getString() + "」";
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
