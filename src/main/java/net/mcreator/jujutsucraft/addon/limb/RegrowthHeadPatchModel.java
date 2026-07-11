package net.mcreator.jujutsucraft.addon.limb;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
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
 * A grid of small "flesh patch" cubes that fill the head volume, used to grow the head back in
 * random chunks over the skull during reverse cursed technique regrowth.
 *
 * <p>The head's local model box (roughly {@code x[-4,4] y[-8,0] z[-4,4]}) is divided into a 4x4x4
 * grid of 2-unit cubes. Each patch is assigned a deterministic pseudo-random reveal threshold so
 * that, as flesh progress increases, patches pop in and grow in a scattered order rather than as a
 * uniform shell &mdash; reading as flesh knitting itself back over the bare skull.</p>
 */
public final class RegrowthHeadPatchModel {
    /** Number of grid cells along each axis. */
    private static final int GRID = 4;
    /** Edge length of each patch cube in model units. */
    private static final float CELL = 2.0f;
    /** Reveal ramp width: how much extra progress it takes a patch to grow from nothing to full. */
    private static final float RAMP = 0.18f;

    /** Lazily baked root holding all patch cubes as children. */
    private static ModelPart root;
    /** Patch cubes in build order. */
    private static List<ModelPart> patches;
    /** Per-patch reveal thresholds aligned with {@link #patches}. */
    private static float[] thresholds;

    private RegrowthHeadPatchModel() {
    }

    /**
     * Builds and caches the patch grid on first use.
     */
    private static void ensureBuilt() {
        if (root != null) {
            return;
        }
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition def = mesh.getRoot();
        CubeDeformation none = CubeDeformation.NONE;
        int count = GRID * GRID * GRID;
        thresholds = new float[count];
        int n = 0;
        for (int ix = 0; ix < GRID; ++ix) {
            for (int iy = 0; iy < GRID; ++iy) {
                for (int iz = 0; iz < GRID; ++iz) {
                    // Cell centers fill x[-4,4], y[-8,0], z[-4,4].
                    float cx = -4.0f + CELL * 0.5f + (float)ix * CELL;
                    float cy = -8.0f + CELL * 0.5f + (float)iy * CELL;
                    float cz = -4.0f + CELL * 0.5f + (float)iz * CELL;
                    // Cube centered on its pivot so scaling grows the patch from its own center.
                    def.addOrReplaceChild("p" + n, CubeListBuilder.create().texOffs(0, 0).addBox(-CELL * 0.5f, -CELL * 0.5f, -CELL * 0.5f, CELL, CELL, CELL, none), PartPose.offset(cx, cy, cz));
                    thresholds[n] = RegrowthHeadPatchModel.hashNoise(n * 2654435761L);
                    ++n;
                }
            }
        }
        root = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        patches = new ArrayList<ModelPart>(count);
        for (int i = 0; i < count; ++i) {
            patches.add(root.getChild("p" + i));
        }
    }

    /**
     * Renders the flesh patches over the head, revealing and growing them by their thresholds.
     *
     * @param poseStack active pose stack
     * @param buffer buffer source used for drawing
     * @param light packed light value
     * @param headPart the live head model part, whose pose the patches follow
     * @param fleshProgress current flesh-layer progress in the range {@code 0.0f-1.0f}
     * @param texture flesh texture to draw the patches with
     */
    public static void render(PoseStack poseStack, MultiBufferSource buffer, int light, ModelPart headPart, float fleshProgress, ResourceLocation texture) {
        RegrowthHeadPatchModel.ensureBuilt();
        root.copyFrom(headPart);
        root.visible = true;
        boolean anyVisible = false;
        for (int i = 0; i < patches.size(); ++i) {
            ModelPart patch = patches.get(i);
            float local = (fleshProgress - thresholds[i]) / RAMP;
            if (local <= 0.0f) {
                patch.visible = false;
                continue;
            }
            local = Math.min(1.0f, local);
            float scale = Math.max(0.1f, RegrowthHeadPatchModel.easeOutCubic(local));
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
        root.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    /**
     * Smooths patch growth so it expands quickly then settles.
     *
     * @param t normalized progress
     * @return eased value
     */
    private static float easeOutCubic(float t) {
        float inv = 1.0f - t;
        return 1.0f - inv * inv * inv;
    }

    /**
     * Deterministic pseudo-random value in {@code [0,1)} from a long seed.
     *
     * @param seed seed value
     * @return pseudo-random float in the range {@code 0.0f-1.0f}
     */
    private static float hashNoise(long seed) {
        long h = seed * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (float)((h >>> 40) & 0xFFFFL) / 65535.0f;
    }
}
