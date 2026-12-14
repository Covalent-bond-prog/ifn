package com.covalent.ifn.mixin;

import com.covalent.ifn.item.LinkStormDamage;
import com.covalent.ifn.item.LinkStormTarget;
import com.covalent.ifn.item.NetworkBookEffects;
import com.covalent.ifn.registry.IfnAttachments;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

@Mixin(LivingEntity.class)
abstract class LinkStormTargetMixin implements LinkStormTarget {
    @Shadow protected float lastHurt;
    @Unique private DamageSource ifn$bookSource;

    @Override
    public boolean ifn$bookHit(DamageSource source, BooleanSupplier hit) {
        DamageSource previous = ifn$bookSource;
        ifn$bookSource = source;
        try {
            return hit.getAsBoolean();
        } finally {
            ifn$bookSource = previous;
        }
    }

    @Unique
    private boolean ifn$isAttack(DamageSource source) {
        return source.getEntity() instanceof LivingEntity && (source == ifn$bookSource
                || source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.STING)
                || source.is(DamageTypes.SONIC_BOOM) || source.is(DamageTypeTags.IS_PROJECTILE));
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;invulnerableTime:I", opcode = org.objectweb.asm.Opcodes.GETFIELD))
    private int ifn$allowFollowUp(int cooldown, DamageSource source, float amount) {
        LivingEntity target = (LivingEntity) (Object) this;
        return cooldown > 10 && target.hasEffect(NetworkBookEffects.STORM) && ifn$isAttack(source) ? 0 : cooldown;
    }

    @Inject(method = "hurt", at = @At("RETURN"))
    private void ifn$followUp(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity target = (LivingEntity) (Object) this;
        if (cir.getReturnValueZ() && source != ifn$bookSource && target.hasEffect(NetworkBookEffects.STORM)
                && ifn$isAttack(source)) {
            NetworkBookEffects.strike((LivingEntity) source.getEntity(), target, 0, 0);
        }
    }

    @Inject(method = "onEffectRemoved", at = @At("TAIL"))
    private void ifn$endStorm(MobEffectInstance effect, CallbackInfo ci) {
        LivingEntity target = (LivingEntity) (Object) this;
        if (!effect.is(NetworkBookEffects.STORM) || !(target.level() instanceof ServerLevel world)) return;
        target.removeData(IfnAttachments.STORM_ENCHANTMENT);
        if (effect.getDuration() == 0 && target.isAlive()) {
            ifn$detonate(LinkStormDamage.resolveOwner(world, target), effect.getAmplifier() + 1);
        }
        target.removeData(IfnAttachments.STORM_OWNER);
    }

    @Override
    public void ifn$detonate(LivingEntity attacker, int level) {
        LivingEntity target = (LivingEntity) (Object) this;
        if (!(target.level() instanceof ServerLevel world)) return;
        int cooldown = target.invulnerableTime;
        float previousDamage = lastHurt;
        try {
            target.invulnerableTime = 0;
            var source = new LinkStormDamage(world, attacker, target.getExistingDataOrNull(IfnAttachments.STORM_OWNER));
            target.hurt(source, Math.min(255, level) * 2.0F);
        } finally {
            target.invulnerableTime = cooldown;
            lastHurt = previousDamage;
        }
        world.sendParticles(NetworkBookEffects.STORM_GLYPH.get(), target.getX(), target.getEyeY(), target.getZ(),
                22, 0.08, 0.08, 0.08, 0.18);
        world.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getEyeY(), target.getZ(),
                12, 0.25, 0.2, 0.25, 0.12);
    }
}
