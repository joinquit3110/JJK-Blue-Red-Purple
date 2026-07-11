package net.mcreator.jujutsucraft.addon.limb;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Deep head anatomy meshes (cervical spine and brain) used for the head's staged regrowth.
 *
 * <p>The head regrows in the order spine &rarr; brain &rarr; skull &rarr; facial muscle &rarr; skin.
 * These two meshes cover the first two stages; the skull, muscle and skin come from
 * {@link RegrowthBoneModel}, {@link RegrowthHeadPatchModel} and the live skin texture respectively.
 * Both meshes are authored in the head's local model space ({@code x[-4,4] y[-8,0] z[-4,4]}, origin at
 * the neck) so they follow the head part's live pose when {@link ModelPart#copyFrom(ModelPart) copied}.</p>
 */
public final class RegrowthHeadAnatomy {
    /** Lazily baked cervical spine column. */
    private static ModelPart spine;
    /** Lazily baked brain (two hemispheres, cerebellum, frontal lobe). */
    private static ModelPart brain;

    private RegrowthHeadAnatomy() {
    }

    /**
     * Returns the cervical spine mesh, building it on first use.
     *
     * @return baked spine root
     */
    public static ModelPart spine() {
        if (spine == null) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            CubeDeformation none = CubeDeformation.NONE;
            // A short column of cervical vertebrae rising from the neck into the skull base.
            for (int i = 0; i < 4; ++i) {
                float cy = -0.6f - (float)i * 1.0f;
                root.addOrReplaceChild("c" + i, CubeListBuilder.create().texOffs(0, 0).addBox(-0.8f, -0.45f, 0.3f, 1.6f, 0.9f, 1.4f, none), PartPose.offset(0.0f, cy, 0.0f));
            }
            spine = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }
        return spine;
    }

    /**
     * Returns the brain mesh, building it on first use.
     *
     * @return baked brain root
     */
    public static ModelPart brain() {
        if (brain == null) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            CubeDeformation none = CubeDeformation.NONE;
            // Two cerebral hemispheres, a frontal lobe and a cerebellum, fitted inside the cranium.
            root.addOrReplaceChild("hemi_l", CubeListBuilder.create().texOffs(0, 0).addBox(-3.0f, -7.1f, -2.2f, 3.0f, 3.6f, 4.4f, none), PartPose.ZERO);
            root.addOrReplaceChild("hemi_r", CubeListBuilder.create().texOffs(0, 0).addBox(0.0f, -7.1f, -2.2f, 3.0f, 3.6f, 4.4f, none), PartPose.ZERO);
            root.addOrReplaceChild("frontal", CubeListBuilder.create().texOffs(0, 0).addBox(-1.8f, -7.0f, -2.6f, 3.6f, 2.8f, 0.8f, none), PartPose.ZERO);
            root.addOrReplaceChild("cerebellum", CubeListBuilder.create().texOffs(0, 0).addBox(-1.6f, -4.6f, 0.4f, 3.2f, 2.0f, 2.0f, none), PartPose.ZERO);
            brain = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }
        return brain;
    }
}
