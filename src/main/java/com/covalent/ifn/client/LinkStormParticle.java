package com.covalent.ifn.client;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = IfnMod.MODID, value = Dist.CLIENT)
public final class LinkStormParticle extends TextureSheetParticle {
    private static final int RING_SIZE = 10;
    private static SpriteSet glyphs;
    private final LivingEntity target;
    private final double phase;

    static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        glyphs = sprites;
        return (type, level, x, y, z, vx, vy, vz) -> {
            var burst = new LinkStormParticle(level, x, y, z, null);
            burst.setParticleSpeed(vx, vy * 0.55, vz);
            burst.friction = 0.84F;
            burst.setColor(1.0F, 0.62F + burst.random.nextFloat() * 0.32F, 0.26F);
            return burst;
        };
    }

    @SubscribeEvent
    public static void orbit(EntityTickEvent.Post event) {
        if (!(event.getEntity().level() instanceof ClientLevel level)
                || !(event.getEntity() instanceof LivingEntity target)
                || !target.hasData(IfnAttachments.STORM_ENCHANTMENT) || !target.isAlive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(target.position()) > 32 * 32
                || (mc.getCameraEntity() == target && mc.options.getCameraType().isFirstPerson())) return;
        ParticleStatus density = mc.options.particles().get();
        if (density == ParticleStatus.MINIMAL || (density == ParticleStatus.DECREASED && target.tickCount % 2 != 0)) return;
        mc.particleEngine.add(new LinkStormParticle(level, target.getX(), target.getEyeY(), target.getZ(), target));
    }

    private LinkStormParticle(ClientLevel level, double x, double y, double z, LivingEntity target) {
        super(level, x, y, z);
        this.target = target;
        hasPhysics = false;
        pickSprite(glyphs);
        quadSize = 0.096F;
        if (target == null) {
            phase = 0;
            lifetime = 10 + random.nextInt(5);
        } else {
            phase = (target.tickCount % RING_SIZE) * Math.TAU / RING_SIZE;
            lifetime = RING_SIZE;
            setColor(0.74F, 0.44F, 1.0F);
            followHead();
            xo = this.x;
            yo = this.y;
            zo = this.z;
        }
    }

    private void followHead() {
        double angle = phase + target.tickCount * 0.16;
        double radius = Math.clamp(target.getBbWidth() * 0.65 + 0.42, 0.45, 1.6);
        setPos(target.getX() + Math.cos(angle) * radius,
                target.getEyeY() + 0.27 + 0.17 * Math.sin(angle + target.tickCount * 0.06),
                target.getZ() + Math.sin(angle) * radius);
    }

    @Override
    public void tick() {
        if (target == null) {
            super.tick();
            alpha = Math.clamp((lifetime - age) / 6.0F, 0.0F, 1.0F);
            return;
        }
        if (++age >= lifetime || !target.isAlive() || !target.hasData(IfnAttachments.STORM_ENCHANTMENT)) {
            remove();
            return;
        }
        xo = x;
        yo = y;
        zo = z;
        followHead();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return LightTexture.FULL_BRIGHT;
    }
}
