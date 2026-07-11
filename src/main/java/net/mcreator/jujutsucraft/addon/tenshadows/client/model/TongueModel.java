package net.mcreator.jujutsucraft.addon.tenshadows.client.model;

import net.mcreator.jujutsucraft.addon.tenshadows.client.ToadTongueAnchorClientState;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.toad.TongueEntity;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

/** The standalone trap hitbox renders the tongue cubes extracted from the original Toad geo. */
public final class TongueModel extends GeoModel<TongueEntity> {
    private static final ResourceLocation MODEL = new ResourceLocation(
            "jjkblueredpurple", "geo/toad_tongue.geo.json");
    private static final ResourceLocation ANIMATION = new ResourceLocation(
            "jjkblueredpurple", "animations/ten_shadows_construct.animation.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            "jujutsucraft", "textures/entities/toad.png");

    @Override
    public ResourceLocation getModelResource(TongueEntity entity) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(TongueEntity entity) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(TongueEntity entity) {
        return ANIMATION;
    }

    @Override
    public void setCustomAnimations(TongueEntity entity, long instanceId,
                                    AnimationState<TongueEntity> animationState) {
        super.setCustomAnimations(entity, instanceId, animationState);
        if (entity == null) {
            return;
        }
        float partialTick = animationState.getPartialTick();
        Vec3 fallbackStart = entity.anchorPoint(partialTick);
        Vec3 start = entity.anchorEntity() instanceof ToadEntity toad
                ? ToadTongueAnchorClientState.resolve(toad, fallbackStart) : fallbackStart;
        Vec3 end = entity.targetPoint(partialTick);
        float length = (float)(end.subtract(start).length()
                * entity.extensionProgress(partialTick));
        CoreGeoBone shaft = getAnimationProcessor().getBone("shaft");
        CoreGeoBone tip = getAnimationProcessor().getBone("tip");
        if (shaft != null) {
            // The original inflated shaft is 11.6 pixels long and begins exactly at the mouth.
            shaft.setScaleZ(Math.max(0.001F, length * 16.0F / 11.6F));
        }
        if (tip != null) {
            tip.setPosZ(length * 16.0F);
        }
    }
}
