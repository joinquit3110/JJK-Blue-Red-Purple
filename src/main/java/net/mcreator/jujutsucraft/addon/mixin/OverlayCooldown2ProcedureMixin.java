package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsCooldownDisplay;
import net.mcreator.jujutsucraft.procedures.OverlayCooldown2Procedure;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = OverlayCooldown2Procedure.class, remap = false)
public class OverlayCooldown2ProcedureMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void jjkbrp$showTenShadowsCooldown(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (TenShadowsCooldownDisplay.clientRemaining(entity) > 0) {
            cir.setReturnValue(true);
        }
    }
}
