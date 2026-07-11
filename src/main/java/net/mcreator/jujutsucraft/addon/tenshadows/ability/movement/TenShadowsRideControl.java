package net.mcreator.jujutsucraft.addon.tenshadows.ability.movement;

import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit.RabbitWaveEntity;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.toad.ToadRideController;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Centralizes rides whose lifetime is controlled by the addon rather than vanilla sneak-dismount. */
public final class TenShadowsRideControl {
    private static final String KEY_CONTROLLER_DISMOUNT = "jjkbrp_ts_controller_dismount";

    private TenShadowsRideControl() {
    }

    public static boolean suppressesShiftDismount(LivingEntity rider) {
        if (rider == null || controllerDismountAllowed(rider)) {
            return false;
        }
        Entity vehicle = rider.getVehicle();
        return vehicle instanceof RabbitWaveEntity
                || vehicle instanceof OxEntity ox && ox.constructMode() == OxEntity.MODE_RIDE
                || vehicle instanceof MaxElephantEntity && ElephantController.isCatch(vehicle)
                || vehicle instanceof NueEntity && NueRideController.isRecoveryNue(vehicle)
                || vehicle instanceof ToadEntity toad && ToadRideController.isControlledToad(toad);
    }

    /** Client spawn data is intentionally minimal, so use the ride entity type to hide vanilla's hint. */
    public static boolean suppressesOnboardMessage(LivingEntity rider) {
        if (rider == null) {
            return false;
        }
        Entity vehicle = rider.getVehicle();
        return vehicle instanceof RabbitWaveEntity
                || vehicle instanceof OxEntity ox && ox.constructMode() == OxEntity.MODE_RIDE
                || vehicle instanceof MaxElephantEntity && ElephantController.isCatch(vehicle)
                || vehicle instanceof NueEntity && NueRideController.isRecoveryNue(vehicle);
    }

    public static boolean controllerDismountAllowed(LivingEntity rider) {
        return rider != null && rider.getPersistentData().getBoolean(KEY_CONTROLLER_DISMOUNT);
    }

    public static void dismountByController(LivingEntity rider) {
        if (rider == null || !rider.isPassenger()) {
            return;
        }
        rider.getPersistentData().putBoolean(KEY_CONTROLLER_DISMOUNT, true);
        try {
            rider.stopRiding();
        } finally {
            rider.getPersistentData().remove(KEY_CONTROLLER_DISMOUNT);
        }
    }
}
