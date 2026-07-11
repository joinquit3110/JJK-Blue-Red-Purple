package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.ElephantController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.NueRideController;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveEntity;
import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removes vanilla's bent seated legs before the full-body custom ride clip is applied. */
@Mixin(value = PlayerModel.class, priority = 500)
public abstract class TenShadowsRidePoseMixin<T extends LivingEntity> {
    @Inject(method = {"setupAnim", "m_6973_"}, at = @At("HEAD"), remap = false, require = 0)
    private void jjkbrp$useCustomRidePose(T living, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        Entity vehicle = living.getVehicle();
        if (vehicle instanceof RabbitWaveEntity
                || vehicle instanceof OxEntity ox && ox.constructMode() == OxEntity.MODE_RIDE
                || vehicle instanceof MaxElephantEntity && ElephantController.isCatch(vehicle)
                || vehicle instanceof NueEntity
                        && (NueRideController.isControlledNue(vehicle)
                                || NueRideController.isRecoveryNue(vehicle))) {
            ((PlayerModel<?>)(Object)this).riding = false;
        }
    }

}
