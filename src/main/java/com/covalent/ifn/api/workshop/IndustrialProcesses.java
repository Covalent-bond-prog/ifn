package com.covalent.ifn.api.workshop;

import appeng.blockentity.misc.InscriberRecipes;
import appeng.recipes.handlers.InscriberProcessType;
import com.covalent.ifn.workshop.ServiceNode;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class IndustrialProcesses {
    private IndustrialProcesses() {}
    public record Result(ItemStack output,List<ItemStack> returns) {
        public Result {
            output=output.copy();
            returns=returns.stream().map(ItemStack::copy).toList();
        }
    }
    @FunctionalInterface public interface Resolver {

        Result resolve(Level level,List<ItemStack> inputs);
    }
    private static final Map<String,Resolver> extensions=new ConcurrentHashMap<>();
    private static final Set<String> MEK=Set.of("mekanism:crushing","mekanism:enriching","mekanism:smelting");
    public static void register(ResourceLocation operation, Resolver resolver) {
        String id=operation.toString();
        if (MEK.contains(id) || extensions.putIfAbsent(id,Objects.requireNonNull(resolver))!=null)
            throw new IllegalArgumentException("Duplicate industrial operation "+id);
    }

    public static void completed(BlockEntity source, ResourceLocation operation,List<ItemStack> inputs,Result actual,long runs) {
        if (!ServiceNode.watched(source) || !extensions.containsKey(operation.toString()) || inputs.size()!=actual.returns.size()) return;
        ServiceNode.capture(source,inputs,actual.returns,actual.output,operation.toString(),runs);
    }
    public static List<ItemStack> plates(List<ItemStack> slots,InscriberProcessType mode) {
        return mode==InscriberProcessType.PRESS ? Collections.nCopies(3,ItemStack.EMPTY)
                : List.of(slots.get(0),slots.get(1),ItemStack.EMPTY);
    }
    public static List<ItemStack> expand(List<ItemStack> slots,List<ItemStack> remaining) {
        var pos=CraftingInput.ofPositioned(3,3,slots);
        var grid=pos.input();
        var full=new ArrayList<>(Collections.nCopies(9,ItemStack.EMPTY));
        for (int i=0;i<Math.min(grid.size(),remaining.size());i++)
            full.set((pos.top()+i/grid.width())*3+pos.left()+i%grid.width(),remaining.get(i));
        return full;
    }
    public static Result resolve(Level level,String op,List<ItemStack> slots,boolean processing) {
        var manager=level.getRecipeManager();
        var reg=level.registryAccess();
        if (op.equals("craft") && slots.size()==9) {
            if (slots.stream().anyMatch(s->s.getCount()>1)) return null;
            var grid=CraftingInput.ofPositioned(3,3,slots).input();
            var recipe=manager.getRecipeFor(RecipeType.CRAFTING,grid,level).orElse(null);
            if (recipe==null) return null;
            var output=recipe.value().assemble(grid,reg);
            return new Result(output,expand(slots,recipe.value().getRemainingItems(grid)));
        }
        if (!processing) return null;
        if (op.equals("inscribe") && slots.size()==3) {
            if (slots.get(2).isEmpty() || slots.stream().anyMatch(s->s.getCount()>1)) return null;
            var recipe=InscriberRecipes.findRecipe(level,slots.get(2),slots.get(0),slots.get(1),true);
            return recipe==null ? null : new Result(recipe.getResultItem(),plates(slots,recipe.getProcessType()));
        }
        var extension=extensions.get(op);
        if (extension!=null) return extension.resolve(level,slots);
        if (slots.size()!=1 || slots.getFirst().isEmpty()) return null;
        var input=new SingleRecipeInput(slots.getFirst());
        if (MEK.contains(op)) {
            var type=BuiltInRegistries.RECIPE_TYPE.get(ResourceLocation.parse(op));
            if (type==null) return null;
            var result=mekResult(level,type,input);
            if (!result.isEmpty()) return new Result(result,List.of(ItemStack.EMPTY));

            if (!op.equals("mekanism:smelting")) return null;
            op="smelt";
        }
        if (input.item().getCount()!=1) return null;
        if (op.equals("charge")) {
            var recipe=appeng.blockentity.misc.ChargerRecipes.findRecipe(level,input.item());
            return recipe==null?null:new Result(recipe.result,List.of(ItemStack.EMPTY));
        }
        ItemStack result=switch(op) {
            case "smelt" -> manager.getRecipeFor(RecipeType.SMELTING,input,level).map(h->h.value().assemble(input,reg)).orElse(ItemStack.EMPTY);
            case "blast" -> manager.getRecipeFor(RecipeType.BLASTING,input,level).map(h->h.value().assemble(input,reg)).orElse(ItemStack.EMPTY);
            case "smoke" -> manager.getRecipeFor(RecipeType.SMOKING,input,level).map(h->h.value().assemble(input,reg)).orElse(ItemStack.EMPTY);
            default -> ItemStack.EMPTY;
        };
        return result.isEmpty()?null:new Result(result,List.of(ItemStack.EMPTY));
    }
    @SuppressWarnings("unchecked")
    private static ItemStack mekResult(Level level,RecipeType<?> raw,SingleRecipeInput input) {
        var type=(RecipeType<Recipe<SingleRecipeInput>>)raw;
        return level.getRecipeManager().getRecipeFor(type,input,level)
                .map(h->h.value().assemble(input,level.registryAccess())).orElse(ItemStack.EMPTY);
    }
}
