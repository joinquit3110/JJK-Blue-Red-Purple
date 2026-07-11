package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.procedures.StunEffectStartedappliedProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = StunEffectStartedappliedProcedure.class, remap = false)
public class StunEffectStartedappliedProcedureMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$skipBaseStunPoseForMartialLock(LevelAccessor world, double x, double y, double z,
                                                              Entity entity, double amplifier, CallbackInfo ci) {
        if (entity == null) {
            return;
        }
        if (entity.getPersistentData().getBoolean("jjkbrp_grabbed")) {
            ci.cancel();
        }
    }
}
