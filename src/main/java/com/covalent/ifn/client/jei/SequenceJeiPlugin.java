package com.covalent.ifn.client.jei;

import com.covalent.ifn.client.SequenceScreen;
import com.covalent.ifn.registry.IfnBlocks;
import com.covalent.ifn.sequence.SequenceBlock;
import com.covalent.ifn.sequence.SequenceRecipes;
import mezz.jei.api.*;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import java.util.*;

@JeiPlugin
public final class SequenceJeiPlugin implements IModPlugin {
    public record Page(RecipeHolder<SequenceRecipes.Assembly> holder,int first){}
    private static final int PER_PAGE=6;
    public static final RecipeType<Page> TYPE=RecipeType.create("ifn","sequence",Page.class);
    public ResourceLocation getPluginUid(){return ResourceLocation.parse("ifn:sequences");}
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(SequenceScreen.class, new IGuiContainerHandler<SequenceScreen>() {
            @Override public List<Rect2i> getGuiExtraAreas(SequenceScreen screen) {
                return screen.getExclusionZones();
            }
        });
    }
    public void registerCategories(IRecipeCategoryRegistration r){r.addRecipeCategories(new Category(r.getJeiHelpers().getGuiHelper()));}
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r){
        IfnBlocks.SEQUENCE.forEach((kind,block)->{if(kind.faces>0)r.addRecipeCatalyst(new ItemStack(block.get()),TYPE);});
    }
    public void registerRecipes(IRecipeRegistration r){
        var world=Minecraft.getInstance().level;
        if(world==null)return;
        var pages=new ArrayList<Page>();
        for(var holder:SequenceRecipes.available(world.getRecipeManager())){
            if(!IfnBlocks.SEQUENCE.containsKey(holder.value().tier()))continue;
            for(int n=0;n<holder.value().steps().size();n+=PER_PAGE)pages.add(new Page(holder,n));
        }
        r.addRecipes(TYPE,pages);
    }
    private static final class Category implements IRecipeCategory<Page>{
        private final IDrawable icon;
        Category(IGuiHelper gui){icon=gui.createDrawableItemStack(new ItemStack(IfnBlocks.SEQUENCE.get(SequenceBlock.Kind.BASIC).get()));}
        public RecipeType<Page> getRecipeType(){return TYPE;}
        public int getWidth(){return 156;}
        public int getHeight(){return 113;}
        public IDrawable getIcon(){return icon;}
        public Component getTitle(){return Component.translatable("jei.ifn.sequence");}
        public ResourceLocation getRegistryName(Page p){return p.holder().id();}
        public void setRecipe(IRecipeLayoutBuilder b,Page page,IFocusGroup focus){
            var r=page.holder().value();
            for(int j=0;j<Math.min(PER_PAGE,r.steps().size()-page.first());j++){
                var step=r.steps().get(page.first()+j);
                b.addSlot(RecipeIngredientRole.INPUT,5+51*(j%3),23+26*(j/3)).setStandardSlotBackground()
                    .addItemStack(new ItemStack(step.item(),step.count()));
            }
            b.addSlot(RecipeIngredientRole.OUTPUT,132,79).setOutputSlotBackground().addItemStack(r.getResultItem(Minecraft.getInstance().level.registryAccess()));
        }
        public void draw(Page page,IRecipeSlotsView slots,GuiGraphics g,double mx,double my){
            var r=page.holder().value();var font=Minecraft.getInstance().font;
            var title = r.tier() == SequenceBlock.Kind.LIGHTNING ? Component.translatable("jei.ifn.sequence.lightning")
                    : IfnBlocks.SEQUENCE.get(r.tier()).get().getName();
            g.drawString(font,font.plainSubstrByWidth(title.getString(),r.steps().size()>PER_PAGE ? 115 : 150),3,3,0xff234b58,false);
            int count=r.steps().size(),pages=(count+PER_PAGE-1)/PER_PAGE;
            if(pages>1){String number=(1+page.first()/PER_PAGE)+"/"+pages;g.drawString(font,number,153-font.width(number),3,0xff525d65,false);}
            g.fill(2,16,154,17,0xff72969c);
            for(int j=0;j<Math.min(PER_PAGE,count-page.first());j++){
                int x=25+51*(j%3),y=22+26*(j/3);
                g.drawString(font,"#"+(page.first()+j+1),x,y,0xff62666a,false);
                g.drawString(font,SequenceRecipes.faceLabel(r.steps().get(page.first()+j).face()),x,y+10,0xff165864,false);
            }
            g.fill(2,74,154,75,0xff72969c);
            g.drawString(font, r.tier().lightning() ? Component.translatable("jei.ifn.sequence.collapse")
                    : Component.translatable("jei.ifn.sequence.parallel", r.tier().maxParallel),
                    4, 102, 0xff505860, false);
            g.drawString(font,Component.translatable("jei.ifn.sequence.take",SequenceRecipes.faceLabel(r.output().face())),4,78,0xff165864,false);
            if (r.tier().lightning()) {
                int pulses = count + SequenceBlock.Kind.OVERLOAD.lightningCost(true);
                g.drawString(font, Component.translatable(r.tier() == SequenceBlock.Kind.LIGHTNING
                        ? "jei.ifn.sequence.dual" : "jei.ifn.sequence.single", pulses, pulses * 2), 4, 90, 0xff505860, false);
            } else g.drawString(font,(count*r.tier().step+r.tier().assembly)+" t   "+((count+1)*r.tier().cost)+" FE",4,90,0xff505860,false);
        }
    }
}
