package net.mcreator.jujutsucraft.addon.tenshadows.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.mcreator.jujutsucraft.addon.tenshadows.client.model.OrochiModel;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.orochi.OrochiEntity;
import net.mcreator.jujutsucraft.client.model.ModelGreatSerpent;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Renders the addon manifestation through JJC's original Great Serpent layer and texture. */
public final class OrochiRenderer extends MobRenderer<OrochiEntity, OrochiModel> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            "jujutsucraft", "textures/entities/greatserpent.png");

    public OrochiRenderer(EntityRendererProvider.Context context) {
        super(context, new OrochiModel(context.bakeLayer(ModelGreatSerpent.LAYER_LOCATION)), 0.15F);
    }

    @Override
    public ResourceLocation getTextureLocation(OrochiEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void setupRotations(OrochiEntity entity, PoseStack poseStack, float ageInTicks,
                                  float rotationYaw, float partialTick) {
        super.setupRotations(entity, poseStack, ageInTicks, rotationYaw, partialTick);
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        // The source model runs tail-to-head along +world Y after Minecraft's model flip. Turn that
        // exact axis into the entity's synced root-to-head direction without moving the root.
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F - pitch));
    }

    @Override
    public boolean shouldRender(OrochiEntity entity, Frustum frustum, double cameraX,
                                double cameraY, double cameraZ) {
        if (super.shouldRender(entity, frustum, cameraX, cameraY, cameraZ)) {
            return true;
        }
        float yaw = entity.getYRot() * Mth.DEG_TO_RAD;
        float pitch = entity.getXRot() * Mth.DEG_TO_RAD;
        float horizontal = Mth.cos(pitch);
        Vec3 direction = new Vec3(-Mth.sin(yaw) * horizontal, -Mth.sin(pitch),
                Mth.cos(yaw) * horizontal);
        Vec3 head = entity.position().add(direction.scale(entity.headDistance()));
        return frustum.isVisible(new AABB(entity.position(), head).inflate(2.5D));
    }
}
