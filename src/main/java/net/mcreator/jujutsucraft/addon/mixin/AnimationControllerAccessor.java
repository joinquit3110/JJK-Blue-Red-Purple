package net.mcreator.jujutsucraft.addon.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import software.bernie.geckolib.core.animation.AnimationController;

@Mixin(value = AnimationController.class, remap = false)
public interface AnimationControllerAccessor {
    @Accessor("tickOffset")
    void jjkbrp$setTickOffset(double tickOffset);
}
