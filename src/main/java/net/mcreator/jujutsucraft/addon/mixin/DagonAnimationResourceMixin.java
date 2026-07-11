package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.entity.DagonEntity;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.mcreator.jujutsucraft.entity.model.DagonModel", remap = false)
public abstract class DagonAnimationResourceMixin {
    private static final ResourceLocation JJKBRP_HUMAN_ANIMATION =
            new ResourceLocation("jjkblueredpurple", "animations/human.animation.json");

    @Inject(method = "getAnimationResource", at = @At("HEAD"), cancellable = true, remap = false)
    private void jjkbrpUseAddonHumanAnimationForHumanoidDagon(DagonEntity entity,
            CallbackInfoReturnable<ResourceLocation> cir) {
        if (entity != null && ((Integer)entity.getEntityData().get(DagonEntity.DATA_form)).intValue() == 1) {
            cir.setReturnValue(JJKBRP_HUMAN_ANIMATION);
        }
    }
}
