package net.mcreator.jujutsucraft.addon.limb;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Lazily-built, high-detail skeletal bone meshes used by the limb regrowth bone phase.
 *
 * <p>Each bone is authored in the same local space as the matching vanilla player model part (origin
 * at the shoulder/hip/neck joint). Every bone segment records a vertical fraction ({@code yFrac},
 * {@code 0} at the joint to {@code 1} at the far end) so the renderer can reveal the skeleton
 * climbing along its length rather than ballooning it uniformly.</p>
 *
 * <p>Arms model a humerus and radius/ulna down to the forearm (no hand bones); legs model a femur and
 * tibia/fibula down to the shin (no foot bones); the head models a detailed skull; the body models a
 * ribcage with spine, clavicle and pelvis.</p>
 */
public final class RegrowthBoneModel {
    /** Cache of baked skeletons per limb type. */
    private static final Map<LimbType, Skeleton> CACHE = new EnumMap<LimbType, Skeleton>(LimbType.class);

    private RegrowthBoneModel() {
    }

    /**
     * A baked skeleton: its root part plus per-segment parts and their vertical fractions.
     *
     * @param root baked root model part
     * @param parts individual bone segments
     * @param yFrac vertical fraction of each segment, aligned with {@code parts}
     */
    public record Skeleton(ModelPart root, ModelPart[] parts, float[] yFrac) {
    }

    /**
     * Returns the baked skeleton for a limb, building it on first use.
     *
     * @param type limb whose skeleton is requested
     * @return baked skeleton, or {@code null} if unsupported
     */
    public static Skeleton get(LimbType type) {
        Skeleton cached = CACHE.get(type);
        if (cached != null) {
            return cached;
        }
        Skeleton built = RegrowthBoneModel.build(type);
        if (built != null) {
            CACHE.put(type, built);
        }
        return built;
    }

    /**
     * Renders a skeleton with a vertical climb reveal: segments below {@code climb} are shown, and the
     * segment currently emerging within the ramp scales in.
     *
     * @param sk skeleton to render (its root pose should already be set by the caller)
     * @param poseStack active pose stack
     * @param vc vertex consumer for the bone texture
     * @param light packed light value
     * @param climb climb progress in the range {@code 0.0f-1.0f}
     */
    public static void renderClimb(Skeleton sk, PoseStack poseStack, VertexConsumer vc, int light, float climb) {
        float ramp = 0.18f;
        for (int i = 0; i < sk.parts().length; ++i) {
            ModelPart part = sk.parts()[i];
            float local = (climb - sk.yFrac()[i]) / ramp;
            if (local <= 0.0f) {
                part.visible = false;
                continue;
            }
            float scale = local >= 1.0f ? 1.0f : Math.max(0.1f, RegrowthBoneModel.easeOutCubic(local));
            part.visible = true;
            part.xScale = scale;
            part.yScale = scale;
            part.zScale = scale;
        }
        sk.root().render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0f - t;
        return 1.0f - inv * inv * inv;
    }

    /**
     * Builds the skeleton for one limb type.
     *
     * @param type limb to build
     * @return baked skeleton, or {@code null} when unsupported
     */
    private static Skeleton build(LimbType type) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        List<String> names = new ArrayList<String>();
        List<Float> yfracs = new ArrayList<Float>();
        switch (type) {
            case RIGHT_ARM -> RegrowthBoneModel.buildArm(root, names, yfracs, -1.0f, 1.0f);
            case LEFT_ARM -> RegrowthBoneModel.buildArm(root, names, yfracs, 1.0f, -1.0f);
            case RIGHT_LEG -> RegrowthBoneModel.buildLeg(root, names, yfracs, 1.0f);
            case LEFT_LEG -> RegrowthBoneModel.buildLeg(root, names, yfracs, -1.0f);
            case HEAD -> RegrowthBoneModel.buildSkull(root, names, yfracs);
            case BODY -> RegrowthBoneModel.buildTorso(root, names, yfracs);
            default -> {
                return null;
            }
        }
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        ModelPart[] parts = new ModelPart[names.size()];
        float[] yFrac = new float[names.size()];
        for (int i = 0; i < names.size(); ++i) {
            parts[i] = baked.getChild(names.get(i));
            yFrac[i] = yfracs.get(i).floatValue();
        }
        return new Skeleton(baked, parts, yFrac);
    }

    /**
     * Adds one bone segment, centered on its pivot so it scales cleanly during the climb reveal.
     */
    private static void seg(PartDefinition root, List<String> names, List<Float> yfracs, String name, float px, float py, float pz, float hx, float hy, float hz, float yMin, float yMax) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 0).addBox(-hx, -hy, -hz, hx * 2.0f, hy * 2.0f, hz * 2.0f, CubeDeformation.NONE), PartPose.offset(px, py, pz));
        names.add(name);
        yfracs.add(Float.valueOf((py - yMin) / (yMax - yMin)));
    }

    /**
     * Builds an arm skeleton (humeral head, humerus, elbow, radius, ulna) down to the forearm only.
     *
     * @param cx local x-center of the limb (negative for the right arm, positive for the left)
     * @param mirror lateral mirror sign ({@code +1} right, {@code -1} left) so the two arms are symmetric
     */
    private static void buildArm(PartDefinition root, List<String> names, List<Float> yfracs, float cx, float mirror) {
        float yMin = -2.0f;
        float yMax = 10.0f;
        RegrowthBoneModel.seg(root, names, yfracs, "humeral_head", cx, -0.8f, 0.0f, 1.4f, 1.4f, 1.4f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "humerus", cx, 2.6f, 0.0f, 0.7f, 2.2f, 0.7f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "elbow", cx, 5.3f, 0.0f, 1.0f, 0.9f, 1.0f, yMin, yMax);
        // Radius/ulna sit off-centre, so mirror their lateral offset between the two arms.
        RegrowthBoneModel.seg(root, names, yfracs, "radius", cx - 0.55f * mirror, 7.9f, -0.25f, 0.45f, 1.9f, 0.45f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "ulna", cx - 1.45f * mirror, 7.8f, 0.25f, 0.45f, 2.0f, 0.45f, yMin, yMax);
    }

    /**
     * Builds a leg skeleton (femoral head, femur, knee, tibia, fibula) down to the shin only.
     *
     * @param mirror lateral mirror sign ({@code +1} right, {@code -1} left) so the two legs are symmetric
     */
    private static void buildLeg(PartDefinition root, List<String> names, List<Float> yfracs, float mirror) {
        float yMin = 0.0f;
        float yMax = 12.0f;
        RegrowthBoneModel.seg(root, names, yfracs, "femoral_head", 0.0f, 1.3f, 0.0f, 1.5f, 1.3f, 1.5f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "femur", 0.0f, 4.7f, 0.0f, 0.9f, 2.1f, 0.9f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "knee", 0.0f, 7.6f, 0.0f, 1.2f, 1.0f, 1.2f, yMin, yMax);
        // Tibia/fibula sit off-centre, so mirror their lateral offset between the two legs.
        RegrowthBoneModel.seg(root, names, yfracs, "tibia", -0.25f * mirror, 10.2f, 0.0f, 0.75f, 1.8f, 0.75f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "fibula", 0.9f * mirror, 10.25f, 0.0f, 0.4f, 1.65f, 0.4f, yMin, yMax);
    }

    /**
     * Builds a detailed skull (cranium, occiput, brow, cheekbones, nasal, maxilla, mandible, teeth).
     */
    private static void buildSkull(PartDefinition root, List<String> names, List<Float> yfracs) {
        float yMin = -8.0f;
        float yMax = 0.0f;
        RegrowthBoneModel.seg(root, names, yfracs, "cranium", 0.0f, -5.1f, 0.0f, 3.5f, 2.5f, 3.5f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "occiput", 0.0f, -3.9f, 3.3f, 3.0f, 1.5f, 0.7f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "brow", 0.0f, -3.7f, -3.6f, 3.4f, 0.5f, 0.4f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "cheek_l", -2.7f, -2.2f, -3.1f, 0.7f, 1.0f, 0.8f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "cheek_r", 2.7f, -2.2f, -3.1f, 0.7f, 1.0f, 0.8f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "nasal", 0.0f, -2.3f, -3.6f, 0.6f, 1.1f, 0.4f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "maxilla", 0.0f, -1.3f, -3.3f, 2.6f, 0.6f, 0.6f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "mandible", 0.0f, -0.5f, -1.9f, 2.5f, 0.5f, 1.7f, yMin, yMax);
        for (int i = 0; i < 6; ++i) {
            float tx = -2.4f + (float)i * 0.82f + 0.25f;
            RegrowthBoneModel.seg(root, names, yfracs, "tooth_u_" + i, tx, -0.95f, -3.35f, 0.25f, 0.3f, 0.25f, yMin, yMax);
            RegrowthBoneModel.seg(root, names, yfracs, "tooth_l_" + i, tx, -0.45f, -3.15f, 0.25f, 0.3f, 0.25f, yMin, yMax);
        }
    }

    /**
     * Builds a torso skeleton (clavicle, sternum, stacked vertebrae, rib pairs, pelvis).
     */
    private static void buildTorso(PartDefinition root, List<String> names, List<Float> yfracs) {
        float yMin = 0.0f;
        float yMax = 12.0f;
        RegrowthBoneModel.seg(root, names, yfracs, "clavicle", 0.0f, 1.0f, 0.0f, 3.5f, 0.5f, 0.8f, yMin, yMax);
        RegrowthBoneModel.seg(root, names, yfracs, "sternum", 0.0f, 4.0f, -1.6f, 0.8f, 3.0f, 0.4f, yMin, yMax);
        for (int i = 0; i < 6; ++i) {
            float cy = 1.0f + (float)i * 2.0f;
            RegrowthBoneModel.seg(root, names, yfracs, "vertebra_" + i, 0.0f, cy, 1.2f, 0.8f, 0.9f, 0.6f, yMin, yMax);
        }
        for (int i = 0; i < 4; ++i) {
            float cy = 3.0f + (float)i * 2.0f;
            RegrowthBoneModel.seg(root, names, yfracs, "rib_l_" + i, -2.2f, cy, -0.2f, 1.6f, 0.45f, 1.6f, yMin, yMax);
            RegrowthBoneModel.seg(root, names, yfracs, "rib_r_" + i, 2.2f, cy, -0.2f, 1.6f, 0.45f, 1.6f, yMin, yMax);
        }
        RegrowthBoneModel.seg(root, names, yfracs, "pelvis", 0.0f, 11.0f, 0.0f, 2.5f, 1.0f, 1.2f, yMin, yMax);
    }
}
