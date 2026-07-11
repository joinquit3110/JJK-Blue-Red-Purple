package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.NueRideController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.NueRideState;
import net.mcreator.jujutsucraft.client.model.ModelNue;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Holds Nue's climb/dive head angle instead of replaying a one-frame pitch every correction tick. */
@Mixin(value = ModelNue.class, remap = false)
public abstract class NueModelRidePoseMixin<T extends Entity> {
    @Shadow @Final public ModelPart Head;

    @Inject(method = {"setupAnim", "m_6973_"}, at = @At("TAIL"), remap = false, require = 0)
    private void jjkbrp$holdControlledFlightPitch(T entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof NueEntity nue && NueRideController.isControlledNue(nue)
                && nue instanceof NueRideState state) {
            Head.xRot = state.jjkbrp$getFlightHeadPitch();
        }
    }
}
