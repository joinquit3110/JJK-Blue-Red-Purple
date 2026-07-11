package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.ElephantVisualState;
import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Places the fall-catch rider visibly on the elephant's back rather than inside its torso. */
@Mixin(Entity.class)
public abstract class TenShadowsElephantSeatMixin {
    @Inject(method = {"positionRider", "m_19956_"}, at = @At("HEAD"), cancellable = true,
            remap = false, require = 0)
    private void jjkbrp$positionElephantRider(Entity passenger, Entity.MoveFunction moveFunction,
                                              CallbackInfo ci) {
        if (!((Object)this instanceof MaxElephantEntity elephant)
                || !(elephant instanceof ElephantVisualState visual)
                || visual.jjkbrp$getMode() != 1 || !elephant.hasPassenger(passenger)) {
            return;
        }
        Vec3 forward = Vec3.directionFromRotation(0.0F, elephant.getYRot());
        Vec3 seat = elephant.position().subtract(forward.scale(0.3D)).add(0.0D, 3.65D, 0.0D);
        moveFunction.accept(passenger, seat.x, seat.y, seat.z);
        ci.cancel();
    }
}
