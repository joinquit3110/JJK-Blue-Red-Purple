package net.mcreator.jujutsucraft.addon.tenshadows.client.renderer;

import net.mcreator.jujutsucraft.addon.tenshadows.entity.dog.ShadowZoneEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** The zone is represented entirely by its server-broadcast smoke and ash particles. */
@OnlyIn(Dist.CLIENT)
public final class ShadowZoneRenderer extends EntityRenderer<ShadowZoneEntity> {
    private static final ResourceLocation EMPTY = new ResourceLocation("minecraft", "textures/misc/white.png");

    public ShadowZoneRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowZoneEntity entity) {
        return EMPTY;
    }
}
