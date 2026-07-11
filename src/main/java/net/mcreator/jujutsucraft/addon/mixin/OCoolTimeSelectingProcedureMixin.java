package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCooldownDisplay;
import net.mcreator.jujutsucraft.procedures.OCoolTimeSelectingProcedure;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = OCoolTimeSelectingProcedure.class, remap = false)
public class OCoolTimeSelectingProcedureMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$formatTenShadowsCooldown(Entity entity, CallbackInfoReturnable<String> cir) {
        int remaining = TenShadowsCooldownDisplay.clientRemaining(entity);
        if (remaining > 0) {
            cir.setReturnValue(TenShadowsCooldownDisplay.formatForOriginalHud(remaining));
        }
    }
}
