package com.covalent.ifn.factory;

import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = "ifn")
public final class FloorExpansion {
    public record Plan(List<BlockPos> cells, Direction face, BlockPos min, int side) {
        boolean contains(BlockPos pos) {
            return pos.getX() >= min.getX() && pos.getX() < min.getX() + side
                    && pos.getZ() >= min.getZ() && pos.getZ() < min.getZ() + side;
        }
    }

    public static Plan plan(FactoryFloorScan.Result floor, BlockHitResult hit) {
        if (!floor.ok() || hit.getDirection() == Direction.DOWN) return null;
        var block = hit.getBlockPos();
        var min = floor.min();
        int n = floor.side();
        Direction face = hit.getDirection();
        if (face == Direction.UP) {
            double best = Double.POSITIVE_INFINITY;
            for (Direction edge : Direction.Plane.HORIZONTAL) {
                if (!onEdge(block, min, n, edge)) continue;
                var normal = Vec3.atLowerCornerOf(edge.getNormal());
                double distance = 0.5 - hit.getLocation().subtract(block.getCenter()).dot(normal);
                if (distance < best) { best = distance; face = edge; }
            }
        }
        if (!face.getAxis().isHorizontal() || !onEdge(block, min, n, face)) return null;
        boolean alongZ = face.getAxis() == Direction.Axis.X;
        Direction near = alongZ
                ? (hit.getLocation().z <= min.getZ() + n / 2.0 ? Direction.NORTH : Direction.SOUTH)
                : (hit.getLocation().x <= min.getX() + n / 2.0 ? Direction.WEST : Direction.EAST);
        int dx = Math.min(0, face.getStepX() + near.getStepX());
        int dz = Math.min(0, face.getStepZ() + near.getStepZ());
        var newMin = min.offset(dx, 0, dz);
        var corner = newMin.offset(face == Direction.EAST || near == Direction.EAST ? n : 0, 0,
                face == Direction.SOUTH || near == Direction.SOUTH ? n : 0);
        var cells = new ArrayList<BlockPos>(2 * n + 1);
        cells.add(block.relative(face));
        for (int i = 0; i <= n; i++) {
            var pos = corner.relative(near.getOpposite(), i);
            if (!pos.equals(cells.getFirst())) cells.add(pos);
            if (i > 0) cells.add(corner.relative(face.getOpposite(), i));
        }
        return new Plan(List.copyOf(cells), face, newMin, n + 1);
    }

    private static boolean onEdge(BlockPos p, BlockPos min, int n, Direction side) {
        return switch (side) {
            case NORTH -> p.getZ() == min.getZ();
            case SOUTH -> p.getZ() == min.getZ() + n - 1;
            case WEST -> p.getX() == min.getX();
            case EAST -> p.getX() == min.getX() + n - 1;
            default -> false;
        };
    }

    private static List<ItemStack> supplies(Player player, InteractionHand hand) {
        var stacks = new ArrayList<ItemStack>();
        var held = player.getItemInHand(hand);
        stacks.add(held);
        for (var stack : player.getInventory().items) {
            if (stack != held && stack.is(IfnBlocks.FACTORY_FLOOR.get().asItem())) stacks.add(stack);
        }
        var offHand = player.getOffhandItem();
        if (offHand != held && offHand.is(IfnBlocks.FACTORY_FLOOR.get().asItem())) stacks.add(offHand);
        return stacks;
    }

    public static Component problem(Level level, Player player, InteractionHand hand, Plan plan) {
        if (plan.side() > FactoryFloorScan.MAX_SIDE) return hint("limit", FactoryFloorScan.MAX_SIDE);
        var state = IfnBlocks.FACTORY_FLOOR.get().defaultBlockState();
        var stack = player.getItemInHand(hand);
        for (var pos : plan.cells()) {
            if (!level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !player.getAbilities().mayBuild || !level.mayInteract(player, pos)
                    || !player.mayUseItemAt(pos, plan.face(), stack)) return hint("unavailable", pos.toShortString());
            var target = new BlockHitResult(pos.getCenter(), plan.face(), pos, false);
            var context = new BlockPlaceContext(player, hand, stack, target);
            if (!level.getBlockState(pos).canBeReplaced(context) || !state.canSurvive(level, pos)
                    || !level.isUnobstructed(state, pos, net.minecraft.world.phys.shapes.CollisionContext.of(player)))
                return hint("blocked", pos.toShortString());
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                var next = pos.relative(dir);
                if (plan.contains(next)) continue;
                if (!level.isLoaded(next)) return hint("unavailable", next.toShortString());
                if (level.getBlockState(next).is(IfnBlocks.FACTORY_FLOOR.get())) return hint("merge", next.toShortString());
            }
        }
        if (!player.getAbilities().instabuild) {
            int count = supplies(player, hand).stream().mapToInt(ItemStack::getCount).sum();
            if (count < plan.cells().size()) return hint("short", plan.cells().size(), count);
        }
        return null;
    }

    private static Component hint(String key, Object... args) {
        return Component.translatable("message.ifn.floor." + key, args);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        var level = event.getLevel();
        var hit = event.getHitVec();
        if (!player.isShiftKeyDown() || player.isSpectator() || event.getUseItem() == TriState.FALSE
                || !event.getItemStack().is(IfnBlocks.FACTORY_FLOOR.get().asItem())
                || !level.getBlockState(hit.getBlockPos()).is(IfnBlocks.FACTORY_FLOOR.get())) return;
        var plan = plan(FactoryFloorScan.scan(level, hit.getBlockPos()), hit);
        if (plan == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (level instanceof ServerLevel server) {
            var problem = problem(server, player, event.getHand(), plan);
            if (problem != null) player.displayClientMessage(problem, true);
            else if (!place(server, player, event.getHand(), plan)) player.displayClientMessage(hint("denied"), true);
        }
    }

    private static boolean place(ServerLevel level, Player player, InteractionHand hand, Plan plan) {
        if (level.captureBlockSnapshots || !level.capturedBlockSnapshots.isEmpty()) return false;
        var floor = IfnBlocks.FACTORY_FLOOR.get();
        var state = floor.defaultBlockState();
        boolean placed = true, accepted = false;
        List<BlockSnapshot> snapshots;
        level.captureBlockSnapshots = true;
        try {
            for (var pos : plan.cells()) {
                if (!level.setBlock(pos, state, Block.UPDATE_ALL)) { placed = false; break; }
            }
        } finally {
            level.captureBlockSnapshots = false;
            snapshots = List.copyOf(level.capturedBlockSnapshots);
            level.capturedBlockSnapshots.clear();
            if (snapshots.size() != plan.cells().size()) rollback(level, snapshots);
        }
        if (!placed || snapshots.size() != plan.cells().size()) return false;
        try {
            accepted = !EventHooks.onMultiBlockPlace(player, snapshots, plan.face())
                    && plan.cells().stream().allMatch(p -> level.getBlockState(p).is(floor));
            if (accepted && !player.getAbilities().instabuild) {
                var payment = supplies(player, hand);
                int needed = plan.cells().size();
                if (payment.stream().filter(s -> s.is(floor.asItem())).mapToInt(ItemStack::getCount).sum() < needed)
                    accepted = false;
                else {
                    for (var stack : payment) {
                        if (!stack.is(floor.asItem())) continue;
                        int take = Math.min(needed, stack.getCount());
                        stack.shrink(take);
                        needed -= take;
                        if (needed == 0) break;
                    }
                    player.getInventory().setChanged();
                }
            }
        } finally {
            if (!accepted) rollback(level, snapshots);
        }
        if (!accepted) return false;
        for (var snap : snapshots) {
            var pos = snap.getPos();
            state.onPlace(level, pos, snap.getState(), false);
            level.markAndNotifyBlock(pos, level.getChunkAt(pos), snap.getState(), state, snap.getFlags(), 512);
        }
        var first = plan.cells().getFirst();
        var sound = state.getSoundType(level, first, player);
        level.playSound(null, first, sound.getPlaceSound(), SoundSource.BLOCKS,
                (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8f);
        level.gameEvent(GameEvent.BLOCK_PLACE, first, GameEvent.Context.of(player, state));
        player.awardStat(Stats.ITEM_USED.get(floor.asItem()));
        return true;
    }

    private static void rollback(Level level, List<BlockSnapshot> snapshots) {
        level.restoringBlockSnapshots = true;
        try {
            for (var snap : snapshots.reversed()) snap.restore(snap.getFlags() | Block.UPDATE_CLIENTS);
        } finally {
            level.restoringBlockSnapshots = false;
        }
    }

    private FloorExpansion() {}
}
