package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.TenShadowsRideControl;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class TenShadowsPlayerDismountMixin {
    @Inject(method = {"wantsToStopRiding", "m_36342_"}, at = @At("HEAD"), cancellable = true,
            remap = false, require = 0)
    private void jjkbrp$keepControllerRideMounted(CallbackInfoReturnable<Boolean> cir) {
        Player player = (Player)(Object)this;
        if (TenShadowsRideControl.suppressesShiftDismount(player)) {
            cir.setReturnValue(false);
        }
    }
}
