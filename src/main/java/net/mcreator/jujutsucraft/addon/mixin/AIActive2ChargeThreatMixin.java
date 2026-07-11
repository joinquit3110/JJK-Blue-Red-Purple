package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.AiHeldChargeThreatMask;
import net.mcreator.jujutsucraft.addon.util.DomainAddonUtils;
import net.mcreator.jujutsucraft.addon.combat.NpcMartialProfile;
import net.mcreator.jujutsucraft.procedures.AIActive2Procedure;
import net.mcreator.jujutsucraft.procedures.DetectEnemyProjectileProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.StartGuardProcedure;
import net.mcreator.jujutsucraft.procedures.WhenBackStepProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AIActive2Procedure.class, remap = false)
public class AIActive2ChargeThreatMixin {
    @Unique
    private static final ThreadLocal<Entity> JJKBRP$currentAiEntity = new ThreadLocal<>();

    @Unique
    private static final ThreadLocal<Entity> JJKBRP$lastPersistentDataEntity = new ThreadLocal<>();

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void jjkbrp$trackCurrentAiEntity(LevelAccessor world, double x, double y, double z,
            Entity entity, CallbackInfo ci) {
        JJKBRP$currentAiEntity.set(entity);
        JJKBRP$lastPersistentDataEntity.remove();
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void jjkbrp$clearCurrentAiEntity(LevelAccessor world, double x, double y, double z,
            Entity entity, CallbackInfo ci) {
        JJKBRP$currentAiEntity.remove();
        JJKBRP$lastPersistentDataEntity.remove();
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getPersistentData()Lnet/minecraft/nbt/CompoundTag;"),
            remap = false)
    private static CompoundTag jjkbrp$trackPersistentDataOwner(Entity entity) {
        JJKBRP$lastPersistentDataEntity.set(entity);
        return entity.getPersistentData();
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/nbt/CompoundTag;m_128459_(Ljava/lang/String;)D"),
            remap = false)
    private static double jjkbrp$hideHeldChargeStartupDamage(CompoundTag tag, String key) {
        return AiHeldChargeThreatMask.maskedDouble(
                JJKBRP$lastPersistentDataEntity.get(), JJKBRP$currentAiEntity.get(), tag, key);
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/nbt/CompoundTag;m_128471_(Ljava/lang/String;)Z"),
            remap = false)
    private static boolean jjkbrp$hideHeldChargeStartupPressZ(CompoundTag tag, String key) {
        return AiHeldChargeThreatMask.maskedBoolean(
                JJKBRP$lastPersistentDataEntity.get(), JJKBRP$currentAiEntity.get(), tag, key);
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/nbt/CompoundTag;m_128347_(Ljava/lang/String;D)V"),
            remap = false)
    private static void jjkbrp$suppressDefenseCountersDuringTargetStartup(CompoundTag tag, String key, double value) {
        Entity dataEntity = JJKBRP$lastPersistentDataEntity.get();
        Entity self = JJKBRP$currentAiEntity.get();
        boolean guardBackstepCounter = NpcMartialProfile.isBaseAiDefenseCounterKey(key) && value >= 20.0D;
        boolean flyingEvasionMode = NpcMartialProfile.isBaseAiFlyingEvasionMode(key, value);
        if (dataEntity == self && (guardBackstepCounter || flyingEvasionMode)
                && jjkbrp$targetIsOnlyUncommittedStartup(self)) {
            return;
        }
        tag.putDouble(key, value);
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/nbt/CompoundTag;m_128379_(Ljava/lang/String;Z)V"),
            remap = false)
    private static void jjkbrp$suppressBackstepInputDuringTargetStartup(CompoundTag tag, String key, boolean value) {
        Entity dataEntity = JJKBRP$lastPersistentDataEntity.get();
        Entity self = JJKBRP$currentAiEntity.get();
        if (dataEntity == self
                && "PRESS_S".equals(key)
                && value
                && jjkbrp$targetIsOnlyUncommittedStartup(self)) {
            return;
        }
        tag.putBoolean(key, value);
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/mcreator/jujutsucraft/procedures/LogicAttackProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)Z"),
            remap = false)
    private static boolean jjkbrp$hideOwnedHeldChargeStartupThreat(LevelAccessor world, Entity self, Entity candidate) {
        LivingEntity owner = DomainAddonUtils.resolveOwnerEntity(world, candidate);
        if (owner != null && owner != self
                && AiHeldChargeThreatMask.isHeldChargeStartup(owner, owner.getPersistentData())) {
            return false;
        }
        if (NpcMartialProfile.shouldSuppressCandidateReactionDuringTargetStartup(self, candidate)) {
            return false;
        }
        if (NpcMartialProfile.shouldSuppressProjectileReactionForSelfTarget(self, candidate)) {
            return false;
        }
        return LogicAttackProcedure.execute(world, self, candidate);
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/mcreator/jujutsucraft/procedures/DetectEnemyProjectileProcedure;execute(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)Z"),
            remap = false)
    private static boolean jjkbrp$hideOwnedHeldChargeStartupProjectile(Entity self, Entity projectile) {
        LivingEntity owner = DomainAddonUtils.resolveOwnerEntity(projectile);
        if (owner != null && owner != self
                && AiHeldChargeThreatMask.isHeldChargeStartup(owner, owner.getPersistentData())) {
            return false;
        }
        if (NpcMartialProfile.shouldSuppressCandidateReactionDuringTargetStartup(self, projectile)) {
            return false;
        }
        if (NpcMartialProfile.shouldSuppressProjectileReactionForSelfTarget(self, projectile)) {
            return false;
        }
        if (AiHeldChargeThreatMask.isScriptedProjectileStartup(projectile)) {
            return false;
        }
        return DetectEnemyProjectileProcedure.execute(self, projectile);
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/mcreator/jujutsucraft/procedures/StartGuardProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V"),
            remap = false)
    private static void jjkbrp$suppressGuardFromUncommittedTargetCharge(LevelAccessor world, Entity self) {
        if (jjkbrp$targetIsOnlyUncommittedStartup(self)) {
            return;
        }
        StartGuardProcedure.execute(world, self);
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/mcreator/jujutsucraft/procedures/WhenBackStepProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V"),
            remap = false)
    private static void jjkbrp$suppressBackstepFromUncommittedTargetCharge(LevelAccessor world, Entity self) {
        if (jjkbrp$targetIsOnlyUncommittedStartup(self)) {
            return;
        }
        WhenBackStepProcedure.execute(world, self);
    }

    @Unique
    private static boolean jjkbrp$targetIsOnlyUncommittedStartup(Entity self) {
        return NpcMartialProfile.shouldSuppressNpcDefenseActionAgainstTarget(self);
    }
}
