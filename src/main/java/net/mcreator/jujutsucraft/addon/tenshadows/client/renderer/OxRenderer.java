package net.mcreator.jujutsucraft.addon.tenshadows.client.renderer;

import net.mcreator.jujutsucraft.addon.tenshadows.client.model.OxModel;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.mcreator.jujutsucraft.client.model.ModelPiercing_Ox;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class OxRenderer extends MobRenderer<OxEntity, OxModel> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            "jujutsucraft", "textures/entities/piercingox.png");

    public OxRenderer(EntityRendererProvider.Context context) {
        super(context, new OxModel(context.bakeLayer(ModelPiercing_Ox.LAYER_LOCATION)), 0.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(OxEntity entity) {
        return TEXTURE;
    }

    @Override
    protected float getFlipDegrees(OxEntity entity) {
        return 0.0F;
    }
}
