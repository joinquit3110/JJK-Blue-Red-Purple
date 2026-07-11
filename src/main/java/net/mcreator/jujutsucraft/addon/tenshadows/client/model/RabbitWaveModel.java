package net.mcreator.jujutsucraft.addon.tenshadows.client.model;

import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveEntity;
import net.mcreator.jujutsucraft.client.model.ModelRabbitEscape;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Exact JJC Rabbit Escape geometry, repeated by the wave renderer. */
public final class RabbitWaveModel extends ModelRabbitEscape<RabbitWaveEntity> {
    private final ModelPart[] parts;
    private float instancePhase;
    private float instanceSpeed = 1.0F;

    public RabbitWaveModel(ModelPart root) {
        super(root);
        parts = new ModelPart[] {Head, Body, RightArm, LeftArm, RightLeg, LeftLeg};
    }

    public void setInstancePhase(float phase) {
        instancePhase = phase;
        instanceSpeed = 1.0F;
    }

    public void setInstanceMotion(float phase, float speed) {
        instancePhase = phase;
        instanceSpeed = Mth.clamp(speed, 0.55F, 1.55F);
    }

    @Override
    public void setupAnim(RabbitWaveEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch) {
        for (ModelPart part : parts) {
            part.resetPose();
            part.visible = true;
        }
        float runTime = ageInTicks * 0.82F * instanceSpeed + instancePhase;
        float hop = Mth.sin(runTime);
        float stride = Mth.cos(runTime) * 0.68F;
        RightArm.xRot += stride;
        LeftLeg.xRot += stride;
        LeftArm.xRot -= stride;
        RightLeg.xRot -= stride;
        Head.xRot += -0.14F + Mth.cos(runTime * 0.5F) * 0.08F;
        float pitch = entity.constructMode() == RabbitWaveEntity.MODE_DESCEND ? 0.12F
                : entity.constructMode() == RabbitWaveEntity.MODE_LIFT ? -0.16F
                : entity.constructMode() == RabbitWaveEntity.MODE_EMERGE ? -0.08F : -0.04F;
        Body.xRot += pitch;
        for (ModelPart part : parts) {
            part.y -= Mth.abs(hop) * 0.9F;
        }
    }
}
