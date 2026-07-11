package net.mcreator.jujutsucraft.addon.tenshadows.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/** Captures the exact animated world-space pivot used by JJC's original tongue bone. */
public final class ToadTongueAnchorLayer extends GeoRenderLayer<ToadEntity> {
    public ToadTongueAnchorLayer(GeoRenderer<ToadEntity> renderer) {
        super(renderer);
    }

    @Override
    public void preRender(PoseStack poseStack, ToadEntity toad, BakedGeoModel bakedModel,
            RenderType renderType, MultiBufferSource buffers, VertexConsumer buffer,
            float partialTick, int packedLight, int packedOverlay) {
        bakedModel.getBone("tong").ifPresent(bone -> bone.setTrackingMatrices(true));
    }

    @Override
    public void renderForBone(PoseStack poseStack, ToadEntity toad, GeoBone bone,
            RenderType renderType, MultiBufferSource buffers, VertexConsumer buffer,
            float partialTick, int packedLight, int packedOverlay) {
        if (toad != null && bone != null && "tong".equals(bone.getName())) {
            ToadTongueAnchorClientState.update(toad, bone.getWorldPosition());
        }
    }
}
