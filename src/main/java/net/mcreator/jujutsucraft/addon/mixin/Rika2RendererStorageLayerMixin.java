package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.yuta.RikaStorageChainLayer;
import net.mcreator.jujutsucraft.client.renderer.Rika2Renderer;
import net.mcreator.jujutsucraft.entity.Rika2Entity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;

@Mixin(value = Rika2Renderer.class, remap = false)
public abstract class Rika2RendererStorageLayerMixin {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    private void jjkbrp$addRikaStorageChainLayer(EntityRendererProvider.Context renderManager, CallbackInfo ci) {
        GeoEntityRenderer<Rika2Entity> renderer = (GeoEntityRenderer<Rika2Entity>)(Object)this;
        renderer.addRenderLayer(new RikaStorageChainLayer((GeoRenderer<Rika2Entity>)(Object)this));
    }
}
