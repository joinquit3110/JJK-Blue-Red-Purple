package net.mcreator.jujutsucraft.addon.tenshadows.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.mcreator.jujutsucraft.addon.tenshadows.client.model.RabbitWaveModel;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveLayout;
import net.mcreator.jujutsucraft.client.model.ModelRabbitEscape;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Repeats the original Rabbit Escape model as one ground-connected, health-bearing wave. */
public final class RabbitWaveRenderer extends MobRenderer<RabbitWaveEntity, RabbitWaveModel> {
    private static final float RIDER_SEAT_HEIGHT = 1.15F;
    private static final int CREST_COUNT = 17;
    private static final int SURF_TRAIL_COUNT = 9;
    private static final int EMERGENCE_COUNT = 11;
    private static final int BODY_MIN_SAMPLES = 56;
    private static final int BODY_MAX_SAMPLES = 128;
    private static final float GOLDEN_RATIO_CONJUGATE = 0.6180339F;
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            "jujutsucraft", "textures/entities/rabbitescape.png");
    public RabbitWaveRenderer(EntityRendererProvider.Context context) {
        super(context, new RabbitWaveModel(context.bakeLayer(ModelRabbitEscape.LAYER_LOCATION)), 0.0F);
        shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(RabbitWaveEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(RabbitWaveEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, int packedLight) {
        float yaw = entityYaw * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yaw);
        float cos = Mth.cos(yaw);
        float age = entity.tickCount + partialTick;
        // EntityRenderDispatcher has already translated this pose stack to the interpolated entity
        // position. Using the end-of-tick Y here made the ground anchor oscillate once per frame.
        float renderedY = (float)Mth.lerp(partialTick, entity.yOld, entity.getY());
        float groundOffset = (float)entity.waveOriginY() - renderedY;
        float renderedHeight = Math.max(0.0F, renderedY + RIDER_SEAT_HEIGHT - (float)entity.waveOriginY());
        if (entity.constructMode() == RabbitWaveEntity.MODE_EMERGE) {
            float progress = Mth.clamp(entity.formationProgress(), 0.0F, 1.0F);
            float height = Math.max(renderedHeight, 0.35F + progress * 0.55F);
            renderRisingBody(entity, entityYaw, partialTick, poseStack, buffers, packedLight,
                    sin, cos, age, height, groundOffset);
            renderEmergence(entity, entityYaw, partialTick, poseStack, buffers, packedLight,
                    sin, cos, age, groundOffset + height - 0.35F);
            return;
        }

        float height = Math.max(0.55F, renderedHeight);
        SupportField support = renderRisingBody(entity, entityYaw, partialTick, poseStack, buffers, packedLight,
                sin, cos, age, height, groundOffset);
        for (int index = 0; index < CREST_COUNT; index++) {
            int seed = 10_000 + index;
            float across = index / (float)(CREST_COUNT - 1) * 2.0F - 1.0F;
            across += randomSigned(entity, seed, 0) * 0.1F;
            float arch = 1.0F - across * across;
            float crestCurl = entity.constructMode() == RabbitWaveEntity.MODE_LIFT
                    ? -0.35F : 0.2F + randomSigned(entity, seed, 1) * 0.32F;
            float localX = across * 3.45F;
            float localY = -0.38F + arch * 1.55F + randomSigned(entity, seed, 2) * 0.24F;
            float localZ = crestCurl + randomSigned(entity, seed, 3) * 0.42F;
            float scale = 0.78F + arch * 0.42F + random01(entity, seed, 4) * 0.16F;
            float crestBob = Mth.sin(age * randomSpeed(entity, seed) + randomPhase(entity, seed)) * 0.2F;
            localY = support.brace(localX, localY + crestBob, localZ, scale, groundOffset);
            renderRabbit(entity, entityYaw, partialTick, poseStack, buffers, packedLight,
                    sin, cos, localX, localY, localZ, scale, 0.0F,
                    -34.0F + randomSigned(entity, seed, 5) * 13.0F,
                    randomSigned(entity, seed, 6) * 11.0F, seed);
            support.add(localX, localY, localZ, scale);
        }
        if (entity.constructMode() == RabbitWaveEntity.MODE_SURF
                || entity.constructMode() == RabbitWaveEntity.MODE_DESCEND) {
            for (int index = 0; index < SURF_TRAIL_COUNT; index++) {
                int seed = 20_000 + index;
                float across = index / (float)(SURF_TRAIL_COUNT - 1) * 2.0F - 1.0F;
                float drop = Math.min(2.4F, height * (0.12F + random01(entity, seed, 0) * 0.12F));
                float localX = across * 2.65F + randomSigned(entity, seed, 1) * 0.35F;
                float localY = -0.2F - drop + randomSigned(entity, seed, 2) * 0.22F;
                float localZ = -1.85F - random01(entity, seed, 3) * 1.15F;
                float scale = 0.72F + random01(entity, seed, 4) * 0.28F;
                float trailBob = Mth.sin(age * randomSpeed(entity, seed) + randomPhase(entity, seed)) * 0.16F;
                localY = support.brace(localX, localY + trailBob, localZ, scale, groundOffset);
                renderRabbit(entity, entityYaw, partialTick, poseStack, buffers, packedLight,
                        sin, cos, localX, localY, localZ, scale, 0.0F,
                        0.0F, randomSigned(entity, seed, 5) * 7.0F, seed);
                support.add(localX, localY, localZ, scale);
            }
        }
    }

    private void renderEmergence(RabbitWaveEntity entity, float entityYaw, float partialTick,
            PoseStack poseStack, MultiBufferSource buffers, int packedLight,
            float sin, float cos, float age, float topOffset) {
        float progress = Mth.clamp(entity.formationProgress(), 0.0F, 1.0F);
        int visible = Mth.clamp(Mth.ceil(progress * EMERGENCE_COUNT), 1, EMERGENCE_COUNT);
        for (int index = 0; index < visible; index++) {
            int seed = 30_000 + index;
            float localProgress = Mth.clamp(progress * EMERGENCE_COUNT - index, 0.0F, 1.0F);
            float rise = -1.15F * (1.0F - localProgress);
            float angle = random01(entity, seed, 0) * Mth.TWO_PI;
            float radius = 0.25F + random01(entity, seed, 1) * 2.65F;
            float scale = (0.62F + random01(entity, seed, 2) * 0.42F)
                    * (0.35F + localProgress * 0.65F);
            renderRabbit(entity, entityYaw, partialTick, poseStack, buffers, packedLight,
                    sin, cos, Mth.cos(angle) * radius,
                    topOffset + randomSigned(entity, seed, 3) * 0.48F + rise,
                    -random01(entity, seed, 4) * 1.35F + Mth.sin(angle) * radius * 0.2F,
                    scale, Mth.sin(age * randomSpeed(entity, seed) + randomPhase(entity, seed))
                            * 0.1F * localProgress,
                    -12.0F + randomSigned(entity, seed, 5) * 18.0F,
                    randomSigned(entity, seed, 6) * 12.0F, seed);
        }
    }

    private SupportField renderRisingBody(RabbitWaveEntity entity, float entityYaw, float partialTick,
            PoseStack poseStack, MultiBufferSource buffers, int packedLight,
            float sin, float cos, float age, float height, float baseY) {
        // Build a continuous rolling-wave field first, then distribute rabbit models over it with a
        // low-discrepancy sequence. There are no shared rows or columns for the eye to lock onto.
        int samples = Mth.clamp(Mth.ceil(48.0F + height * 7.0F), BODY_MIN_SAMPLES, BODY_MAX_SAMPLES);
        float waveRun = Mth.clamp(height * 0.85F, 4.0F, 28.0F);
        float sequenceOffset = random01(entity, 40_000, 0);
        SupportField support = new SupportField(samples + CREST_COUNT + SURF_TRAIL_COUNT);
        for (int sample = 0; sample < samples; sample++) {
            int seed = 40_000 + sample;
            float progress = Mth.clamp((sample + 0.5F + randomSigned(entity, seed, 0) * 0.32F)
                    / samples, 0.01F, 0.995F);
            float across = fractional(sequenceOffset + sample * GOLDEN_RATIO_CONJUGATE) * 2.0F - 1.0F;
            across += randomSigned(entity, seed, 1) * 0.08F;
            WavePoint point = sampleWaveField(entity, age, height, baseY, waveRun,
                    progress, Mth.clamp(across, -1.0F, 1.0F), seed);
            float bracedY = support.brace(point.x(), point.y() + point.bob(), point.z(), point.scale(), baseY);
            renderRabbit(entity, entityYaw, partialTick, poseStack, buffers, packedLight,
                    sin, cos, point.x(), bracedY, point.z(), point.scale(), 0.0F,
                    point.pitch(), point.roll(), seed);
            support.add(point.x(), bracedY, point.z(), point.scale());
        }
        return support;
    }

    private static WavePoint sampleWaveField(RabbitWaveEntity entity, float age, float height,
            float baseY, float waveRun, float progress, float across, int seed) {
        float rise = progress * progress * (3.0F - 2.0F * progress);
        float envelope = Mth.sin(Mth.PI * progress);
        float crestCurl = entity.constructMode() == RabbitWaveEntity.MODE_LIFT ? 2.2F : 3.6F;
        float phase = randomPhase(entity, seed);
        float swellSpeed = 0.045F + random01(entity, seed, 2) * 0.04F;
        float swell = Mth.sin(age * swellSpeed - progress * 8.4F + across * 1.7F + phase);
        float verticalSpeed = 0.28F + random01(entity, seed, 3) * 0.36F;
        float verticalOscillation = Mth.sin(age * verticalSpeed + phase * 1.31F)
                * (0.08F + random01(entity, seed, 4) * 0.18F);
        float width = 2.35F + progress * 1.3F;
        float x = across * width + swell * envelope * 0.18F;
        float y = baseY + height * rise + swell * envelope * Math.min(0.48F, height * 0.045F)
                + verticalOscillation;
        float z = -waveRun * (1.0F - progress) + progress * progress * crestCurl
                + envelope * (0.38F + random01(entity, seed, 5) * 0.34F)
                + swell * 0.16F;
        float riseDerivative = 6.0F * progress * (1.0F - progress) * height;
        float runDerivative = waveRun + 2.0F * progress * crestCurl;
        float pitch = -(float)(Mth.atan2(riseDerivative, Math.max(0.05F, runDerivative))
                * Mth.RAD_TO_DEG) + randomSigned(entity, seed, 6) * 7.0F;
        float roll = across * 8.0F + swell * 6.0F + randomSigned(entity, seed, 7) * 5.0F;
        float scale = (0.66F + progress * 0.34F) * (0.86F + random01(entity, seed, 8) * 0.24F);
        return new WavePoint(x, y, z, scale, verticalOscillation * 0.35F, pitch, roll);
    }

    private static float fractional(float value) {
        return value - Mth.floor(value);
    }

    private void renderRabbit(RabbitWaveEntity entity, float entityYaw, float partialTick,
            PoseStack poseStack, MultiBufferSource buffers, int packedLight,
            float sin, float cos, float localX, float localY, float localZ, float scale, float bob) {
        renderRabbit(entity, entityYaw, partialTick, poseStack, buffers, packedLight,
                sin, cos, localX, localY, localZ, scale, bob, 0.0F, 0.0F,
                Mth.floor(localX * 31.0F + localY * 17.0F + localZ * 13.0F));
    }

    private void renderRabbit(RabbitWaveEntity entity, float entityYaw, float partialTick,
            PoseStack poseStack, MultiBufferSource buffers, int packedLight,
            float sin, float cos, float localX, float localY, float localZ, float scale, float bob,
            float pitch, float roll, int seed) {
        // The wave field itself supplies continuous random swell. Per-rabbit wandering happens after
        // packing and visibly tears supporting rabbits apart, so packed positions remain load-bearing.
        // Vanilla yaw's forward vector is (-sin(yaw), cos(yaw)). The previous signs mirrored the
        // formation when travelling east/west, making it look detached from its own movement.
        double worldX = localX * cos - localZ * sin;
        double worldZ = localX * sin + localZ * cos;
        poseStack.pushPose();
        poseStack.translate(worldX, localY + bob, worldZ);
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        poseStack.scale(scale, scale, scale);
        model.setInstanceMotion(randomPhase(entity, seed),
                0.72F + random01(entity, seed, 10) * 0.68F);
        super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
        poseStack.popPose();
    }

    private static float randomSpeed(RabbitWaveEntity entity, int seed) {
        return 0.38F + random01(entity, seed, 11) * 0.42F;
    }

    private static float randomPhase(RabbitWaveEntity entity, int seed) {
        return random01(entity, seed, 12) * Mth.TWO_PI;
    }

    private static float randomSigned(RabbitWaveEntity entity, int seed, int channel) {
        return random01(entity, seed, channel) * 2.0F - 1.0F;
    }

    /** Stable pseudo-randomness: varied between rabbits, but never flickers between frames. */
    private static float random01(RabbitWaveEntity entity, int seed, int channel) {
        int value = entity.getUUID().hashCode() ^ seed * 0x45d9f3b ^ channel * 0x27d4eb2d;
        value ^= value >>> 16;
        value *= 0x7feb352d;
        value ^= value >>> 15;
        value *= 0x846ca68b;
        value ^= value >>> 16;
        return (value & 0x7fffffff) / (float)Integer.MAX_VALUE;
    }

    private record WavePoint(float x, float y, float z, float scale, float bob,
                             float pitch, float roll) {
    }

    private static final class SupportField {
        private final float[] x;
        private final float[] y;
        private final float[] z;
        private final float[] scale;
        private int size;

        private SupportField(int capacity) {
            x = new float[capacity];
            y = new float[capacity];
            z = new float[capacity];
            scale = new float[capacity];
        }

        private float brace(float localX, float desiredY, float localZ, float localScale, float groundY) {
            return RabbitWaveLayout.bracedY(localX, desiredY, localZ, localScale, groundY,
                    x, y, z, scale, size);
        }

        private void add(float localX, float localY, float localZ, float localScale) {
            if (size >= x.length) {
                return;
            }
            x[size] = localX;
            y[size] = localY;
            z[size] = localZ;
            scale[size] = localScale;
            size++;
        }
    }

    @Override
    protected float getFlipDegrees(RabbitWaveEntity entity) {
        return 0.0F;
    }
}
