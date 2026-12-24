package com.covalent.ifn.loom;

import com.covalent.ifn.api.workshop.WorkshopWallBlock;
import com.covalent.ifn.block.DfsControllerBlockEntity;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.sequence.SequenceRecipes;
import com.covalent.ifn.workshop.WorkshopController;
import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Block;
import static com.covalent.ifn.registry.IfnBlocks.*;

final class ReleaseContentChecks {
    static final List<Supplier<Block>> BLOCKS = List.of(WORKSHOP_FLOOR,SOUNDPROOF_WALL,REINFORCED_WALL,
            CLEANROOM_WALL,PRESSURE_WALL,SEALED_PRESSURE_WALL,HEATPROOF_WALL,SHIELDED_WALL,NETWORK_ROOM_CONTROLLER,
            CRAFTING_WORKSHOP_CONTROLLER,SIMULATED_CRAFTING_CONTROLLER,SIMULATED_PROCESSING_CONTROLLER,DFS_CONTROLLER,
            WORKSHOP_LIGHT,RADIATOR,RACK,SHIELDED_DOOR,GLASS_DOOR,SEALED_DOOR);

    private static void place(net.minecraft.server.level.ServerLevel level, BlockPos pos, ItemStack stack) {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var previous = player.getItemInHand(hand);
        player.setItemInHand(hand,stack);
        var hit = new net.minecraft.world.phys.BlockHitResult(pos.getCenter(),net.minecraft.core.Direction.UP,pos,false);
        try {
            var ctx = new net.minecraft.world.item.context.BlockPlaceContext(player,hand,stack,hit);
            if (!((BlockItem)stack.getItem()).place(ctx).consumesAction()) throw new AssertionError("Placement " + stack);
        } finally { player.setItemInHand(hand,previous); }
    }

    static void run(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var registry = level.registryAccess();
        var manager = level.getRecipeManager();
        var walls = new HashSet<>();
        int i = 0;
        for (var entry : BLOCKS) {
            var block = entry.get();
            var id = BuiltInRegistries.BLOCK.getKey(block);
            var item = BuiltInRegistries.ITEM.get(id);
            test.assertTrue(item instanceof BlockItem b && b.getBlock() == block && item == block.asItem(),"Block item " + id);
            var recipe = (ShapedRecipe)manager.byKey(id).orElseThrow().value();
            var grid = recipe.getIngredients().stream().map(ing -> ing.isEmpty() ? ItemStack.EMPTY : ing.getItems()[0].copy()).toList();
            var input = CraftingInput.of(recipe.getWidth(),recipe.getHeight(),grid);
            var matched = manager.getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
            var result = matched.value().assemble(input,registry);
            test.assertTrue(matched.id().equals(id) && result.is(item) && result.getCount() > 0,"Craft " + id + " got " + matched.id());
            var pos = test.absolutePos(new BlockPos(2 + i++,2,2));
            if (block instanceof net.minecraft.world.level.block.DoorBlock)
                level.setBlockAndUpdate(pos.below(), WORKSHOP_FLOOR.get().defaultBlockState());
            place(level,pos,result.copyWithCount(1));
            test.assertTrue(level.getBlockState(pos).is(block),"Block placement " + id);
            var be = level.getBlockEntity(pos);
            if (block instanceof WorkshopWallBlock wall) test.assertTrue(walls.add(wall.material()),"Wall material " + id);
            if (block instanceof net.minecraft.world.level.block.DoorBlock) {
                test.assertTrue(level.getBlockState(pos.above()).is(block) && be instanceof com.covalent.ifn.workshop.DoorMotion,
                        "Two halves and lower renderer " + id);
                test.assertTrue(Block.getDrops(level.getBlockState(pos.above()),level,pos.above(),null).isEmpty(), "Upper half duplication");
            }
            if (WORKSHOPS.contains(entry)) test.assertTrue(be instanceof WorkshopController,"Missing controller " + id);
            if (entry == DFS_CONTROLLER) {
                var node = (DfsControllerBlockEntity)be;
                for (int file = 0; file < 4; file++) node.write("/f" + file,"x".repeat(4096));
                try { node.write("/full","x"); test.fail("DFS capacity"); }
                catch (IOException expected) { test.assertTrue("E_DFS_FULL".equals(expected.getMessage()),"DFS overflow"); }
                test.assertTrue(node.used() == 16384 && node.fileCount() == 4,"DFS replacement accounting");
            }
            var drops = Block.getDrops(level.getBlockState(pos),level,pos,be);
            test.assertTrue(drops.size() == 1 && drops.getFirst().is(item) && drops.getFirst().getCount() == 1,"Drop " + id + " " + drops);
            level.removeBlock(pos,false);
            if (entry == DFS_CONTROLLER) {
                place(level,pos,drops.getFirst());
                var restored = (DfsControllerBlockEntity)level.getBlockEntity(pos);
                test.assertTrue(restored.id().equals(((DfsControllerBlockEntity)be).id()) && restored.read("/f3").length() == 4096,
                        "DFS identity and data survived mining");
            }
        }
        test.assertTrue(walls.size() == 7,"Missing wall types");
        for (var model : IfnItems.RACK_SWITCHES.values()) {
            var id = BuiltInRegistries.ITEM.getKey(model.get());
            var recipe = (ShapedRecipe)manager.byKey(id).orElseThrow().value();
            var grid = recipe.getIngredients().stream().map(ing -> ing.isEmpty() ? ItemStack.EMPTY : ing.getItems()[0].copy()).toList();
            var input = CraftingInput.of(recipe.getWidth(),recipe.getHeight(),grid);
            var result = manager.getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow().value().assemble(input,registry);
            test.assertTrue(result.is(model.get()), "Rack switch recipe " + id);
        }
        for (var target : Map.of(IfnItems.MEMORY_SLOT.get(),IfnItems.MEMORY_CARD_1K.get(),
                IfnItems.FACTORY_CONTROLLER_PANEL.get(),BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:1k_crafting_storage"))).entrySet()) {
            var recipe = SequenceRecipes.available(manager).stream().map(RecipeHolder::value)
                    .filter(r -> r.output().item() == target.getKey()).findFirst().orElseThrow();
            test.assertTrue(target.getValue() != Items.AIR && recipe.steps().stream().anyMatch(s -> s.item() == target.getValue() && s.count() == 1),
                    "Missing onboard hardware " + target.getKey());
        }
        var book = IfnItems.COMPUTER_NETWORKS.get().getDefaultInstance().get(DataComponents.WRITTEN_BOOK_CONTENT);
        test.assertTrue(book != null && book.pages().size() == 100,"Library page count");
        System.out.println("IFN_CONTENT_OK crafted=24 placed=19 drops=19 walls=7 dfs=16384 onboard=2 book=100");
        test.succeed();
    }
}
