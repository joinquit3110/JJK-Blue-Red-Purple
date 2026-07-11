package net.mcreator.jujutsucraft.addon.limb;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumMap;
import java.util.Map;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * A 3D grid of small tissue "patch" cubes filling an arm, leg or torso, used to grow soft tissue back
 * in scattered chunks that nonetheless climb up the limb from the joint.
 *
 * <p>This is the limb/torso equivalent of {@link RegrowthHeadPatchModel}: each limb's local box is
 * diced into a grid of cubes, and every patch is given a reveal threshold that blends a vertical bias
 * (lower/joint patches first) with per-patch randomness. As tissue progress rises the patches pop in
 * and grow, reading as flesh creeping up and filling out the limb organically rather than a uniform
 * scale-up.</p>
 */
public final class RegrowthBoxPatchModel {
    /** Approximate edge length of each patch cube in model units. */
    private static final float CELL = 2.0f;
    /** Reveal ramp width controlling how quickly an emerging patch grows in. */
    private static final float RAMP = 0.16f;
    /** How strongly the reveal order follows the vertical climb versus pure randomness ({@code 0..1}). */
    private static final float CLIMB_BIAS = 0.55f;

    /** Cache of baked patch fills per limb type. */
    private static final Map<LimbType, Fill> CACHE = new EnumMap<LimbType, Fill>(LimbType.class);

    private RegrowthBoxPatchModel() {
    }

    private record Fill(ModelPart root, ModelPart[] parts, float[] thresholds) {
    }

    /**
     * Renders the climbing/scattered tissue patches for a limb or torso.
     *
     * @param poseStack active pose stack
     * @param buffer buffer source used for drawing
     * @param light packed light value
     * @param limbPart the live limb model part whose pose the patches follow
     * @param type limb type being grown
     * @param progress tissue progress in the range {@code 0.0f-1.0f}
     * @param texture tissue texture to draw the patches with
     */
    public static void render(PoseStack poseStack, MultiBufferSource buffer, int light, ModelPart limbPart, LimbType type, float progress, ResourceLocation texture) {
        Fill fill = RegrowthBoxPatchModel.get(type);
        if (fill == null) {
            return;
        }
        fill.root().copyFrom(limbPart);
        fill.root().visible = true;
        boolean anyVisible = false;
        for (int i = 0; i < fill.parts().length; ++i) {
            ModelPart patch = fill.parts()[i];
            float local = (progress - fill.thresholds()[i]) / RAMP;
            if (local <= 0.0f) {
                patch.visible = false;
                continue;
            }
            float scale = local >= 1.0f ? 1.0f : Math.max(0.1f, RegrowthBoxPatchModel.easeOutCubic(local));
            patch.visible = true;
            patch.xScale = scale;
            patch.yScale = scale;
            patch.zScale = scale;
            anyVisible = true;
        }
        if (!anyVisible) {
            return;
        }
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
        fill.root().render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    private static Fill get(LimbType type) {
        Fill cached = CACHE.get(type);
        if (cached != null) {
            return cached;
        }
        Fill built = RegrowthBoxPatchModel.build(type);
        if (built != null) {
            CACHE.put(type, built);
        }
        return built;
    }

    private static Fill build(LimbType type) {
        float x0;
        float x1;
        float y0;
        float y1;
        float z0 = -2.0f;
        float z1 = 2.0f;
        switch (type) {
            case RIGHT_ARM -> {
                x0 = -3.0f;
                x1 = 1.0f;
                y0 = -2.0f;
                y1 = 10.0f;
            }
            case LEFT_ARM -> {
                x0 = -1.0f;
                x1 = 3.0f;
                y0 = -2.0f;
                y1 = 10.0f;
            }
            case RIGHT_LEG, LEFT_LEG -> {
                x0 = -2.0f;
                x1 = 2.0f;
                y0 = 0.0f;
                y1 = 12.0f;
            }
            case BODY -> {
                x0 = -4.0f;
                x1 = 4.0f;
                y0 = 0.0f;
                y1 = 12.0f;
            }
            default -> {
                return null;
            }
        }
        int nx = Math.max(1, Math.round((x1 - x0) / CELL));
        int ny = Math.max(1, Math.round((y1 - y0) / CELL));
        int nz = Math.max(1, Math.round((z1 - z0) / CELL));
        float dx = (x1 - x0) / (float)nx;
        float dy = (y1 - y0) / (float)ny;
        float dz = (z1 - z0) / (float)nz;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation none = CubeDeformation.NONE;
        int count = nx * ny * nz;
        float[] thresholds = new float[count];
        int n = 0;
        for (int ix = 0; ix < nx; ++ix) {
            for (int iy = 0; iy < ny; ++iy) {
                for (int iz = 0; iz < nz; ++iz) {
                    float cx = x0 + dx * ((float)ix + 0.5f);
                    float cy = y0 + dy * ((float)iy + 0.5f);
                    float cz = z0 + dz * ((float)iz + 0.5f);
                    root.addOrReplaceChild("p" + n, CubeListBuilder.create().texOffs(0, 0).addBox(-dx * 0.5f, -dy * 0.5f, -dz * 0.5f, dx, dy, dz, none), PartPose.offset(cx, cy, cz));
                    float yFrac = (float)iy / (float)Math.max(1, ny - 1);
                    float rand = RegrowthBoxPatchModel.hashNoise((long)type.ordinal() * 1009L + (long)n * 2654435761L);
                    // Blend vertical climb order with randomness so flesh climbs while filling in chunks.
                    thresholds[n] = Math.min(1.0f, yFrac * CLIMB_BIAS + rand * (1.0f - CLIMB_BIAS));
                    ++n;
                }
            }
        }
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        ModelPart[] parts = new ModelPart[count];
        for (int i = 0; i < count; ++i) {
            parts[i] = baked.getChild("p" + i);
        }
        return new Fill(baked, parts, thresholds);
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0f - t;
        return 1.0f - inv * inv * inv;
    }

    private static float hashNoise(long seed) {
        long h = seed * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (float)((h >>> 40) & 0xFFFFL) / 65535.0f;
    }
}
