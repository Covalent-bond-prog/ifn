package com.covalent.ifn.mixin;

import com.covalent.ifn.item.ComputerNetworksItem;
import com.covalent.ifn.item.LinkStormTarget;
import com.covalent.ifn.item.NetworkBookEffects;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin({Player.class, Mob.class})
abstract class NetworkBookAttackMixin {
    @WrapOperation(method = {"attack", "doHurtTarget"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ifn$primaryHit(Entity entity, DamageSource source, float amount, Operation<Boolean> original,
            @Share("broadcast") LocalRef<List<Mob>> broadcast) {
        LivingEntity attacker = (LivingEntity) (Object) this;
        var weapon = attacker.getMainHandItem();
        if (!(weapon.getItem() instanceof ComputerNetworksItem) || !(entity instanceof LivingEntity target)
                || !(attacker.level() instanceof ServerLevel)) {
            return original.call(entity, source, amount);
        }
        float before = target.getHealth() + target.getAbsorptionAmount();
        boolean hit = ((LinkStormTarget) target).ifn$bookHit(source, () -> original.call(entity, source, amount));
        if (hit) {
            float damage = Math.min(amount, before - target.getHealth() - target.getAbsorptionAmount());
            broadcast.set(NetworkBookEffects.onHit(attacker, target, weapon, damage));
        }
        return hit;
    }

    @WrapOperation(method = "attack", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ifn$sweep(LivingEntity target, DamageSource source, float amount, Operation<Boolean> original,
            @Share("broadcast") LocalRef<List<Mob>> broadcast) {
        if (broadcast.get() != null && broadcast.get().contains(target)) return false;
        return original.call(target, source, amount);
    }
}
