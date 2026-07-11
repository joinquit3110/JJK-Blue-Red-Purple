package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.NueRideController;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hangs the rider beneath Nue's legs and keeps fall-recovery facing independent of camera input. */
@Mixin(Entity.class)
public abstract class TenShadowsNueSeatMixin {
    @Inject(method = {"positionRider", "m_19956_"}, at = @At("HEAD"), cancellable = true,
            remap = false, require = 0)
    private void jjkbrp$positionNueRider(Entity passenger, Entity.MoveFunction moveFunction, CallbackInfo ci) {
        if (!((Object)this instanceof NueEntity nue) || !(passenger instanceof LivingEntity living)
                || !nue.hasPassenger(passenger) || (!NueRideController.isRecoveryNue(nue)
                        && !NueRideController.isControlledNue(nue))) {
            return;
        }
        Vec3 seat = NueRideController.hangingSeatPosition(nue);
        moveFunction.accept(passenger, seat.x, seat.y, seat.z);
        if (NueRideController.isRecoveryNue(nue)) {
            living.setYRot(nue.getYRot());
            living.setYBodyRot(nue.getYRot());
            living.setYHeadRot(nue.getYRot());
            living.setXRot(0.0F);
        }
        ci.cancel();
    }
}
