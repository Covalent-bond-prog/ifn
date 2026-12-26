package com.covalent.ifn.api.workshop;

import appeng.api.stacks.AEItemKey;
import com.covalent.ifn.sequence.SequenceBlock;
import com.covalent.ifn.sequence.SequenceRecipes;
import java.util.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class WorkshopMachines {
    @FunctionalInterface public interface Adapter {
        boolean matches(Level level, ItemStack machine, Map<AEItemKey,Long> inputs, Map<AEItemKey,Long> outputs);
    }
    private static final Map<Block,Adapter> ADAPTERS = new IdentityHashMap<>();
    public static synchronized void register(Block singleBlock, Adapter adapter) {
        if (ADAPTERS.putIfAbsent(Objects.requireNonNull(singleBlock), Objects.requireNonNull(adapter)) != null)
            throw new IllegalArgumentException("Duplicate workshop adapter: " + singleBlock);
    }
    public static boolean accepts(Level level, ItemStack stack, Map<AEItemKey,Long> inputs, Map<AEItemKey,Long> outputs) {
        if (!(stack.getItem() instanceof BlockItem item) || inputs.isEmpty() || outputs.isEmpty()) return false;
        var block = item.getBlock();
        if (block instanceof SequenceBlock sequence) {
            if (sequence.kind.logical()) return false;
            for (var holder : SequenceRecipes.available(level.getRecipeManager())) {
                var recipe = holder.value();
                if (recipe.tier() != sequence.kind) continue;
                var required = new HashMap<AEItemKey,Long>();
                for (var step : recipe.steps()) required.merge(AEItemKey.of(step.item()), (long)step.count(), Math::addExact);
                if (inputs.equals(required) && outputs.equals(Map.of(AEItemKey.of(recipe.output().item()),(long)recipe.output().count()))) return true;
            }
            return false;
        }
        var adapter = ADAPTERS.get(block);
        if (adapter != null) return adapter.matches(level, stack.copy(), Map.copyOf(inputs), Map.copyOf(outputs));
        if (block == appeng.core.definitions.AEBlocks.INSCRIBER.block()) return inscribe(level, inputs, outputs);
        if (inputs.size() != 1 || outputs.size() != 1) return false;
        var in = inputs.entrySet().iterator().next();
        var single = new SingleRecipeInput(in.getKey().toStack());
        if (block == Blocks.FURNACE) return match(level,RecipeType.SMELTING,single,in.getValue(),outputs);
        if (block == Blocks.SMOKER) return match(level,RecipeType.SMOKING,single,in.getValue(),outputs);
        if (block == Blocks.BLAST_FURNACE) return match(level,RecipeType.BLASTING,single,in.getValue(),outputs);
        if (block == Blocks.STONECUTTER) {
            for (var holder : level.getRecipeManager().getRecipesFor(RecipeType.STONECUTTING,single,level))
                if (result(holder.value(), level, single, in.getValue(), outputs)) return true;
        }
        return false;
    }
    public static long operationsPerPattern(ItemStack stack, Map<? extends appeng.api.stacks.AEKey,Long> verifiedInputs) {
        if (!(stack.getItem() instanceof BlockItem item)) return 1;
        var block = item.getBlock();
        if (ADAPTERS.containsKey(block)) return 1;
        if (block == Blocks.FURNACE || block == Blocks.SMOKER || block == Blocks.BLAST_FURNACE || block == Blocks.STONECUTTER)
            return verifiedInputs.values().iterator().next();
        return 1;
    }
    private static <T extends Recipe<SingleRecipeInput>> boolean match(Level level, RecipeType<T> type,
            SingleRecipeInput single, long count, Map<AEItemKey,Long> outputs) {
        return level.getRecipeManager().getRecipeFor(type, single, level)
                .map(holder -> result(holder.value(),level,single,count,outputs)).orElse(false);
    }
    private static boolean result(Recipe<SingleRecipeInput> recipe, Level level, SingleRecipeInput single,
            long count, Map<AEItemKey,Long> outputs) {
        var actual = recipe.assemble(single,level.registryAccess());
        return !actual.isEmpty() && outputs.equals(Map.of(AEItemKey.of(actual),Math.multiplyExact(count,actual.getCount())));
    }
    private static boolean inscribe(Level level, Map<AEItemKey,Long> inputs, Map<AEItemKey,Long> outputs) {
        if (inputs.size() > 3 || outputs.size() > 3) return false;
        var slots = new ArrayList<AEItemKey>();
        for (var entry : inputs.entrySet()) {
            if (entry.getValue() < 1 || entry.getValue() > 3 - slots.size()) return false;
            for (int i=0; i<entry.getValue(); i++) slots.add(entry.getKey());
        }
        while (slots.size() < 3) slots.add(null);
        for (var holder : level.getRecipeManager().getAllRecipesFor(appeng.recipes.AERecipeTypes.INSCRIBER)) {
            var recipe = holder.value();
            var result = recipe.getResultItem();
            if (result.isEmpty() || !outputs.containsKey(AEItemKey.of(result))) continue;
            for (int i=0; i<3; i++) {
                var middle = slots.get(i);
                if (middle == null || !recipe.getMiddleInput().test(middle.toStack())) continue;
                for (int j=0; j<3; j++) if (i != j) {
                    var top = slots.get(j);
                    var bottom = slots.get(3-i-j);
                    if (!matches(recipe.getTopOptional(),top) || !matches(recipe.getBottomOptional(),bottom)) continue;
                    var actual = new HashMap<AEItemKey,Long>();
                    actual.put(AEItemKey.of(result),(long)result.getCount());
                    if (recipe.getProcessType() == appeng.recipes.handlers.InscriberProcessType.INSCRIBE) {
                        if (top != null) actual.merge(top,1L,Long::sum);
                        if (bottom != null) actual.merge(bottom,1L,Long::sum);
                    }
                    if (actual.equals(outputs)) return true;
                }
            }
        }
        return false;
    }
    private static boolean matches(Ingredient ingredient, AEItemKey item) {
        return item == null ? ingredient.isEmpty() : !ingredient.isEmpty() && ingredient.test(item.toStack());
    }
    private WorkshopMachines() {}
}
