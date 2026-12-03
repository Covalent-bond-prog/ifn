package com.covalent.ifn.mixin;

import com.google.gson.*;
import com.covalent.ifn.sequence.SequenceRecipes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Map;

@Mixin(SimpleJsonResourceReloadListener.class)
abstract class LegacySequenceRecipesMixin {
    @Inject(method="prepare(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)Ljava/util/Map;",at=@At("RETURN"))
    private void ifn$readLegacy(ResourceManager resources,ProfilerFiller profiler,CallbackInfoReturnable<Map<ResourceLocation,JsonElement>> result){
        if(!((Object)this instanceof RecipeManager))return;
        resources.listResources("ifn_sequence",p->p.getPath().endsWith(".json")).forEach((path,resource)->{
            try(var reader=resource.openAsReader()){
                var obj=JsonParser.parseReader(reader).getAsJsonObject();
                obj.addProperty("type","ifn:sequence");
                result.getReturnValue().putIfAbsent(SequenceRecipes.migrateId(path),obj);
            }catch(Exception ex){throw new IllegalArgumentException("Invalid legacy sequence "+path,ex);}
        });
    }
}
