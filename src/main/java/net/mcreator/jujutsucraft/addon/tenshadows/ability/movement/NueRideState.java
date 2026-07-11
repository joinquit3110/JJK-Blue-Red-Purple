package net.mcreator.jujutsucraft.addon.tenshadows.ability.movement;

/** Synced Nue ride flags used by client travel, seat and mount-message hooks. */
public interface NueRideState {
    boolean jjkbrp$isRecoveryRide();

    void jjkbrp$setRecoveryRide(boolean recovery);

    boolean jjkbrp$isControlledRide();

    void jjkbrp$setControlledRide(boolean controlled);

    float jjkbrp$getRecoveryYaw();

    void jjkbrp$setRecoveryYaw(float yaw);

    float jjkbrp$getFlightHeadPitch();

    void jjkbrp$setFlightHeadPitch(float pitch);
}
