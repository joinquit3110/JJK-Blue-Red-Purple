package net.mcreator.jujutsucraft.addon.piercingblood;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Custom {@link ParticleRenderType} for the Piercing Blood blood particles (Requirement 17.2).
 *
 * <p>Two variants are provided so the VFX can pick per-effect blending:</p>
 * <ul>
 *   <li>{@link #ADDITIVE} — glowing, energy-like blood (glow / spark / impact flash / arrow head).
 *       Uses {@code SRC_ALPHA, ONE} additive blending so overlapping particles brighten toward
 *       white-hot red, and leaves the depth buffer untouched so the glow layers cleanly.</li>
 *   <li>{@link #TRANSLUCENT} — solid-but-blended blood (trails / shards). Uses standard
 *       {@code SRC_ALPHA, ONE_MINUS_SRC_ALPHA} translucent blending with depth writes so the
 *       shapes read as physical blood rather than light.</li>
 * </ul>
 *
 * <p>Both bind the vanilla particle atlas ({@link TextureAtlas#LOCATION_PARTICLES}) and the
 * vanilla particle shader, matching the state pattern of
 * {@code ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT}.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class BloodParticleRenderType {

    /** Additive blending for glowing blood energy. */
    public static final ParticleRenderType ADDITIVE = new ParticleRenderType() {
        @Override
        public void begin(BufferBuilder builder, TextureManager textureManager) {
            RenderSystem.depthMask(false);
            RenderSystem.setShader(GameRenderer::getParticleShader);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public void end(Tesselator tesselator) {
            tesselator.end();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }

        @Override
        public String toString() {
            return "JJKBRP_BLOOD_ADDITIVE";
        }
    };

    /** Standard translucent blending for solid blood shapes. */
    public static final ParticleRenderType TRANSLUCENT = new ParticleRenderType() {
        @Override
        public void begin(BufferBuilder builder, TextureManager textureManager) {
            RenderSystem.depthMask(true);
            RenderSystem.setShader(GameRenderer::getParticleShader);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public void end(Tesselator tesselator) {
            tesselator.end();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }

        @Override
        public String toString() {
            return "JJKBRP_BLOOD_TRANSLUCENT";
        }
    };

    private BloodParticleRenderType() {
    }
}
