package com.covalent.ifn.mixin;

import appeng.core.AppEngClient;
import com.covalent.ifn.client.guide.FactoryGuideTags;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import guideme.GuideBuilder;
import guideme.compiler.TagCompiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AppEngClient.class, remap = false)
public abstract class FactoryGuideMixin {
    @ModifyExpressionValue(method = "createGuide", at = @At(value = "INVOKE",
            target = "Lguideme/Guide;builder(Lnet/minecraft/resources/ResourceLocation;)Lguideme/GuideBuilder;"))
    private GuideBuilder ifn$registerGuideTags(GuideBuilder builder) {
        return builder.extension(TagCompiler.EXTENSION_POINT, new FactoryGuideTags());
    }
}
