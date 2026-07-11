package net.mcreator.jujutsucraft.addon.tenshadows.ability.water;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** Short-lived cyan energy particle that never falls or collides with the ground. */
@OnlyIn(Dist.CLIENT)
final class PiercingWaterParticle extends TextureSheetParticle {
    private final ParticleRenderType renderType;

    PiercingWaterParticle(ClientLevel level, double x, double y, double z,
            double vx, double vy, double vz, SpriteSet sprites,
            ParticleRenderType renderType, float size, int lifetimeTicks) {
        super(level, x, y, z, vx, vy, vz);
        this.renderType = renderType;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        setColor(1.0F, 1.0F, 1.0F);
        alpha = 1.0F;
        gravity = 0.0F;
        friction = 0.90F;
        hasPhysics = false;
        quadSize = size * (0.75F + random.nextFloat() * 0.5F);
        lifetime = Math.max(1, lifetimeTicks);
        pickSprite(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return renderType;
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        xd *= friction;
        yd *= friction;
        zd *= friction;
        move(xd, yd, zd);
        float progress = age / (float)lifetime;
        if (progress > 0.5F) {
            alpha = 1.0F - (progress - 0.5F) / 0.5F;
        }
    }
}
