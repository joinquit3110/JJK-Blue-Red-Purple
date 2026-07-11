package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadRideController;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the rider in the Toad belly on both logical sides instead of above the vanilla mount offset. */
@Mixin(Entity.class)
public abstract class TenShadowsToadSeatMixin {
    @Inject(method = {"positionRider", "m_19956_"}, at = @At("HEAD"), cancellable = true,
            remap = false, require = 0)
    private void jjkbrp$positionRiderInside(Entity passenger, Entity.MoveFunction moveFunction,
                                            CallbackInfo ci) {
        if (!((Object)this instanceof ToadEntity toad) || !(passenger instanceof LivingEntity)
                || !toad.hasPassenger(passenger)) {
            return;
        }
        Vec3 seat = ToadRideController.seatPosition(toad, 0.08D);
        moveFunction.accept(passenger, seat.x, seat.y, seat.z);
        ci.cancel();
    }
}
