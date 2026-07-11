package net.mcreator.jujutsucraft.addon.piercingblood;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client-side {@link ParticleProvider}s for the Piercing Blood particles.
 *
 * <p>Each provider constructs a {@link BloodParticle} with per-effect size, lifetime, and render
 * type. The moving beam/trail body itself uses the base mod's red particle line so it visually
 * matches the original Piercing Blood style.</p>
 *
 * <p>Registration of these providers on {@code RegisterParticleProvidersEvent} is task 10.3 and is
 * intentionally not performed here.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class BloodParticleProviders {

    private BloodParticleProviders() {
    }

    /** {@code blood_glow}: small additive glowing motes converging toward the head/hands. */
    public static final class Glow implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Glow(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new BloodParticle(level, x, y, z, vx, vy, vz, this.sprites,
                    BloodParticleRenderType.TRANSLUCENT, 0.28f, 14);
        }
    }

    /** {@code blood_arrow}: small additive accent at the leading head. */
    public static final class Arrow implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Arrow(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new BloodParticle(level, x, y, z, vx, vy, vz, this.sprites,
                    BloodParticleRenderType.TRANSLUCENT, 0.56f, 7);
        }
    }

    /** {@code blood_impact_flash}: large, short-lived additive burst at a strike point. */
    public static final class ImpactFlash implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public ImpactFlash(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new BloodParticle(level, x, y, z, vx, vy, vz, this.sprites,
                    BloodParticleRenderType.TRANSLUCENT, 0.34f, 4);
        }
    }

    /** {@code blood_entity_impact}: compact pixel burst for blood striking a living target. */
    public static final class EntityImpact implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public EntityImpact(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new BloodParticle(level, x, y, z, vx, vy, vz, this.sprites,
                    BloodParticleRenderType.TRANSLUCENT, 0.52f, 6);
        }
    }

    /** {@code blood_block_impact}: block-chip blood splash for terrain collision/destruction. */
    public static final class BlockImpact implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public BlockImpact(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new BloodParticle(level, x, y, z, vx, vy, vz, this.sprites,
                    BloodParticleRenderType.TRANSLUCENT, 0.56f, 7);
        }
    }
}
