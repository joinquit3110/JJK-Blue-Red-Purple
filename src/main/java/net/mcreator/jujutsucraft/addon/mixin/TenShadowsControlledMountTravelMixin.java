package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.NueRideController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadRideController;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prevents the base passenger travel override from moving a mount a second time after our controller. */
@Mixin(value = {ToadEntity.class, NueEntity.class}, remap = false)
public abstract class TenShadowsControlledMountTravelMixin {
    @Inject(method = {"travel", "m_7023_"}, at = @At("HEAD"), cancellable = true,
            remap = false, require = 0)
    private void jjkbrp$useOnlyAddonRideMovement(Vec3 travelVector, CallbackInfo ci) {
        Object self = this;
        if (self instanceof ToadEntity toad && ToadRideController.isControlledToad(toad)) {
            ci.cancel();
            return;
        }
        if (self instanceof NueEntity nue && (NueRideController.isRecoveryNue(nue)
                || NueRideController.travelControlledRide(nue))) {
            ci.cancel();
        }
    }
}
