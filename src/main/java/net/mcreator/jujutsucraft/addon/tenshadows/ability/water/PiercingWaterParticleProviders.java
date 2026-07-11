package net.mcreator.jujutsucraft.addon.tenshadows.ability.water;

import net.mcreator.jujutsucraft.addon.piercingblood.BloodParticleRenderType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** Piercing Blood-style providers using cyan water-energy sprites. */
@OnlyIn(Dist.CLIENT)
public final class PiercingWaterParticleProviders {
    private PiercingWaterParticleProviders() {
    }

    public static final class Glow extends Provider {
        public Glow(SpriteSet sprites) { super(sprites, 0.28F, 14); }
    }

    public static final class EntityImpact extends Provider {
        public EntityImpact(SpriteSet sprites) { super(sprites, 0.52F, 6); }
    }

    public static final class BlockImpact extends Provider {
        public BlockImpact(SpriteSet sprites) { super(sprites, 0.56F, 7); }
    }

    private abstract static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        private final float size;
        private final int lifetime;

        Provider(SpriteSet sprites, float size, int lifetime) {
            this.sprites = sprites;
            this.size = size;
            this.lifetime = lifetime;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                double x, double y, double z, double vx, double vy, double vz) {
            return new PiercingWaterParticle(level, x, y, z, vx, vy, vz, sprites,
                    BloodParticleRenderType.TRANSLUCENT, size, lifetime);
        }
    }
}
