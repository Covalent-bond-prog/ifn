package com.covalent.ifn.workshop;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import static com.covalent.ifn.workshop.WorkshopBlock.Kind;

final class IndustrialRecipes {
    private static final ResourceLocation PUMP = ResourceLocation.parse("immersiveengineering:fluid_pump");
    private static final ResourceLocation CORE = ResourceLocation.parse("oritech:machine_core_7");
    private static final String IE = "blusunrize.immersiveengineering.api.crafting.";
    private static final Map<String,String> LIQUID = Map.of("refinery",IE+"RefineryRecipe", "mixer",IE+"MixerRecipe",
            "fermenter",IE+"FermenterRecipe", "squeezer",IE+"SqueezerRecipe");
    private static final Set<String> DRY = Set.of("assembler", "atomic_forge", "foundry", "centrifuge", "pulverizer");
    private static final Map<RecipeManager,Index> CACHE = new WeakHashMap<>();
    private IndustrialRecipes() {}

    static boolean device(Kind kind, ItemStack stack) {
        var id = kind == Kind.PETROCHEMICAL ? PUMP : kind == Kind.PANDORA ? CORE : null;
        return id != null && !stack.isEmpty() && ModList.get().isLoaded(id.getNamespace())
                && id.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static boolean matches(Kind kind, Level level, Map<AEKey,Long> inputs, Map<AEKey,Long> outputs) {
        if (inputs.isEmpty() || outputs.isEmpty()) return false;
        var primary = outputs.keySet().iterator().next();
        for (var rule : index(level.getRecipeManager()).products.getOrDefault(primary,List.of())) {
            if (rule.kind == kind && rule.matches(inputs,outputs)) return true;
        }
        return false;
    }

    private record Demand(int amount, Predicate<AEKey> accepts) {
        static Demand item(Ingredient ingredient, int count) {
            return new Demand(count,key -> key instanceof AEItemKey item && ingredient.test(item.toStack(count)));
        }
        static Demand fluid(SizedFluidIngredient ingredient) {
            int amount = ingredient.amount();
            return new Demand(amount,key -> key instanceof AEFluidKey fluid && ingredient.test(fluid.toStack(amount)));
        }
    }

    private record Rule(Kind kind, List<Demand> needs, Map<AEKey,Long> products, Ingredient catalyst) {
        boolean matches(Map<AEKey,Long> inputs, Map<AEKey,Long> outputs) {
            var available = new LinkedHashMap<>(inputs);
            if (!catalyst.isEmpty()) {
                if (outputs.size() != products.size()+1) return false;
                var returned = new HashMap<>(outputs);
                for (var product : products.entrySet())
                    if (!returned.remove(product.getKey(),product.getValue())) return false;
                var item = returned.keySet().iterator().next();
                if (!(item instanceof AEItemKey key) || returned.get(item) != 1L
                        || !available.remove(key,1L) || !catalyst.test(key.toStack())) return false;
            } else if (!products.equals(outputs)) return false;
            if (available.size() > needs.size()) return false;
            long total = 0;
            for (var demand : needs) total += demand.amount;
            for (long amount : available.values()) {
                if (amount <= 0 || amount > total) return false;
                total -= amount;
            }
            return total == 0 && assign(0,available);
        }

        private boolean assign(int slot, Map<AEKey,Long> left) {
            if (slot == needs.size()) return left.values().stream().allMatch(n -> n == 0);
            var demand = needs.get(slot);
            for (var entry : left.entrySet()) {
                long n = entry.getValue();
                if (n < demand.amount || !demand.accepts.test(entry.getKey())) continue;
                entry.setValue(n-demand.amount);
                if (assign(slot+1,left)) return true;
                entry.setValue(n);
            }
            return false;
        }
    }

    private record Index(Collection<RecipeHolder<?>> generation, Map<AEKey,List<Rule>> products) {}

    private static synchronized Index index(RecipeManager manager) {
        var generation = manager.getRecipes();
        var index = CACHE.get(manager);
        if (index != null && index.generation == generation) return index;
        var products = new HashMap<AEKey,List<Rule>>();
        for (var holder : generation) {
            var recipe = holder.value();
            var name = recipe.getClass().getName();
            if (!LIQUID.containsValue(name) && !name.equals("rearth.oritech.init.recipes.OritechRecipe")) continue;
            try {
                var type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
                if (type == null) continue;
                Rule rule;
                if (type.getNamespace().equals("immersiveengineering") && name.equals(LIQUID.get(type.getPath())))
                    rule = liquid(recipe,type.getPath().equals("refinery"));
                else if (type.getNamespace().equals("oritech") && DRY.contains(type.getPath())
                        && name.equals("rearth.oritech.init.recipes.OritechRecipe")) rule = dry(recipe);
                else continue;
                if (rule == null || rule.needs.isEmpty() || rule.needs.size()>8
                        || rule.needs.stream().anyMatch(d -> d.amount <= 0)) continue;
                for (var output : rule.products.keySet())
                    products.computeIfAbsent(output,key -> new ArrayList<>()).add(rule);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError invalid) {
                com.mojang.logging.LogUtils.getLogger().warn("Skipping incompatible workshop recipe {}",holder.id(),invalid);
            }
        }
        index = new Index(generation,products);
        CACHE.put(manager,index);
        return index;
    }

    private static Rule liquid(Recipe<?> recipe, boolean refinery) throws ReflectiveOperationException {
        var needs = new ArrayList<Demand>();
        var fluids = (List<?>) read(recipe,"getFluidInputs");
        if (fluids != null) for (var input : fluids) needs.add(Demand.fluid((SizedFluidIngredient)input));
        for (var input : (List<?>)read(recipe,"getItemInputs"))
            needs.add(Demand.item((Ingredient)read(input,"getBaseIngredient"),(int)read(input,"getCount")));
        var products = new HashMap<AEKey,Long>();
        for (var output : (List<?>)read(recipe,"getFluidOutputs")) {
            var fluid = (FluidStack)output;
            if (fluid.isEmpty()) return null;
            products.merge(AEFluidKey.of(fluid),(long)fluid.getAmount(),Math::addExact);
        }
        if (products.isEmpty()) return null;
        for (var output : (List<?>)read(recipe,"getItemOutputs")) {
            var item = (ItemStack)output;
            if (!item.isEmpty()) products.merge(AEItemKey.of(item),(long)item.getCount(),Math::addExact);
        }
        var catalyst = refinery ? (Ingredient)recipe.getClass().getField("catalyst").get(recipe) : Ingredient.EMPTY;
        return new Rule(Kind.PETROCHEMICAL,needs,products,catalyst);
    }

    private static Rule dry(Recipe<?> recipe) throws ReflectiveOperationException {
        var fluid = read(recipe,"getFluidInput");
        if (!fluid.equals(fluid.getClass().getField("EMPTY").get(null))
                || !((List<?>)read(recipe,"getFluidOutputs")).isEmpty()) return null;
        var needs = new ArrayList<Demand>();
        for (var ingredient : recipe.getIngredients()) needs.add(Demand.item(ingredient,1));
        var products = new HashMap<AEKey,Long>();
        for (var output : (List<?>)read(recipe,"getResults")) {
            var item = (ItemStack)output;
            if (item.isEmpty()) return null;
            products.merge(AEItemKey.of(item),(long)item.getCount(),Math::addExact);
        }
        return new Rule(Kind.PANDORA,needs,products,Ingredient.EMPTY);
    }

    private static Object read(Object value, String getter) throws ReflectiveOperationException {
        return value.getClass().getMethod(getter).invoke(value);
    }
}
