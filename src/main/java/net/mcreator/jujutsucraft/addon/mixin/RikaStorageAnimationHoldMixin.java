package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.yuta.RikaStorageVisualClient;
import net.mcreator.jujutsucraft.entity.Rika2Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

@Mixin(value = Rika2Entity.class, remap = false)
public abstract class RikaStorageAnimationHoldMixin {
    private static final RawAnimation STORAGE_OPEN_HOLD = RawAnimation.begin().thenLoop("hold");

    @Inject(method = "movementPredicate", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void jjkbrp$holdStorageOpenAnimation(AnimationState event, CallbackInfoReturnable<PlayState> cir) {
        Rika2Entity rika = (Rika2Entity)(Object)this;
        if (!RikaStorageVisualClient.holdOpenPose(rika.getId(), 0.0F)) {
            return;
        }
        cir.setReturnValue(event.setAndContinue(STORAGE_OPEN_HOLD));
    }
}
