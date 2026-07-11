package net.mcreator.jujutsucraft.addon.limb;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Random;
import net.mcreator.jujutsucraft.addon.limb.ClientLimbCache;
import net.mcreator.jujutsucraft.addon.limb.LimbRegrowthClientState;
import net.mcreator.jujutsucraft.addon.limb.LimbState;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Client render layer for the visual regrowth effect while a limb is reversing.
 *
 * <p>Instead of scaling a limb uniformly from its center, this layer grows the limb lengthwise from
 * its attachment point (shoulder for arms, hip for legs) and stacks four concentric tissue layers
 * &mdash; bone, muscle, flesh and skin &mdash; that all advance simultaneously but on staggered,
 * slightly randomized schedules. The result reads as a limb knitting itself back together from the
 * inside out and from the joint outward.</p>
 *
 * <p>After a limb finishes regrowing it briefly renders as bare skin (no clothing) until
 * {@link LimbRegrowthClientState} clears its delay window, at which point the normal clothed model
 * resumes.</p>
 */
public class LimbRegrowthLayer
extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** Width and height of the generated procedural textures in pixels. */
    private static final int TEX_SIZE = 16;
    /** Lazily created procedural texture for the bone layer. */
    private static ResourceLocation boneTex;
    /** Lazily created procedural texture for the muscle layer. */
    private static ResourceLocation muscleTex;
    /** Lazily created procedural texture for the flesh layer. */
    private static ResourceLocation fleshTex;
    /** Lazily created procedural texture for the brain. */
    private static ResourceLocation brainTex;

    /**
     * Concentric tissue layers rendered from innermost to outermost.
     *
     * <p>{@code radius} is the fraction of the limb's normal cross-section the layer occupies, so
     * inner tissues sit inside outer ones. {@code start}/{@code end} define the portion of overall
     * regrowth progress over which the layer grows, giving the staggered bone &rarr; muscle &rarr;
     * flesh &rarr; skin reveal.</p>
     */
    private enum Tissue {
        BONE(0.45f, 0.00f, 0.40f),
        MUSCLE(0.70f, 0.12f, 0.62f),
        FLESH(0.88f, 0.28f, 0.84f),
        SKIN(1.00f, 0.45f, 1.00f);

        private final float radius;
        private final float start;
        private final float end;

        private Tissue(float radius, float start, float end) {
            this.radius = radius;
            this.start = start;
            this.end = end;
        }

        private ResourceLocation texture() {
            return switch (this) {
                case BONE -> LimbRegrowthLayer.getOrCreateBoneTexture();
                case MUSCLE -> LimbRegrowthLayer.getOrCreateMuscleTexture();
                case FLESH -> LimbRegrowthLayer.getOrCreateFleshTexture();
                // The skin layer is drawn with the player's live skin texture, not a procedural one.
                case SKIN -> throw new IllegalStateException("skin layer uses the live player skin texture");
            };
        }
    }

    /**
     * Creates the regrowth layer for a player renderer.
     *
     * @param parent parent renderer/model provider
     */
    public LimbRegrowthLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    /**
     * Renders the regrowing tissue stack for any reversing limb, or the bare-skin limb during the
     * post-regrowth clothing delay.
     *
     * @param poseStack active pose stack
     * @param buffer buffer source used for drawing
     * @param light packed light value
     * @param entity rendered player
     * @param limbSwing vanilla animation input
     * @param limbSwingAmount vanilla animation input
     * @param partialTick partial tick interpolation value
     * @param ageInTicks vanilla animation input
     * @param headYaw head yaw value
     * @param headPitch head pitch value
     */
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, AbstractClientPlayer entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch) {
        int entityId = entity.getId();
        ClientLimbCache.EntityLimbSnapshot snapshot = ClientLimbCache.get(entityId);
        boolean anyDelay = LimbRegrowthClientState.hasAnyDelay(entityId);
        if (snapshot == null && !anyDelay) {
            return;
        }
        PlayerModel<?> model = this.getParentModel();
        for (LimbType type : LimbType.values()) {
            LimbState state = snapshot != null ? snapshot.getState(type) : LimbState.INTACT;
            boolean reversing = state == LimbState.REVERSING;
            boolean clothingDelay = LimbRegrowthClientState.isInClothingDelay(entityId, type);
            if (!reversing && !clothingDelay) {
                continue;
            }
            float progress = reversing && snapshot != null ? snapshot.getRegenProgress(type) : 1.0f;
            ModelPart part = LimbRegrowthLayer.getModelPart(model, type);
            LimbRegrowthLayer.renderTissues(poseStack, buffer, light, part, type, entityId, progress, reversing, entity.getSkinTextureLocation());
        }
    }

    /**
     * Public entry point used by the first-person renderer to draw a single arm's regrowth tissue
     * (or bare skin during the clothing delay) onto the first-person arm model part.
     *
     * @param poseStack active pose stack, already positioned for the arm
     * @param buffer buffer source used for drawing
     * @param light packed light value
     * @param armPart the (posed) first-person arm model part
     * @param type limb type (an arm)
     * @param entityId rendered entity id, used to seed per-limb randomness
     * @param progress overall regrowth progress in the range {@code 0.0f-1.0f}
     * @param reversing {@code true} while actively reversing, {@code false} during the bare-skin delay
     * @param skinTexture the player's live skin texture
     */
    public static void renderArmRegrowth(PoseStack poseStack, MultiBufferSource buffer, int light, ModelPart armPart, LimbType type, int entityId, float progress, boolean reversing, ResourceLocation skinTexture) {
        LimbRegrowthLayer.renderTissues(poseStack, buffer, light, armPart, type, entityId, progress, reversing, skinTexture);
    }

    /**
     * Renders each tissue layer for one limb, growing it lengthwise from its joint pivot.
     *
     * @param poseStack active pose stack
     * @param buffer buffer source used for drawing
     * @param light packed light value
     * @param part model part for the limb being regrown
     * @param type limb type being regrown
     * @param entityId rendered entity id, used to seed per-limb randomness
     * @param progress overall regrowth progress in the range {@code 0.0f-1.0f}
     * @param reversing {@code true} while actively reversing, {@code false} during the bare-skin delay
     * @param skinTexture the rendered player's live skin texture, used for the outer skin layer
     */
    private static void renderTissues(PoseStack poseStack, MultiBufferSource buffer, int light, ModelPart part, LimbType type, int entityId, float progress, boolean reversing, ResourceLocation skinTexture) {
        float origXScale = part.xScale;
        float origYScale = part.yScale;
        float origZScale = part.zScale;
        boolean origVisible = part.visible;
        part.visible = true;
        if (!reversing) {
            // Post-regrowth bare-skin window: the limb is whole, shown as the real skin with no clothing.
            LimbRegrowthLayer.renderSkinFull(poseStack, buffer, light, part, skinTexture);
        } else if (type == LimbType.HEAD) {
            // The head regrows as a skull that flesh fills back in random patches, then skin fades over it.
            LimbRegrowthLayer.renderHeadReversing(poseStack, buffer, light, part, entityId, progress, skinTexture);
        } else {
            // Arms, legs and the torso grow by climbing tissue up the bone vertically.
            LimbRegrowthLayer.renderClimbingLimb(poseStack, buffer, light, part, type, entityId, progress, skinTexture);
        }
        // Restore the original model state so later render passes are unaffected.
        part.visible = origVisible;
        part.xScale = origXScale;
        part.yScale = origYScale;
        part.zScale = origZScale;
    }

    /**
     * Renders a limb (arm, leg or torso) regrowing by climbing tissue up the bone: the skeleton reveals
     * segment-by-segment from the joint, muscle then flesh climb up as cross-section slabs, and the
     * real skin fades over the whole limb as it completes.
     *
     * @param poseStack active pose stack
     * @param buffer buffer source used for drawing
     * @param light packed light value
     * @param part the live limb model part
     * @param type limb type being grown
     * @param entityId rendered entity id, used to seed staggered growth
     * @param progress overall regrowth progress in the range {@code 0.0f-1.0f}
     * @param skinTexture the rendered player's live skin texture, used for the fading skin layer
     */
    private static void renderClimbingLimb(PoseStack poseStack, MultiBufferSource buffer, int light, ModelPart part, LimbType type, int entityId, float progress, ResourceLocation skinTexture) {
        // Bone: skeleton climbs up from the joint, segment by segment.
        float boneLp = LimbRegrowthLayer.layerProgress(entityId, type, 0, progress);
        if (boneLp > 0.0f) {
            RegrowthBoneModel.Skeleton sk = RegrowthBoneModel.get(type);
            if (sk != null) {
                sk.root().copyFrom(part);
                sk.root().xScale = 1.0f;
                sk.root().yScale = 1.0f;
                sk.root().zScale = 1.0f;
                sk.root().visible = true;
                VertexConsumer boneVc = buffer.getBuffer(RenderType.entityCutoutNoCull(Tissue.BONE.texture()));
                RegrowthBoneModel.renderClimb(sk, poseStack, boneVc, light, boneLp);
            }
        }
        // Muscle: tissue patches climb and fill in over the bone.
        float muscleLp = LimbRegrowthLayer.layerProgress(entityId, type, 1, progress);
        if (muscleLp > 0.0f) {
            RegrowthBoxPatchModel.render(poseStack, buffer, light, part, type, muscleLp, Tissue.MUSCLE.texture());
        }
        // Flesh: a second patch pass filling slightly behind the muscle.
        float fleshLp = LimbRegrowthLayer.layerProgress(entityId, type, 2, progress);
        if (fleshLp > 0.0f) {
            RegrowthBoxPatchModel.render(poseStack, buffer, light, part, type, fleshLp, Tissue.FLESH.texture());
        }
        // Skin: the real skin fades over the whole limb as it nears completion.
        float skinLp = LimbRegrowthLayer.layerProgress(entityId, type, 3, progress);
        if (skinLp > 0.0f) {
            float alpha = Math.min(1.0f, skinLp);
            part.xScale = 1.0f;
            part.yScale = 1.0f;
            part.zScale = 1.0f;
            part.visible = true;
            VertexConsumer skinVc = buffer.getBuffer(RenderType.entityTranslucent(skinTexture));
            part.render(poseStack, skinVc, light, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, alpha);
        }
    }

    /**
     * Renders a limb part at full size with the player's live skin, used during the bare-skin delay.
     *
     * @param poseStack active pose stack
     * @param buffer buffer source used for drawing
     * @param light packed light value
     * @param part the live limb model part
     * @param skinTexture the rendered player's live skin texture
     */
    private static void renderSkinFull(PoseStack poseStack, MultiBufferSource buffer, int light, ModelPart part, ResourceLocation skinTexture) {
        part.xScale = 1.0f;
        part.yScale = 1.0f;
        part.zScale = 1.0f;
        part.visible = true;
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(skinTexture));
        part.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    /**
     * Renders the head's regrowth: the skull grows in first, flesh fills it back in scattered random
     * patches, then skin fades over the whole head as it nears completion.
     *
     * @param poseStack active pose stack
     * @param buffer buffer source used for drawing
     * @param light packed light value
     * @param part the live head model part
     * @param entityId rendered entity id, used to seed staggered growth
     * @param progress overall regrowth progress in the range {@code 0.0f-1.0f}
     * @param skinTexture the rendered player's live skin texture, used for the fading skin layer
     */
    private static void renderHeadReversing(PoseStack poseStack, MultiBufferSource buffer, int light, ModelPart part, int entityId, float progress, ResourceLocation skinTexture) {
        VertexConsumer boneVc = buffer.getBuffer(RenderType.entityCutoutNoCull(Tissue.BONE.texture()));
        // Stage 1 - cervical spine rises from the neck first.
        float spineLp = LimbRegrowthLayer.phase(progress, 0.0f, 0.16f);
        if (spineLp > 0.0f) {
            ModelPart spine = RegrowthHeadAnatomy.spine();
            spine.copyFrom(part);
            float s = Math.max(0.05f, LimbRegrowthLayer.easeOutCubic(spineLp));
            spine.yScale = s;
            spine.xScale = Math.max(0.2f, s);
            spine.zScale = Math.max(0.2f, s);
            spine.visible = true;
            spine.render(poseStack, boneVc, light, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
        }
        // Stage 2 - the brain grows in above the spine.
        float brainLp = LimbRegrowthLayer.phase(progress, 0.12f, 0.34f);
        if (brainLp > 0.0f) {
            ModelPart brain = RegrowthHeadAnatomy.brain();
            brain.copyFrom(part);
            float s = Math.max(0.05f, LimbRegrowthLayer.easeOutCubic(brainLp));
            brain.xScale = s;
            brain.yScale = s;
            brain.zScale = s;
            brain.visible = true;
            VertexConsumer brainVc = buffer.getBuffer(RenderType.entityCutoutNoCull(LimbRegrowthLayer.getOrCreateBrainTexture()));
            brain.render(poseStack, brainVc, light, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
        }
        // Stage 3 - the skull forms around the brain.
        float skullLp = LimbRegrowthLayer.phase(progress, 0.30f, 0.56f);
        if (skullLp > 0.0f) {
            RegrowthBoneModel.Skeleton skull = RegrowthBoneModel.get(LimbType.HEAD);
            if (skull != null) {
                skull.root().copyFrom(part);
                float s = Math.max(0.05f, LimbRegrowthLayer.easeOutCubic(skullLp));
                skull.root().xScale = s;
                skull.root().yScale = s;
                skull.root().zScale = s;
                skull.root().visible = true;
                for (ModelPart bonePart : skull.parts()) {
                    bonePart.visible = true;
                    bonePart.xScale = 1.0f;
                    bonePart.yScale = 1.0f;
                    bonePart.zScale = 1.0f;
                }
                skull.root().render(poseStack, boneVc, light, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
            }
        }
        // Stage 4 - facial muscle fills back in scattered random patches over the skull.
        float muscleLp = LimbRegrowthLayer.phase(progress, 0.52f, 0.80f);
        if (muscleLp > 0.0f) {
            RegrowthHeadPatchModel.render(poseStack, buffer, light, part, muscleLp, Tissue.FLESH.texture());
        }
        // Stage 5 - the real facial skin fades over the head as it completes.
        float skinLp = LimbRegrowthLayer.phase(progress, 0.72f, 1.0f);
        if (skinLp > 0.0f) {
            float alpha = Math.min(1.0f, skinLp);
            part.xScale = 1.0f;
            part.yScale = 1.0f;
            part.zScale = 1.0f;
            part.visible = true;
            VertexConsumer skinVc = buffer.getBuffer(RenderType.entityTranslucent(skinTexture));
            part.render(poseStack, skinVc, light, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, alpha);
        }
    }

    /**
     * Remaps overall progress onto a sub-phase window, clamped to {@code 0.0f-1.0f}.
     *
     * @param progress overall regrowth progress
     * @param start window start
     * @param end window end
     * @return progress within the window
     */
    private static float phase(float progress, float start, float end) {
        if (progress <= start) {
            return 0.0f;
        }
        if (progress >= end) {
            return 1.0f;
        }
        return (progress - start) / (end - start);
    }

    /**
     * Computes a single tissue layer's progress from overall regrowth progress, applying a staggered
     * growth window plus deterministic per-limb randomness so layers advance at uneven speeds.
     *
     * @param entityId rendered entity id, mixed into the seed for variety between players
     * @param type limb type, mixed into the seed for variety between limbs
     * @param tissueIndex index of the tissue layer
     * @param progress overall regrowth progress in the range {@code 0.0f-1.0f}
     * @return clamped layer progress in the range {@code 0.0f-1.0f}
     */
    private static float layerProgress(int entityId, LimbType type, int tissueIndex, float progress) {
        Tissue tissue = Tissue.values()[tissueIndex];
        int seed = entityId * 92821 + type.ordinal() * 5779 + tissueIndex * 131;
        // Jitter the start a little and the growth speed noticeably so tissues stay uneven but stable.
        float startJitter = (LimbRegrowthLayer.hashNoise(seed) - 0.5f) * 0.10f;
        float speed = 0.80f + LimbRegrowthLayer.hashNoise(seed + 777) * 0.50f;
        float start = LimbRegrowthLayer.clampF(tissue.start + startJitter, 0.0f, 0.9f);
        float span = Math.max(0.05f, tissue.end - start);
        float lp = (progress - start) / span * speed;
        return LimbRegrowthLayer.clampF(lp, 0.0f, 1.0f);
    }

    /**
     * Maps a tracked limb type to its player model part.
     *
     * @param model player model being queried
     * @param type limb type to resolve
     * @return matching player model part
     */
    private static ModelPart getModelPart(PlayerModel<?> model, LimbType type) {
        return switch (type) {
            default -> throw new IncompatibleClassChangeError();
            case LEFT_ARM -> model.leftArm;
            case RIGHT_ARM -> model.rightArm;
            case LEFT_LEG -> model.leftLeg;
            case RIGHT_LEG -> model.rightLeg;
            case HEAD -> model.head;
            case BODY -> model.body;
        };
    }

    /**
     * Smooths growth so it expands quickly at first and settles naturally near the end.
     *
     * @param t normalized progress from {@code 0.0f} to {@code 1.0f}
     * @return eased scale factor
     */
    private static float easeOutCubic(float t) {
        float inv = 1.0f - t;
        return 1.0f - inv * inv * inv;
    }

    /**
     * Cheap deterministic hash producing a stable pseudo-random float in {@code [0,1)}.
     *
     * @param seed integer seed
     * @return pseudo-random value in the range {@code 0.0f-1.0f}
     */
    private static float hashNoise(int seed) {
        int h = seed * 374761393 + 668265263;
        h = (h ^ h >> 13) * 1274126177;
        h ^= h >> 16;
        return (h & 0xFFFF) / 65535.0f;
    }

    /**
     * Clamps a float into an inclusive range.
     *
     * @param v value to clamp
     * @param min lower bound
     * @param max upper bound
     * @return clamped value
     */
    private static float clampF(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    // ===== PROCEDURAL TISSUE TEXTURES =====

    /**
     * Returns the cached procedural bone texture, creating it on first use.
     *
     * @return resource location for the bone-layer texture
     */
    private static ResourceLocation getOrCreateBoneTexture() {
        if (boneTex == null) {
            boneTex = new ResourceLocation("jjkblueredpurple", "dynamic/bone");
            NativeImage img = new NativeImage(NativeImage.Format.RGBA, TEX_SIZE, TEX_SIZE, false);
            // Fixed seeds keep the generated texture stable across runs and clients.
            Random rng = new Random(45214L);
            for (int y = 0; y < TEX_SIZE; ++y) {
                for (int x = 0; x < TEX_SIZE; ++x) {
                    int base = 210 + rng.nextInt(30);
                    int g = base - 5 - rng.nextInt(10);
                    int b = base - 20 - rng.nextInt(15);
                    // Random darker streaks and occasional striations add bone-like texture variation.
                    if (rng.nextInt(8) == 0 || y % 5 == 0 && rng.nextInt(3) == 0) {
                        base -= 50 + rng.nextInt(30);
                        g -= 40;
                        b -= 30;
                    }
                    if (x % 4 == 0 && rng.nextInt(4) == 0) {
                        base -= 25;
                        g -= 20;
                    }
                    img.setPixelRGBA(x, y, LimbRegrowthLayer.packABGR(255, LimbRegrowthLayer.clamp(base), LimbRegrowthLayer.clamp(g), LimbRegrowthLayer.clamp(b)));
                }
            }
            Minecraft.getInstance().getTextureManager().register(boneTex, (AbstractTexture)new DynamicTexture(img));
        }
        return boneTex;
    }

    /**
     * Returns the cached procedural muscle texture, creating it on first use.
     *
     * @return resource location for the muscle-layer texture
     */
    private static ResourceLocation getOrCreateMuscleTexture() {
        if (muscleTex == null) {
            muscleTex = new ResourceLocation("jjkblueredpurple", "dynamic/muscle");
            NativeImage img = new NativeImage(NativeImage.Format.RGBA, TEX_SIZE, TEX_SIZE, false);
            Random rng = new Random(41052L);
            for (int y = 0; y < TEX_SIZE; ++y) {
                for (int x = 0; x < TEX_SIZE; ++x) {
                    int r = 140 + rng.nextInt(30);
                    int g = 45 + rng.nextInt(25);
                    int b = 40 + rng.nextInt(20);
                    // Vertical streaking and banding create a fibrous muscle appearance.
                    if (x % 3 == 0) {
                        r += 20 + rng.nextInt(15);
                        g += 10;
                    }
                    if (y % 6 < 1) {
                        r += 15;
                        g += 15;
                        b += 10;
                    }
                    if (x % 3 == 1 && rng.nextInt(3) == 0) {
                        r -= 30;
                        g -= 15;
                    }
                    img.setPixelRGBA(x, y, LimbRegrowthLayer.packABGR(255, LimbRegrowthLayer.clamp(r), LimbRegrowthLayer.clamp(g), LimbRegrowthLayer.clamp(b)));
                }
            }
            Minecraft.getInstance().getTextureManager().register(muscleTex, (AbstractTexture)new DynamicTexture(img));
        }
        return muscleTex;
    }

    /**
     * Returns the cached procedural flesh texture, creating it on first use.
     *
     * @return resource location for the flesh-layer texture
     */
    private static ResourceLocation getOrCreateFleshTexture() {
        if (fleshTex == null) {
            fleshTex = new ResourceLocation("jjkblueredpurple", "dynamic/flesh");
            NativeImage img = new NativeImage(NativeImage.Format.RGBA, TEX_SIZE, TEX_SIZE, false);
            Random rng = new Random(61925L);
            for (int y = 0; y < TEX_SIZE; ++y) {
                for (int x = 0; x < TEX_SIZE; ++x) {
                    int r = 185 + rng.nextInt(25);
                    int g = 80 + rng.nextInt(30);
                    int b = 75 + rng.nextInt(25);
                    // Distance-based mottling and occasional darker spots keep the texture organic.
                    double dist = Math.sqrt(Math.pow((double)(x - 8) + rng.nextGaussian() * 2.0, 2.0) + Math.pow((double)(y - 8) + rng.nextGaussian() * 2.0, 2.0));
                    if (dist < 3.0 + rng.nextDouble() * 2.0) {
                        r -= 25;
                        g -= 10;
                    }
                    if (rng.nextInt(12) == 0) {
                        r = 160 + rng.nextInt(20);
                        g = 20 + rng.nextInt(15);
                        b = 20 + rng.nextInt(15);
                    }
                    if ((x + y) % 5 == 0 && rng.nextInt(2) == 0) {
                        r -= 10;
                        g += 5;
                        b += 5;
                    }
                    img.setPixelRGBA(x, y, LimbRegrowthLayer.packABGR(255, LimbRegrowthLayer.clamp(r), LimbRegrowthLayer.clamp(g), LimbRegrowthLayer.clamp(b)));
                }
            }
            Minecraft.getInstance().getTextureManager().register(fleshTex, (AbstractTexture)new DynamicTexture(img));
        }
        return fleshTex;
    }

    /**
     * Returns the cached procedural brain texture, creating it on first use.
     *
     * @return resource location for the brain texture
     */
    private static ResourceLocation getOrCreateBrainTexture() {
        if (brainTex == null) {
            brainTex = new ResourceLocation("jjkblueredpurple", "dynamic/brain");
            NativeImage img = new NativeImage(NativeImage.Format.RGBA, TEX_SIZE, TEX_SIZE, false);
            Random rng = new Random(88123L);
            for (int y = 0; y < TEX_SIZE; ++y) {
                for (int x = 0; x < TEX_SIZE; ++x) {
                    // Dark blood-red brain base with sinusoidal "gyri" grooves for a convoluted look.
                    int r = 135 + rng.nextInt(28);
                    int g = 26 + rng.nextInt(16);
                    int b = 30 + rng.nextInt(16);
                    double groove = Math.sin((double)x * 1.3 + Math.sin((double)y * 0.9) * 2.0) + Math.sin((double)y * 1.1);
                    if (groove < -0.7) {
                        // Even darker red sulci between the folds.
                        r -= 45;
                        g -= 14;
                        b -= 14;
                    }
                    if (rng.nextInt(14) == 0) {
                        r -= 18;
                    }
                    img.setPixelRGBA(x, y, LimbRegrowthLayer.packABGR(255, LimbRegrowthLayer.clamp(r), LimbRegrowthLayer.clamp(g), LimbRegrowthLayer.clamp(b)));
                }
            }
            Minecraft.getInstance().getTextureManager().register(brainTex, (AbstractTexture)new DynamicTexture(img));
        }
        return brainTex;
    }

    /**
     * Packs color channels into the ABGR format expected by {@link com.mojang.blaze3d.platform.NativeImage}.
     * @param a alpha channel in the range {@code 0-255}
     * @param r red channel in the range {@code 0-255}
     * @param g green channel in the range {@code 0-255}
     * @param b blue channel in the range {@code 0-255}
     * @return packed ABGR integer color
     */
    private static int packABGR(int a, int r, int g, int b) {
        return (a & 0xFF) << 24 | (b & 0xFF) << 16 | (g & 0xFF) << 8 | r & 0xFF;
    }

    /**
     * Clamps a channel value to the valid 8-bit color range.
     *
     * @param v raw color channel value
     * @return clamped value between {@code 0} and {@code 255}
     */
    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
