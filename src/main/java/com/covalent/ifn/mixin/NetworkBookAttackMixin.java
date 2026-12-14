package com.covalent.ifn.mixin;

import com.covalent.ifn.item.ComputerNetworksItem;
import com.covalent.ifn.item.NetworkBookEffects;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Player.class, Mob.class})
abstract class NetworkBookAttackMixin {
    @WrapOperation(method = {"attack", "doHurtTarget"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ifn$primaryHit(Entity entity, DamageSource source, float amount, Operation<Boolean> original) {
        LivingEntity attacker = (LivingEntity) (Object) this;
        var weapon = attacker.getMainHandItem();
        if (!(weapon.getItem() instanceof ComputerNetworksItem) || !(entity instanceof LivingEntity target)
                || !(attacker.level() instanceof ServerLevel)) {
            return original.call(entity, source, amount);
        }
        float before = target.getHealth() + target.getAbsorptionAmount();
        boolean hit = original.call(entity, source, amount);
        if (hit) {
            float damage = Math.min(amount, before - target.getHealth() - target.getAbsorptionAmount());
            NetworkBookEffects.onHit(attacker, target, weapon, damage);
        }
        return hit;
    }
}
