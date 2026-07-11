package net.mcreator.jujutsucraft.addon.tenshadows.client.model;

import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.mcreator.jujutsucraft.client.model.ModelPiercing_Ox;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Exact JJC Piercing Ox geometry with a forceful charge cycle. */
public final class OxModel extends ModelPiercing_Ox<OxEntity> {
    private final ModelPart[] parts;

    public OxModel(ModelPart root) {
        super(root);
        parts = new ModelPart[] {head, body, LeftLeg, RightLeg, LeftArm, RightArm};
    }

    @Override
    public void setupAnim(OxEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch) {
        for (ModelPart part : parts) {
            part.resetPose();
            part.visible = true;
        }
        float stride = Mth.sin(ageInTicks * 0.88F) * 0.76F;
        LeftArm.xRot += stride;
        RightLeg.xRot += stride;
        RightArm.xRot -= stride;
        LeftLeg.xRot -= stride;
        head.xRot += entity.constructMode() == OxEntity.MODE_RIDE ? -0.3F : -0.18F;
        head.yRot += Mth.sin(ageInTicks * 0.09F) * 0.035F;
        float lift = Mth.abs(Mth.sin(ageInTicks * 0.88F)) * 0.75F;
        for (ModelPart part : parts) {
            part.y -= lift;
        }
        body.xRot += entity.constructMode() == OxEntity.MODE_RIDE ? -0.08F : 0.03F;
    }
}
