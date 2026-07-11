package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.client.ToadTongueAnchorLayer;
import net.mcreator.jujutsucraft.client.renderer.ToadRenderer;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;

@Mixin(value = ToadRenderer.class, remap = false)
public abstract class ToadRendererTongueAnchorLayerMixin {
    @SuppressWarnings("unchecked")
    @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    private void jjkbrp$trackOriginalTongueBone(EntityRendererProvider.Context context, CallbackInfo ci) {
        GeoEntityRenderer<ToadEntity> renderer = (GeoEntityRenderer<ToadEntity>)(Object)this;
        renderer.addRenderLayer(new ToadTongueAnchorLayer((GeoRenderer<ToadEntity>)(Object)this));
    }
}
