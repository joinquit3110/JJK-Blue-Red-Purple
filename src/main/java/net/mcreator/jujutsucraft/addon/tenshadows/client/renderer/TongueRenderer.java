package net.mcreator.jujutsucraft.addon.tenshadows.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.mcreator.jujutsucraft.addon.tenshadows.client.ToadTongueAnchorClientState;
import net.mcreator.jujutsucraft.addon.tenshadows.client.ToadFirstPersonView;
import net.mcreator.jujutsucraft.addon.tenshadows.client.model.TongueModel;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.toad.TongueEntity;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class TongueRenderer extends GeoEntityRenderer<TongueEntity> {
    public TongueRenderer(EntityRendererProvider.Context context) {
        super(context, new TongueModel());
        shadowRadius = 0.0F;
    }

    @Override
    public void render(TongueEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, int packedLight) {
        if (entity.anchorEntity() instanceof ToadEntity toad && ToadFirstPersonView.hidesBody(toad)) {
            return;
        }
        Vec3 end = entity.targetPoint(partialTick);
        Vec3 fallbackStart = entity.anchorPoint(partialTick);
        Vec3 start = entity.anchorEntity() instanceof ToadEntity toad
                ? ToadTongueAnchorClientState.resolve(toad, fallbackStart) : fallbackStart;
        Vec3 direction = end.subtract(start).scale(entity.extensionProgress(partialTick));
        double length = direction.length();
        if (length < 0.05D) {
            return;
        }
        Vec3 midpoint = new Vec3(Mth.lerp(partialTick, entity.xOld, entity.getX()),
                Mth.lerp(partialTick, entity.yOld, entity.getY()),
                Mth.lerp(partialTick, entity.zOld, entity.getZ()));
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        float yaw = (float)Math.toDegrees(Math.atan2(direction.x, direction.z));
        float pitch = (float)-Math.toDegrees(Math.atan2(direction.y, horizontal));

        poseStack.pushPose();
        poseStack.translate(start.x - midpoint.x, start.y - midpoint.y, start.z - midpoint.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        super.render(entity, 180.0F, partialTick, poseStack, buffers, packedLight);
        poseStack.popPose();
    }

    @Override
    public RenderType getRenderType(TongueEntity entity, ResourceLocation texture,
                                    MultiBufferSource buffers, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    protected void applyRotations(TongueEntity entity, PoseStack poseStack, float ageInTicks,
            float rotationYaw, float partialTick) {
        // The segment is already aligned exactly from the toad mouth to the held target.
    }

    @Override
    protected float getDeathMaxRotation(TongueEntity entity) {
        return 0.0F;
    }
}
