package com.covalent.ifn.builder;

import appeng.api.orientation.IOrientationStrategy;
import appeng.core.definitions.AEBlocks;
import com.covalent.ifn.sequence.SequenceBlock;
import com.covalent.ifn.workshop.LightningHall;
import com.covalent.ifn.workshop.WorkshopDoor;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Collections;
import net.minecraft.world.item.Item;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import static com.covalent.ifn.registry.IfnBlocks.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

public record WorkshopPlan(String name, List<Step> steps, BlockPos minCorner, BlockPos maxCorner) {
    private static final List<String> NAMES = availablePlans();

    private static List<String> availablePlans() {
        var names = new ArrayList<>(List.of("network", "assembly", "craft", "process"));
        if (LIGHTNING) Collections.addAll(names, "lightning", "lightning_quiet");
        if (PETROCHEMICAL_CONTROLLER != null) names.add("petrochemical");
        if (PANDORA_CONTROLLER != null) names.add("pandora");
        names.add("equipment");
        return List.copyOf(names);
    }

    public WorkshopPlan {
        steps = List.copyOf(steps);
        minCorner = minCorner.immutable();
        maxCorner = maxCorner.immutable();
    }

    public record Step(BlockPos pos, BlockState state) {
        public boolean door() { return state.getBlock() instanceof WorkshopDoor; }
        public BlockPos upper() { return pos.above(); }
        public BlockState upperState() { return state.setValue(DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER); }
    }

    public static List<String> names() { return NAMES; }

    private static final class Materials {
        static final Map<String, Map<Item, Integer>> plans = new LinkedHashMap<>();
        static {
            for (var name : NAMES) {
                Map<Item, Integer> bill = new LinkedHashMap<>();
                for (var step : create(name, BlockPos.ZERO, Direction.NORTH).steps)
                    bill.merge(step.state.getBlock().asItem(), 1, Integer::sum);
                plans.put(name, Collections.unmodifiableMap(bill));
            }
        }
    }

    public static Map<Item, Integer> materials(String name) { return Materials.plans.get(name); }
    static boolean accepts(Item item) {
        if (item == FACTORY_FLOOR.get().asItem()) return true;
        for (var bill : Materials.plans.values()) if (bill.containsKey(item)) return true;
        return false;
    }

    public static Block controller(String name) {
        if (!NAMES.contains(name)) throw new IllegalArgumentException("Unknown workshop " + name);
        return switch (name) {
            case "equipment" -> EQUIPMENT_CONTROLLER.get();
            case "network" -> NETWORK_ROOM_CONTROLLER.get();
            case "assembly" -> CRAFTING_WORKSHOP_CONTROLLER.get();
            case "craft" -> SIMULATED_CRAFTING_CONTROLLER.get();
            case "process" -> SIMULATED_PROCESSING_CONTROLLER.get();
            case "lightning", "lightning_quiet" -> LIGHTNING_PROCESSING_CONTROLLER.get();
            case "petrochemical" -> PETROCHEMICAL_CONTROLLER.get();
            case "pandora" -> PANDORA_CONTROLLER.get();
            default -> throw new IllegalArgumentException("Unknown workshop " + name);
        };
    }

    private record Size(int width, int depth, int height) {}
    private static final Size EQUIPMENT = new Size(36,36,24);
    private static final Size NETWORK = new Size(8, 8, 6);
    private static final Size ASSEMBLY = new Size(8, 16, 8);
    private static final Size SIMULATION = new Size(32, 32, 32);
    private static final Size ARC = new Size(LightningHall.WIDTH, LightningHall.DEPTH, LightningHall.HEIGHT);
    private static final Size QUIET = new Size(ARC.width+2, ARC.depth+2, ARC.height+1);
    private static final Size PETROCHEMICAL = new Size(24, 32, 16);
    private static final Size PANDORA = new Size(26, 26, 16);

    private static Size size(String name) {
        if (!NAMES.contains(name)) throw new IllegalArgumentException("Unknown workshop " + name);
        return switch (name) {
            case "equipment" -> EQUIPMENT;
            case "network" -> NETWORK;
            case "assembly" -> ASSEMBLY;
            case "craft", "process" -> SIMULATION;
            case "lightning" -> ARC;
            case "lightning_quiet" -> QUIET;
            case "petrochemical" -> PETROCHEMICAL;
            case "pandora" -> PANDORA;
            default -> throw new IllegalArgumentException("Unknown workshop " + name);
        };
    }

    public static int width(String name) { return size(name).width; }
    public static int depth(String name) { return size(name).depth; }
    public static int height(String name) { return size(name).height; }
    public int width() { return width(name); }
    public int depth() { return depth(name); }
    public int height() { return height(name); }

    public static WorkshopPlan create(String name, BlockPos unit, Direction front) {
        if (!front.getAxis().isHorizontal()) throw new IllegalArgumentException("Horizontal facing required");
        Size size = size(name);
        Block shield = SHIELDED_WALL.get(), acoustic = SOUNDPROOF_WALL.get(), reinforced = REINFORCED_WALL.get();
        Block[] walls = switch (name) {
            case "network" -> new Block[]{shield};
            case "assembly" -> new Block[]{shield, acoustic};
            case "equipment", "craft" -> new Block[]{reinforced, shield};
            case "process" -> new Block[]{reinforced, acoustic, shield};
            case "lightning", "pandora" -> new Block[]{reinforced, shield};
            case "petrochemical" -> new Block[]{SEALED_PRESSURE_WALL.get(), HEATPROOF_WALL.get()};
            case "lightning_quiet" -> new Block[]{acoustic, reinforced, shield};
            default -> throw new IllegalArgumentException("Unknown workshop " + name);
        };
        var right = front.getCounterClockWise();
        var back = front.getOpposite();
        var floor = unit.below().relative(back).relative(right, 1 - size.width / 2);
        var far = floor.relative(right, size.width - 1).relative(back, size.depth - 1).above(size.height - 1);
        var steps = new ArrayList<Step>();

        for (int y = -1; y <= size.height - 2; y++) for (int z = 0; z < size.depth; z++) {
            var row = floor.relative(back, z).above(y + 1);
            int end = Math.min(z, size.depth - 1 - z);
            for (int x = 0; x < size.width; x++) {
                int ring = Math.min(end, Math.min(x, size.width - 1 - x));
                BlockState state;
                if (y == -1) {
                    state = WORKSHOP_FLOOR.get().defaultBlockState();
                } else if (size == QUIET && y == size.height - 2) {
                    state = acoustic.defaultBlockState();
                } else if (ring < walls.length) {
                    int leaf = x - (size.width / 2 - 1);
                    if (z < walls.length && (leaf == 0 || leaf == 1) && y < 2) {
                        if (y == 1) continue;
                        var door = walls[ring] == shield ? SHIELDED_DOOR.get()
                                : walls[ring] == SEALED_PRESSURE_WALL.get() ? SEALED_DOOR.get() : GLASS_DOOR.get();
                        state = door.defaultBlockState().setValue(HORIZONTAL_FACING, front)
                                .setValue(DOOR_HINGE, leaf == 0 ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT);
                    } else state = walls[ring].defaultBlockState();
                } else if (y == 0 && x == walls.length && z == walls.length) {
                    state = controller(name).defaultBlockState();
                } else if (size == EQUIPMENT) {
                    state = equipment(x,y,z,front);
                } else if (size == PETROCHEMICAL || size == PANDORA) {
                    Block block = size == PETROCHEMICAL ? IndustrialPlans.petrochemical(x, y, z)
                            : IndustrialPlans.pandora(x, y, z);
                    state = block == null ? null : block.defaultBlockState();
                } else if (size == ARC || size == QUIET) {

                    int offset = size == QUIET ? 1 : 0;
                    state = lightning(x-offset, y, z-offset, front);
                } else if (y == size.height - 2) {
                    state = ceiling(size, x, z, ring, walls[walls.length - 1]).defaultBlockState();
                } else {
                    state = interior(size, x, y, z, walls.length, front);
                }
                if (state != null) steps.add(new Step(row.relative(right, x), state));
            }
        }
        return new WorkshopPlan(name, steps, BlockPos.min(floor, far), BlockPos.max(floor, far));
    }

    private static final String[] BOLT = {
            "    ##  ",
            "   ##   ",
            "  ##    ",
            " ###### ",
            "  ####  ",
            "    #   ",
            "   #    ",
            "  #     "
    };

    private static BlockState lightning(int x, int y, int z, Direction front) {
        int u = Math.min(x, ARC.width-1-x), v = Math.min(z, ARC.depth-1-z);
        int bay = Math.max(Math.abs(u-5), Math.abs(v-8));
        Block copper = Blocks.WAXED_CUT_COPPER, grille = Blocks.WAXED_COPPER_GRATE;
        Block steel = Blocks.POLISHED_DEEPSLATE;
        if (y == ARC.height-2) {
            if (bay == 0) return WORKSHOP_RAY_LIGHT.get().defaultBlockState();
            if (u == 3 && (v == 4 || v == 12)) return RADIATOR.get().defaultBlockState();
            if (u == 8 && v >= 3 || v == 3 && u > 3) return WORKSHOP_STRIP_LIGHT.get().defaultBlockState();
            if (bay == 2 && (u == 5 || v == 8)) return WORKSHOP_RING_LIGHT.get().defaultBlockState();
            return SHIELDED_WALL.get().defaultBlockState();
        }

        if (bay == 0) {
            if (y == 0) return copper.defaultBlockState();
            if (y == 1) return SEQUENCE.get(SequenceBlock.Kind.LIGHTNING).get().defaultBlockState()
                    .setValue(HORIZONTAL_FACING, x == 5 ? front.getCounterClockWise() : front.getClockWise());
            return null;
        }
        if (y == 0 && x == 9 && z == 23) return AEBlocks.ENERGY_ACCEPTOR.block().defaultBlockState();
        if (y == 0 && x == 10 && z == 23) {
            var drive = AEBlocks.DRIVE.block().defaultBlockState();
            return IOrientationStrategy.get(drive).setFacing(drive, front);
        }
        if (y == 0 && x == 11 && z == 23 || y == 1 && (u == 4 && z >= 8 && z <= 23 || u >= 4 && z == 23))
            return FACTORY_CABLE.get().defaultBlockState();

        if (bay == 1 && (y == 8 || y == 11)) return (u == 5 || v == 8 ? grille : copper).defaultBlockState();
        if (bay == 1 && u != 5 && v != 8 && y >= 9)
            return (y == 12 ? WORKSHOP_RING_LIGHT.get() : Blocks.CHAIN).defaultBlockState();
        if (bay == 1 && y == 0 && u <= 5)
            return (u == 4 && v == 8 ? WORKSHOP_GRID_LIGHT.get() : steel).defaultBlockState();

        if (v == 5 || v == 11) {
            if (u == 2) return (y == 2 || y == 9 ? copper : y == 3 ? WORKSHOP_STRIP_LIGHT.get() : steel).defaultBlockState();
            if (u == 3 && (y == 0 || y >= 9)) return copper.defaultBlockState();
            if (y >= Math.min(12, u+6) && y <= 12)
                return (u == 8 ? WORKSHOP_GRID_LIGHT.get() : steel).defaultBlockState();
            if (u >= 4 && y == 13) return grille.defaultBlockState();
        }
        if (u == 2 && v == 8 && y >= 2 && y <= 11)
            return (y % 3 == 2 ? WORKSHOP_LIGHT.get() : grille).defaultBlockState();
        if (z == 24 && u >= 6 && y == 0) return steel.defaultBlockState();
        if (z == 25 && y >= 2 && y <= 11 && u >= 5) {
            if (y == 2 || y == 11 || u == 5) return copper.defaultBlockState();
            return (BOLT[10-y].charAt(x-6) == '#' ? Blocks.SEA_LANTERN : steel).defaultBlockState();
        }
        return null;
    }

    private static Block ceiling(Size size, int x, int z, int ring, Block inner) {
        int u = Math.min(x, size.width - 1 - x), v = Math.min(z, size.depth - 1 - z);
        if (size == SIMULATION) {
            if (u == 6 && v == 6) return RADIATOR.get();
            if (u == 11 && v == 11) return WORKSHOP_RAY_LIGHT.get();
            if (ring == 5 || ring == 9) return WORKSHOP_STRIP_LIGHT.get();
            if (ring == 14) return WORKSHOP_RING_LIGHT.get();
            if (u % 4 == 3 && v % 4 == 3) return WORKSHOP_GRID_LIGHT.get();
        } else if (size == ASSEMBLY) {
            if (u == 2 && (v == 4 || v == 6)) return RADIATOR.get();
            if (u == 3 && v >= 3) return WORKSHOP_STRIP_LIGHT.get();
        } else {
            if (u == 2 && v == 1) return RADIATOR.get();
            if (u == 2 && v >= 2) return WORKSHOP_LIGHT.get();
        }
        return inner;
    }

    private static BlockState equipment(int x,int y,int z,Direction front) {
        int u=Math.min(x,35-x), v=Math.min(z,35-z);
        int h=y%8;
        if (y==22 || h==7) {
            Block base=y==22 ? SHIELDED_WALL.get() : WORKSHOP_FLOOR.get();
            if ((u==4 || u==10 || u==16) && v>3)
                base=z%6==0 ? RADIATOR.get() : WORKSHOP_STRIP_LIGHT.get();
            else if (v==3 && u%4==2) base=WORKSHOP_RING_LIGHT.get();
            return base.defaultBlockState();
        }
        if (x==30 && z==4 && h==0) return SERVICE_LIFT.get().defaultBlockState();
        if (x==31 && z==4 || u==3 && v==3) return COMPUTE_COLUMN.get().defaultBlockState()
                .setValue(UP,h<6 && y!=21).setValue(DOWN,h>0);
        if (y>=8) {
            if (u>=5 && u<=14 && v>=6 && z%6!=0 && h<3 && (u%4==1 || u%4==2))
                return RACK.get().defaultBlockState().setValue(HORIZONTAL_FACING,
                        (x<18)==(u%4==1) ? front.getClockWise() : front.getCounterClockWise());
            if (h==3 && u>=5 && u<=14 && u%4<3 && v>=6 && z%6!=0) return RADIATOR.get().defaultBlockState();
            if (h==0 && v==3 && u==17) return WORKSHOP_RAY_LIGHT.get().defaultBlockState();
        } else {
            if (x==3 && z==2 && h==0) return DATA_COLLECTOR.get().defaultBlockState();
            if (z==30 && u>=10 && h>=1 && h<=5) return DISPLAY_PANEL.get().defaultBlockState().setValue(HORIZONTAL_FACING,front);
            if (z==30 && x==17 && h==0) return DISPLAY_HUB.get().defaultBlockState().setValue(HORIZONTAL_FACING,front);
            if (z==31 && x==17 && h==0) return FACTORY_CABLE.get().defaultBlockState();
            if (z==31 && x==16 && h==0) return AEBlocks.ENERGY_ACCEPTOR.block().defaultBlockState();
            if (u==2 && v>=7 && v<=15 && h<4) {
                if (z%4==0) return COMPUTE_COLUMN.get().defaultBlockState().setValue(UP,h<3).setValue(DOWN,h>0);
                return (h==0 || h==3 ? PROJECTOR_FRAME.get() : Blocks.TINTED_GLASS).defaultBlockState();
            }
            if ((z==13 || z==21) && u>=8 && u<16 && h==0) return PROJECTOR_FRAME.get().defaultBlockState();
            if ((z==13 || z==21) && u>=8 && u<16 && h==1 && u%4!=0)
                return (u%4==2 ? WORKSHOP_STRIP_LIGHT.get() : Blocks.TINTED_GLASS).defaultBlockState();
            if (z==30 && u>=10 && h==0) return Blocks.POLISHED_DEEPSLATE.defaultBlockState();
            if ((z==12 || z==20) && u>=8 && u<16 && h==0)
                return (u%3==0 ? WORKSHOP_GRID_LIGHT.get() : Blocks.SMOOTH_QUARTZ).defaultBlockState();
            if (v==6 && u==6) return (h==4 ? WORKSHOP_RING_LIGHT.get() : Blocks.TINTED_GLASS).defaultBlockState();
        }
        return null;
    }
    private static BlockState interior(Size size, int x, int y, int z, int layers, Direction front) {
        if (size == NETWORK) {
            if (y == 0 && z == 6 && x >= 2 && x <= 5)
                return RACK.get().defaultBlockState().setValue(HORIZONTAL_FACING, front);
        } else if (size == ASSEMBLY) {
            if (x!=2 && x!=5) {
                if (y==4 && (z==5 || z==10)) return WORKSHOP_STRIP_LIGHT.get().defaultBlockState();
                return null;
            }
            if (z==2 || z==13) {
                if (y==0) return PROJECTOR_FRAME.get().defaultBlockState();
                if (y==1 || y==5) return WORKSHOP_RING_LIGHT.get().defaultBlockState();
                return null;
            }
            if (z<4 || z>11) return null;
            if (y==0) return PROJECTOR_FRAME.get().defaultBlockState();
            if (z==5 || z==10) {
                if (y==4) return WORKSHOP_RING_LIGHT.get().defaultBlockState();
                if (y<4) return COMPUTE_COLUMN.get().defaultBlockState().setValue(DOWN,y>1).setValue(UP,y<3);
            }
            if (y==4) return RADIATOR.get().defaultBlockState();
            if (y==1) return (z%3==0?WORKSHOP_GRID_LIGHT.get():Blocks.TINTED_GLASS).defaultBlockState();
        } else {
            if ((x == 6 || x == 25) && (z == 6 || z == 25))
                return COMPUTE_COLUMN.get().defaultBlockState().setValue(DOWN, y > 0).setValue(UP, y < size.height - 3);
            if (y == 0 && Math.abs(x - 15) <= 1 && Math.abs(z - 15) <= 1)
                return (x == 15 && z == 15 ? PROJECTOR : PROJECTOR_FRAME).get().defaultBlockState();
            int screen = size.depth - layers - 2;
            if (z == screen && y == 0 && x == 15)
                return DISPLAY_HUB.get().defaultBlockState().setValue(HORIZONTAL_FACING, front);
            if (z == screen && x >= 9 && x <= 22 && y >= 1 && y <= 7)
                return DISPLAY_PANEL.get().defaultBlockState().setValue(HORIZONTAL_FACING, front);
            if (z == screen + 1 && y == 0 && x == 15) return FACTORY_CABLE.get().defaultBlockState();
            if (z == screen + 1 && y == 0 && x == 16) return AEBlocks.ENERGY_ACCEPTOR.block().defaultBlockState();
        }
        return null;
    }
}
