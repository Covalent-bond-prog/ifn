package com.covalent.ifn.mixin;

import com.covalent.ifn.registry.IfnAttachments;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.Map;

@Mixin(LivingEntityRenderer.class)
abstract class LinkStormHeadMixin {
    @Shadow protected EntityModel<?> model;

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
    private void ifn$inflate(LivingEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
            int light, CallbackInfo ci, @Share("scales") LocalRef<Map<ModelPart, Vector3f>> scales) {
        Integer enchantment = entity.getExistingDataOrNull(IfnAttachments.STORM_ENCHANTMENT);
        if (enchantment == null || enchantment <= 0) return;
        float scale = 1.0F + Math.min(enchantment, 10) * 6 / 100.0F;
        var parts = new IdentityHashMap<ModelPart, Vector3f>();
        if (model instanceof HeadedModel headed) {
            parts.put(headed.getHead(), null);
            if (model instanceof HumanoidModel<?> humanoid) parts.put(humanoid.hat, null);
        } else if (model instanceof BookHeadParts ageable) {
            ageable.ifn$heads().forEach(part -> parts.put(part, null));
        } else if (model instanceof HierarchicalModel<?> hierarchy) {
            hierarchy.getAnyDescendantWithName("head").ifPresent(head -> parts.put(head, null));
        }
        parts.replaceAll((part, unused) -> {
            var previous = new Vector3f(part.xScale, part.yScale, part.zScale);
            part.xScale *= scale;
            part.yScale *= scale;
            part.zScale *= scale;
            return previous;
        });
        scales.set(parts);
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void ifn$restore(LivingEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
            int light, CallbackInfo ci, @Share("scales") LocalRef<Map<ModelPart, Vector3f>> scales) {
        if (scales.get() == null) return;
        scales.get().forEach((part, previous) -> {
            part.xScale = previous.x;
            part.yScale = previous.y;
            part.zScale = previous.z;
        });
    }
}
