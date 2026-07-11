package net.mcreator.jujutsucraft.addon.piercingblood;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import org.joml.Matrix4f;

/**
 * Piercing Blood projectile renderer.
 *
 * <p>The projectile uses a thin cross-plane model and a custom 10-frame vertical spritesheet. The
 * frame is selected manually through UVs so the texture reads as a fast, ragged blood streak while
 * staying independent from external mod assets.</p>
 */
@OnlyIn(Dist.CLIENT)
public class BloodShardRenderer extends EntityRenderer<BloodShardEntity> {

    private static final ResourceLocation BLOOD_TEXTURE =
            new ResourceLocation("jjkblueredpurple", "textures/entity/piercing_blood.png");

    private static final float HALF_WIDTH = 0.54F;
    private static final float HALF_LENGTH = 1.12F;
    private static final int FRAME_COUNT = 10;

    public BloodShardRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(BloodShardEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();

        float yaw = entity.projectileYaw();
        float pitch = entity.projectilePitch();
        Vec3 velocity = entity.getDeltaMovement();
        if (velocity.lengthSqr() > 1.0E-6D) {
            yaw = (float) (Math.atan2(velocity.z, velocity.x) * (180.0D / Math.PI) - 90.0D);
            double horizontal = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
            pitch = (float) (-(Math.atan2(velocity.y, horizontal) * (180.0D / Math.PI)));
        }

        poseStack.mulPose(Axis.YP.rotationDegrees(-Mth.wrapDegrees(yaw)));
        poseStack.mulPose(Axis.XP.rotationDegrees(Mth.wrapDegrees(pitch)));

        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(BLOOD_TEXTURE));
        int overlay = OverlayTexture.NO_OVERLAY;
        int frame = Math.floorMod(entity.tickCount / 2, FRAME_COUNT);
        float v0 = (float) frame / (float) FRAME_COUNT;
        float v1 = (float) (frame + 1) / (float) FRAME_COUNT;

        // Vertical plane: local X/Y face, stretched along local Z.
        vertex(vc, pose, matrix, 0.0F, -HALF_WIDTH, -HALF_LENGTH, 0.0F, v1, packedLight, overlay);
        vertex(vc, pose, matrix, 0.0F, HALF_WIDTH, -HALF_LENGTH, 1.0F, v1, packedLight, overlay);
        vertex(vc, pose, matrix, 0.0F, HALF_WIDTH, HALF_LENGTH, 1.0F, v0, packedLight, overlay);
        vertex(vc, pose, matrix, 0.0F, -HALF_WIDTH, HALF_LENGTH, 0.0F, v0, packedLight, overlay);

        // Cross plane, rotated 90 degrees around the projectile axis.
        vertex(vc, pose, matrix, -HALF_WIDTH, 0.0F, -HALF_LENGTH, 0.0F, v1, packedLight, overlay);
        vertex(vc, pose, matrix, HALF_WIDTH, 0.0F, -HALF_LENGTH, 1.0F, v1, packedLight, overlay);
        vertex(vc, pose, matrix, HALF_WIDTH, 0.0F, HALF_LENGTH, 1.0F, v0, packedLight, overlay);
        vertex(vc, pose, matrix, -HALF_WIDTH, 0.0F, HALF_LENGTH, 0.0F, v0, packedLight, overlay);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Matrix4f matrix, float x, float y, float z,
                               float u, float v, int packedLight, int overlay) {
        vc.vertex(matrix, x, y, z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(overlay)
                .uv2(packedLight)
                .normal(pose.normal(), 0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(BloodShardEntity entity) {
        return BLOOD_TEXTURE;
    }
}
