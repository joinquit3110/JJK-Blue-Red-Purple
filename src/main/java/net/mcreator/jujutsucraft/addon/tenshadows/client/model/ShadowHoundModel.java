package net.mcreator.jujutsucraft.addon.tenshadows.client.model;

import net.mcreator.jujutsucraft.addon.tenshadows.entity.dog.ShadowHoundEntity;
import net.mcreator.jujutsucraft.client.model.ModelDivineDog;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** The exact JJC Divine Dog mesh with addon-only incomplete and aerial poses. */
public final class ShadowHoundModel extends ModelDivineDog<ShadowHoundEntity> {
    private final ModelPart[] parts;

    public ShadowHoundModel(ModelPart root) {
        super(root);
        parts = new ModelPart[] {Head, NeckHair, BodyMain, RightArm, LeftArm, RightLeg, LeftLeg, Tail};
    }

    @Override
    public void setupAnim(ShadowHoundEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch) {
        resetAll();
        Head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        Head.xRot = headPitch * Mth.DEG_TO_RAD;

        int style = entity.barrageStyle();
        // The original dog mesh supplies the readable head/limbs; dense server smoke completes the torso.
        BodyMain.visible = false;
        Tail.visible = false;
        if (style == 0) {
            RightLeg.visible = false;
        } else if (style == 1) {
            RightArm.visible = false;
        } else {
            LeftLeg.visible = false;
        }

        float age = ageInTicks + style * 2.7F;
        switch (entity.constructMode()) {
            case ShadowHoundEntity.PHASE_STAGGER -> poseManifest(entity.constructProgress(), style);
            case ShadowHoundEntity.PHASE_LEAP -> poseLeap(entity.constructProgress(), style);
            case ShadowHoundEntity.PHASE_AIR_RUN -> poseAirRun(age, style);
            case ShadowHoundEntity.PHASE_DIVE -> poseDive(age, style);
            default -> poseIdle(age);
        }
    }

    private void resetAll() {
        for (ModelPart part : parts) {
            part.resetPose();
            part.visible = true;
            part.xScale = 1.0F;
            part.yScale = 1.0F;
            part.zScale = 1.0F;
        }
    }

    private void poseManifest(float progress, int style) {
        float manifest = Mth.clamp(progress, 0.0F, 1.0F);
        float horizontalScale = 0.38F + manifest * 0.62F;
        float verticalScale = 0.24F + manifest * 0.76F;
        for (ModelPart part : parts) {
            part.xScale = horizontalScale;
            part.yScale = verticalScale;
            part.zScale = horizontalScale;
            part.y += (1.0F - manifest) * 5.0F;
            part.yRot += (style - 1) * 0.22F * (1.0F - manifest);
        }
        Head.xRot -= 0.16F;
    }

    private void poseLeap(float progress, int style) {
        float arc = Mth.sin(Mth.clamp(progress, 0.0F, 1.0F) * Mth.PI);
        float spread = style == 0 ? 0.78F : style == 1 ? 0.62F : 0.92F;
        RightArm.xRot -= spread + arc * (0.18F + style * 0.06F);
        LeftArm.xRot -= spread - arc * (0.12F - style * 0.05F);
        RightLeg.xRot += 0.7F - arc * 0.24F;
        LeftLeg.xRot += 0.56F + arc * (style == 2 ? 0.22F : -0.1F);
        Head.xRot -= 0.18F + arc * 0.13F;
        rotateBody(-0.08F - arc * 0.08F, (style - 1) * 0.09F * arc,
                (style - 1) * 0.18F * arc);
    }

    private void poseAirRun(float age, int style) {
        if (style == 0) {
            float stride = Mth.sin(age * 1.55F) * 0.92F;
            RightArm.xRot += stride - 0.16F;
            LeftLeg.xRot += stride + 0.12F;
            LeftArm.xRot += -stride - 0.2F;
            RightLeg.xRot += -stride + 0.08F;
            offsetAllY(-Mth.abs(Mth.sin(age * 1.55F)) * 0.8F);
            rotateBody(0.0F, Mth.sin(age * 0.38F) * 0.07F,
                    -0.13F + Mth.sin(age * 0.55F) * 0.06F);
        } else if (style == 1) {
            float stride = Mth.sin(age * 1.05F) * 0.74F;
            RightArm.xRot += stride - 0.35F;
            LeftArm.xRot += -stride - 0.35F;
            RightLeg.xRot += -stride + 0.48F;
            LeftLeg.xRot += stride + 0.48F;
            rotateBody(-0.12F + Mth.sin(age * 0.28F) * 0.045F,
                    Mth.sin(age * 0.43F) * 0.12F, Mth.sin(age * 0.31F) * 0.11F);
        } else {
            float stride = Mth.sin(age * 1.95F) * 1.04F;
            RightArm.xRot += stride - 0.42F;
            LeftArm.xRot += -stride - 0.05F;
            RightLeg.xRot += -stride + 0.22F;
            LeftLeg.xRot += stride + 0.58F;
            rotateBody(-0.1F, Mth.sin(age * 0.34F) * 0.09F,
                    0.16F + Mth.sin(age * 0.68F) * 0.08F);
        }
        Head.xRot -= 0.2F - Mth.sin(age * 0.37F) * 0.045F;
        Head.yRot += Mth.sin(age * 0.29F) * 0.045F;
        Tail.yRot += Mth.sin(age * 0.42F) * 0.24F;
    }

    private void poseDive(float age, int style) {
        if (style == 0) {
            RightArm.xRot -= 1.28F;
            LeftArm.xRot -= 0.92F;
            RightLeg.xRot += 0.74F;
            LeftLeg.xRot += 1.02F;
            rotateBody(-0.15F, 0.12F, -0.2F);
        } else if (style == 1) {
            RightArm.xRot -= 1.12F;
            LeftArm.xRot -= 1.12F;
            RightLeg.xRot += 0.98F;
            LeftLeg.xRot += 0.98F;
            rotateBody(-0.33F, 0.0F, Mth.sin(age * 0.48F) * 0.025F);
        } else {
            RightArm.xRot -= 0.9F;
            LeftArm.xRot -= 1.34F;
            RightLeg.xRot += 1.1F;
            LeftLeg.xRot += 0.66F;
            rotateBody(-0.15F, -0.16F, 0.24F);
        }
        Head.xRot += 0.28F;
    }

    private void poseIdle(float age) {
        Head.xRot += -0.08F + Mth.sin(age * 0.18F) * 0.035F;
        RightArm.xRot -= 0.14F;
        LeftArm.xRot -= 0.14F;
        RightLeg.xRot += 0.1F;
        LeftLeg.xRot += 0.1F;
    }

    private void rotateBody(float x, float y, float z) {
        BodyMain.xRot += x;
        BodyMain.yRot += y;
        BodyMain.zRot += z;
        NeckHair.xRot += x;
        NeckHair.yRot += y;
        NeckHair.zRot += z;
    }

    private void offsetAllY(float amount) {
        for (ModelPart part : parts) {
            part.y += amount;
        }
    }
}
