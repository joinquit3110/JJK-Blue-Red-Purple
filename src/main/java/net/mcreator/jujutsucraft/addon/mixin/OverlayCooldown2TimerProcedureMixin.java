package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCooldownDisplay;
import net.mcreator.jujutsucraft.procedures.OverlayCooldown2TimerProcedure;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = OverlayCooldown2TimerProcedure.class, remap = false)
public class OverlayCooldown2TimerProcedureMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$showTenShadowsTimer(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (TenShadowsCooldownDisplay.clientRemaining(entity) > 0) {
            cir.setReturnValue(true);
        }
    }
}
