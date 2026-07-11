package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.NueRideController;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.NueRideState;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = NueEntity.class, remap = false)
public abstract class NueRideStateMixin implements NueRideState {
    @Unique
    private static final EntityDataAccessor<Boolean> JJKBRP_RECOVERY = SynchedEntityData.defineId(
            NueEntity.class, EntityDataSerializers.BOOLEAN);
    @Unique
    private static final EntityDataAccessor<Boolean> JJKBRP_CONTROLLED = SynchedEntityData.defineId(
            NueEntity.class, EntityDataSerializers.BOOLEAN);
    @Unique
    private static final EntityDataAccessor<Float> JJKBRP_RECOVERY_YAW = SynchedEntityData.defineId(
            NueEntity.class, EntityDataSerializers.FLOAT);
    @Unique
    private static final EntityDataAccessor<Float> JJKBRP_FLIGHT_HEAD_PITCH = SynchedEntityData.defineId(
            NueEntity.class, EntityDataSerializers.FLOAT);

    @Inject(
            method = "<init>(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;)V",
            at = @At("TAIL"),
            remap = false)
    private void jjkbrp$defineRideState(EntityType<?> type, Level level, CallbackInfo ci) {
        SynchedEntityData data = ((NueEntity)(Object)this).getEntityData();
        data.define(JJKBRP_RECOVERY, false);
        data.define(JJKBRP_CONTROLLED, false);
        data.define(JJKBRP_RECOVERY_YAW, 0.0F);
        data.define(JJKBRP_FLIGHT_HEAD_PITCH, 0.0F);
    }

    @Inject(method = {"tick", "m_6075_"}, at = @At("TAIL"), remap = false, require = 0)
    private void jjkbrp$holdRecoveryHeading(CallbackInfo ci) {
        NueEntity nue = (NueEntity)(Object)this;
        if (!jjkbrp$isRecoveryRide()) {
            return;
        }
        float yaw = Mth.wrapDegrees(jjkbrp$getRecoveryYaw());
        nue.setYRot(yaw);
        nue.setYHeadRot(yaw);
        nue.setYBodyRot(yaw);
    }

    @Inject(method = {"readAdditionalSaveData", "m_7378_"}, at = @At("TAIL"),
            remap = false, require = 0)
    private void jjkbrp$restoreSavedRideState(CompoundTag tag, CallbackInfo ci) {
        NueRideController.restorePersistedRideState((NueEntity)(Object)this);
    }

    @Override
    public boolean jjkbrp$isRecoveryRide() {
        return ((NueEntity)(Object)this).getEntityData().get(JJKBRP_RECOVERY);
    }

    @Override
    public void jjkbrp$setRecoveryRide(boolean recovery) {
        ((NueEntity)(Object)this).getEntityData().set(JJKBRP_RECOVERY, recovery);
    }

    @Override
    public boolean jjkbrp$isControlledRide() {
        return ((NueEntity)(Object)this).getEntityData().get(JJKBRP_CONTROLLED);
    }

    @Override
    public void jjkbrp$setControlledRide(boolean controlled) {
        ((NueEntity)(Object)this).getEntityData().set(JJKBRP_CONTROLLED, controlled);
    }

    @Override
    public float jjkbrp$getRecoveryYaw() {
        return ((NueEntity)(Object)this).getEntityData().get(JJKBRP_RECOVERY_YAW);
    }

    @Override
    public void jjkbrp$setRecoveryYaw(float yaw) {
        ((NueEntity)(Object)this).getEntityData().set(JJKBRP_RECOVERY_YAW, Mth.wrapDegrees(yaw));
    }

    @Override
    public float jjkbrp$getFlightHeadPitch() {
        return ((NueEntity)(Object)this).getEntityData().get(JJKBRP_FLIGHT_HEAD_PITCH);
    }

    @Override
    public void jjkbrp$setFlightHeadPitch(float pitch) {
        ((NueEntity)(Object)this).getEntityData().set(JJKBRP_FLIGHT_HEAD_PITCH,
                Float.isFinite(pitch) ? Mth.clamp(pitch, -0.65F, 0.65F) : 0.0F);
    }
}
