package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.entity.Rika2Entity;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.mcreator.jujutsucraft.entity.model.Rika2Model", remap = false)
public abstract class Rika2ModelStorageResourceMixin {
    private static final ResourceLocation STORAGE_MODEL =
            new ResourceLocation("jjkblueredpurple", "geo/rika2.geo.json");
    private static final ResourceLocation STORAGE_TEXTURE =
            new ResourceLocation("jjkblueredpurple", "textures/entities/rika2.png");
    private static final ResourceLocation STORAGE_ANIMATION =
            new ResourceLocation("jjkblueredpurple", "animations/rika2.animation.json");

    @Inject(method = "getAnimationResource(Lnet/mcreator/jujutsucraft/entity/Rika2Entity;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void jjkbrp$useStorageAnimation(Rika2Entity entity, CallbackInfoReturnable<ResourceLocation> cir) {
        if (!AddonGameRules.clientEnabled(entity != null ? entity.level() : null,
                AddonGameRules.YUTA_COPY_SYSTEM_ENABLED,
                AddonGameRules.RIKA_CURSED_TOOL_STORAGE_ENABLED)) {
            return;
        }
        cir.setReturnValue(STORAGE_ANIMATION);
    }

    @Inject(method = "getModelResource(Lnet/mcreator/jujutsucraft/entity/Rika2Entity;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void jjkbrp$useStorageModel(Rika2Entity entity, CallbackInfoReturnable<ResourceLocation> cir) {
        if (!AddonGameRules.clientEnabled(entity != null ? entity.level() : null,
                AddonGameRules.YUTA_COPY_SYSTEM_ENABLED,
                AddonGameRules.RIKA_CURSED_TOOL_STORAGE_ENABLED)) {
            return;
        }
        cir.setReturnValue(STORAGE_MODEL);
    }

    @Inject(method = "getTextureResource(Lnet/mcreator/jujutsucraft/entity/Rika2Entity;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void jjkbrp$useStorageTexture(Rika2Entity entity, CallbackInfoReturnable<ResourceLocation> cir) {
        if (!AddonGameRules.clientEnabled(entity != null ? entity.level() : null,
                AddonGameRules.YUTA_COPY_SYSTEM_ENABLED,
                AddonGameRules.RIKA_CURSED_TOOL_STORAGE_ENABLED)) {
            return;
        }
        cir.setReturnValue(STORAGE_TEXTURE);
    }
}
