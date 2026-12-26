package com.covalent.ifn.client.guide;

import com.covalent.ifn.registry.IfnBlocks;
import com.covalent.ifn.sequence.SequenceRecipes;
import guideme.compiler.tags.RecipeTypeMappingSupplier;
import guideme.document.block.AlignItems;
import guideme.document.block.LytBlock;
import guideme.document.block.LytHBox;
import guideme.document.block.LytParagraph;
import guideme.document.block.LytSlot;
import guideme.document.block.LytVBox;
import guideme.document.block.recipes.LytStandardRecipeBox;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

public final class SequenceGuideRecipes implements RecipeTypeMappingSupplier {
    @Override
    public void collect(RecipeTypeMappings mappings) {
        mappings.add(SequenceRecipes.TYPE.get(), SequenceGuideRecipes::display);
    }

    private static LytBlock display(RecipeHolder<SequenceRecipes.Assembly> holder) {
        var recipe = holder.value();
        var assembler = IfnBlocks.SEQUENCE.get(recipe.tier());
        var level = Minecraft.getInstance().level;
        if (assembler == null || level == null || !SequenceRecipes.available(level.getRecipeManager()).contains(holder)) {
            return LytParagraph.of(Component.translatable("guide.ifn.sequence.unavailable", holder.id()).getString());
        }
        var steps = new LytVBox();
        if (recipe.tier().lightning()) {
            int pulses = recipe.steps().size() + 3;
            steps.append(LytParagraph.of(Component.translatable(recipe.tier() == com.covalent.ifn.sequence.SequenceBlock.Kind.LIGHTNING
                    ? "jei.ifn.sequence.dual" : "jei.ifn.sequence.single", pulses, pulses * 2).getString()));
        }
        for (int i = 0; i < recipe.steps().size(); i++) {
            var step = recipe.steps().get(i);
            steps.append(row(new ItemStack(step.item(), step.count()), Component.translatable("guide.ifn.sequence.step", i + 1,
                    SequenceRecipes.faceLabel(step.face()))));
        }
        var output = recipe.output();
        steps.append(row(recipe.getResultItem(level.registryAccess()), Component.translatable("guide.ifn.sequence.collect",
                SequenceRecipes.faceLabel(output.face()))));
        var block = assembler.get();
        return LytStandardRecipeBox.builder().icon(block).title(block.getName().getString())
                .customBody(steps).build(holder);
    }

    private static LytBlock row(ItemStack stack, Component label) {
        var row = new LytHBox();
        row.setAlignItems(AlignItems.CENTER);
        row.setGap(4);
        row.append(new LytSlot(stack));
        row.append(LytParagraph.of(label.getString() + " · " + stack.getHoverName().getString() + " ×" + stack.getCount()));
        return row;
    }
}
