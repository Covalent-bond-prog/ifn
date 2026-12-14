package com.covalent.ifn.mixin;

import com.covalent.ifn.item.NetworkBookEffects;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Mob.class)
abstract class LinkStormMobMixin {
    @Unique private int ifn$nextStrike;

    @Unique
    private static boolean ifn$forceMelee(Mob mob) {
        return mob.hasEffect(NetworkBookEffects.STORM) && mob.getTarget() != null
                && mob.isHolding(NetworkBookEffects::ranged);
    }

    @WrapWithCondition(method = "serverAiStep", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;tick()V"))
    private boolean ifn$skipRangedGoals(GoalSelector selector) {
        return !ifn$forceMelee((Mob) (Object) this);
    }

    @WrapWithCondition(method = "serverAiStep", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;tickRunningGoals(Z)V"))
    private boolean ifn$skipRunningRangedGoals(GoalSelector selector, boolean all) {
        return !ifn$forceMelee((Mob) (Object) this);
    }

    @WrapWithCondition(method = "serverAiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;customServerAiStep()V"))
    private boolean ifn$meleeInstead(Mob mob) {
        if (!ifn$forceMelee(mob)) return true;
        var target = mob.getTarget();
        if (target == null || !target.isAlive() || !mob.canAttack(target)) return false;
        mob.getLookControl().setLookAt(target, 30, 30);
        if (!mob.isWithinMeleeAttackRange(target)) {
            if (mob.getNavigation().isDone() || mob.tickCount % 5 == 0) mob.getNavigation().moveTo(target, 1.1);
        } else if (mob.tickCount >= ifn$nextStrike && mob.getSensing().hasLineOfSight(target)) {
            ifn$nextStrike = mob.tickCount + 20;
            mob.swing(InteractionHand.MAIN_HAND);
            if (mob.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
                mob.doHurtTarget(target);
            } else {
                target.hurt(mob.damageSources().mobAttack(mob), 2);
            }
        }
        return false;
    }
}
