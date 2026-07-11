package net.mcreator.jujutsucraft.addon.tenshadows.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.mcreator.jujutsucraft.addon.tenshadows.client.model.ShadowHoundModel;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.dog.ShadowHoundEntity;
import net.mcreator.jujutsucraft.client.model.ModelDivineDog;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class ShadowHoundRenderer extends MobRenderer<ShadowHoundEntity, ShadowHoundModel> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            "jujutsucraft", "textures/entities/divinedogblack.png");

    public ShadowHoundRenderer(EntityRendererProvider.Context context) {
        super(context, new ShadowHoundModel(context.bakeLayer(ModelDivineDog.LAYER_LOCATION)), 0.0F);
    }

    @Override
    protected void scale(ShadowHoundEntity entity, PoseStack poseStack, float partialTick) {
        // The variant is explicitly a larger, incomplete manifestation of the original black dog.
        poseStack.scale(1.62F, 1.62F, 1.62F);
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowHoundEntity entity) {
        return TEXTURE;
    }

    @Override
    protected float getFlipDegrees(ShadowHoundEntity entity) {
        return 0.0F;
    }
}
