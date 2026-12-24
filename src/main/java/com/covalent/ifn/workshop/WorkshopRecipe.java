package com.covalent.ifn.workshop;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.*;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.crafting.pattern.AEProcessingPattern;
import com.covalent.ifn.api.workshop.WorkshopMachines;
import java.util.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.Level;
import static com.covalent.ifn.workshop.WorkshopBlock.Kind;

record WorkshopRecipe(Map<AEKey,Long> inputs, Map<AEKey,Long> outputs, Map<AEItemKey,Long> containers,
                      Set<AEKey> fixed) {
    static WorkshopRecipe preview(IPatternDetails pattern, Level level) {
        var inputs = pattern.getInputs();
        var offer = new KeyCounter[inputs.length];
        for (int i = 0; i < inputs.length; i++) {
            var possible = inputs[i].getPossibleInputs();
            if (possible.length == 0) return null;
            var first = possible[0];
            offer[i] = new KeyCounter();
            offer[i].add(first.what(), Math.multiplyExact(first.amount(), inputs[i].getMultiplier()));
        }
        return prepare(pattern, offer, level);
    }

    static IPatternDetails decode(WorkshopController c, ItemStack stack) {
        if (stack.isEmpty()) return null;
        try {
            var details = PatternDetailsHelper.decodePattern(stack,c.getLevel());
            return supports(c, details) ? details : null;
        } catch (RuntimeException invalid) { return null; }
    }
    static boolean acceptsDevice(Kind kind, ItemStack stack) {
        return kind == Kind.PROCESSING ? stack.getItem() instanceof BlockItem : IndustrialRecipes.device(kind,stack);
    }
    static boolean supports(WorkshopController c, IPatternDetails pattern) {
        if (!c.kind().processing()) {
            if (c.kind() == Kind.NETWORK || c.kind() == Kind.LIGHTNING
                    || !(pattern instanceof IMolecularAssemblerSupportedPattern)) return false;
            if (c.kind().simulated()) {
                for (var input : pattern.getInputs()) {
                    var choices = input.getPossibleInputs();
                    if (choices.length == 0 || Arrays.stream(choices).anyMatch(s -> !(s.what() instanceof AEItemKey))) return false;
                }
            }
            return true;
        }
        if (!(pattern instanceof AEProcessingPattern p)) return false;
        var machine = c.getInternalInventory().getStackInSlot(0);
        if (!acceptsDevice(c.kind(),machine)) return false;
        if (c.kind() != Kind.PROCESSING) {
            var in = resources(p.getSparseInputs());
            var out = resources(p.getSparseOutputs());
            return in != null && out != null && IndustrialRecipes.matches(c.kind(),c.getLevel(),in,out);
        }
        var in = items(p.getSparseInputs());
        var out = items(p.getSparseOutputs());
        return in != null && out != null && WorkshopMachines.accepts(c.getLevel(),machine,in,out);
    }
    private static Map<AEKey,Long> resources(List<GenericStack> stacks) {
        var result = new LinkedHashMap<AEKey,Long>();
        for (var stack : stacks) if (stack != null) {
            var key = stack.what();
            if (!(key instanceof AEItemKey || key instanceof AEFluidKey) || stack.amount() <= 0) return null;
            result.merge(key,stack.amount(),Math::addExact);
        }
        return result;
    }
    private static Map<AEItemKey,Long> items(List<GenericStack> stacks) {
        var result = new LinkedHashMap<AEItemKey,Long>();
        for (var stack : stacks) if (stack != null) {
            if (!(stack.what() instanceof AEItemKey key) || stack.amount() <= 0) return null;
            result.merge(key,stack.amount(),Math::addExact);
        }
        return result;
    }
    static WorkshopRecipe prepare(IPatternDetails pattern, KeyCounter[] offered, Level level) {
        var templates = pattern.getInputs();
        if (offered.length != templates.length) return null;
        var inputs = new LinkedHashMap<AEKey,Long>();
        var leftovers = new LinkedHashMap<AEItemKey,Long>();
        var copy = new KeyCounter[offered.length];
        var fixed = new HashSet<AEKey>();
        for (int i=0; i<templates.length; i++) {
            var t = templates[i];
            long remaining = t.getMultiplier();
            copy[i] = new KeyCounter();
            for (var e : offered[i]) {
                long n = e.getLongValue();
                if (n == 0) continue;
                var key = e.getKey();
                if (n < 0 || !t.isValid(key, level)) return null;
                long unit = 0;
                for (var template : t.getPossibleInputs()) if (template.what().getPrimaryKey().equals(key.getPrimaryKey())) {
                    unit = template.amount();
                    break;
                }
                if (unit <= 0 || n % unit != 0 || n / unit > remaining) return null;
                remaining -= n / unit;
                var rest = t.getRemainingKey(key);
                if (rest instanceof AEItemKey item) leftovers.merge(item,n / unit,Math::addExact);
                else if (rest != null) return null;
                inputs.merge(key,n,Math::addExact);
                copy[i].add(key,n);
                if (rest != null || key.hasComponents() || key instanceof AEFluidKey) fixed.add(key);
            }
            if (remaining != 0) return null;
        }
        var outputs = resources(pattern.getOutputs());
        if (inputs.isEmpty() || outputs == null || outputs.isEmpty()) return null;
        if (pattern instanceof IMolecularAssemblerSupportedPattern craft) {
            var cells = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
            craft.fillCraftingGrid(copy,cells::set);
            for (var slot : copy) { slot.removeZeros(); if (!slot.isEmpty()) return null; }
            var grid = CraftingInput.of(3,3,cells);
            var actual = craft.assemble(grid,level);
            if (actual.isEmpty() || !outputs.equals(Map.of(AEItemKey.of(actual),(long)actual.getCount()))) return null;
            var returns = new HashMap<AEItemKey,Long>();
            for (var stack : craft.getRemainingItems(grid)) if (!stack.isEmpty())
                returns.merge(AEItemKey.of(stack),(long)stack.getCount(),Math::addExact);
            if (!leftovers.equals(returns)) return null;
        } else if (!(pattern instanceof AEProcessingPattern processing)
                || !inputs.equals(resources(processing.getSparseInputs()))
                || !outputs.equals(resources(processing.getSparseOutputs()))) return null;
        leftovers.forEach((k,n) -> outputs.merge(k,n,Math::addExact));
        for (var key : inputs.keySet()) if (outputs.containsKey(key)) fixed.add(key);
        return new WorkshopRecipe(inputs,outputs,leftovers,fixed);
    }
}
