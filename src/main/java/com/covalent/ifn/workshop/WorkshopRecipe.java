package com.covalent.ifn.workshop;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.*;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.crafting.pattern.AEProcessingPattern;
import com.covalent.ifn.api.workshop.WorkshopMachines;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.Level;
import static com.covalent.ifn.workshop.WorkshopBlock.Kind;

record WorkshopRecipe(Map<AEKey,Long> inputs, Map<AEItemKey,Long> outputs, Map<AEItemKey,Long> containers) {
    static IPatternDetails decode(WorkshopController c, ItemStack stack) {
        if (stack.isEmpty()) return null;
        try {
            var details = PatternDetailsHelper.decodePattern(stack,c.getLevel());
            return supports(c, details) ? details : null;
        } catch (RuntimeException invalid) { return null; }
    }
    static boolean supports(WorkshopController c, IPatternDetails pattern) {
        if (c.kind() != Kind.PROCESSING) return c.kind() != Kind.NETWORK && pattern instanceof IMolecularAssemblerSupportedPattern;
        if (!(pattern instanceof AEProcessingPattern p)) return false;
        var in = items(p.getSparseInputs());
        var out = items(p.getSparseOutputs());
        return in != null && out != null && WorkshopMachines.accepts(c.getLevel(), c.getInternalInventory().getStackInSlot(0),in,out);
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
            }
            if (remaining != 0) return null;
        }
        var outputs = items(pattern.getOutputs());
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
        } else if (!(pattern instanceof AEProcessingPattern)) return null;
        leftovers.forEach((k,n) -> outputs.merge(k,n,Math::addExact));
        return new WorkshopRecipe(inputs,outputs,leftovers);
    }
}
