package net.mcreator.jujutsucraft.addon.piercingblood;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Base client particle for the Piercing Blood VFX (Requirement 17.4).
 *
 * <p>Renders in a distinct bright blood red that is visually separable from the base mod's
 * darker blood particle: the base tint is a saturated, high-luminance red ({@link #BODY_R},
 * {@link #BODY_G}, {@link #BODY_B}). Subclasses/providers may override the colour via
 * {@link #setColor(float, float, float)} for effect-specific tinting.</p>
 *
 * <p>The particle is a billboard {@link TextureSheetParticle}: it fades its alpha out over its
 * lifetime, applies a light drag to its motion so emitted bursts settle, and uses whichever
 * {@link ParticleRenderType} the provider selected (additive glow or translucent body).</p>
 */
@OnlyIn(Dist.CLIENT)
public class BloodParticle extends TextureSheetParticle {

    /** Distinct bright blood red (body). Higher luminance + saturation than the base mod blood. */
    public static final float BODY_R = 0.90f;
    public static final float BODY_G = 0.06f;
    public static final float BODY_B = 0.10f;

    private final ParticleRenderType renderType;

    protected BloodParticle(ClientLevel level, double x, double y, double z,
                            double vx, double vy, double vz,
                            SpriteSet sprites, ParticleRenderType renderType,
                            float baseSize, int lifetimeTicks) {
        super(level, x, y, z, vx, vy, vz);
        this.renderType = renderType;

        this.xd = vx;
        this.yd = vy;
        this.zd = vz;

        // Distinct bright red body colour (Req 17.4).
        this.setColor(BODY_R, BODY_G, BODY_B);
        this.alpha = 1.0f;

        this.gravity = 0.0f;
        this.friction = 0.90f;
        this.hasPhysics = false;

        this.quadSize = baseSize * (0.75f + this.random.nextFloat() * 0.5f);
        this.lifetime = Math.max(1, lifetimeTicks);

        this.pickSprite(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return this.renderType;
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;

        if (this.age++ >= this.lifetime) {
            this.remove();
            return;
        }

        // Light drag so emitted motion eases off.
        this.xd *= this.friction;
        this.yd *= this.friction;
        this.zd *= this.friction;

        this.move(this.xd, this.yd, this.zd);

        // Fade alpha out over the back half of the lifetime.
        float lifeFraction = (float) this.age / (float) this.lifetime;
        if (lifeFraction > 0.5f) {
            this.alpha = 1.0f - (lifeFraction - 0.5f) / 0.5f;
        }
    }
}
