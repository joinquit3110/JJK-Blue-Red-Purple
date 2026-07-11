package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.AiHeldChargeThreatMask;
import net.mcreator.jujutsucraft.addon.combat.NpcMartialProfile;
import net.mcreator.jujutsucraft.procedures.AIActiveFlyingProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AIActiveFlyingProcedure.class, remap = false)
public class AIActiveFlyingChargeThreatMixin {
    @Unique
    private static final ThreadLocal<Entity> JJKBRP$currentAiEntity = new ThreadLocal<>();

    @Unique
    private static final ThreadLocal<Entity> JJKBRP$lastPersistentDataEntity = new ThreadLocal<>();

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void jjkbrp$trackCurrentAiEntity(LevelAccessor world, Entity entity, CallbackInfo ci) {
        JJKBRP$currentAiEntity.set(entity);
        JJKBRP$lastPersistentDataEntity.remove();
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void jjkbrp$clearCurrentAiEntity(LevelAccessor world, Entity entity, CallbackInfo ci) {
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
    private static double jjkbrp$hideHeldChargeStartupDouble(CompoundTag tag, String key) {
        Entity dataEntity = JJKBRP$lastPersistentDataEntity.get();
        Entity self = JJKBRP$currentAiEntity.get();
        if (dataEntity == self
                && NpcMartialProfile.isBaseAiFlyingEvasionMode(key, tag.getDouble(key))
                && NpcMartialProfile.shouldSuppressNpcDefenseActionAgainstTarget(self)) {
            return 0.0D;
        }
        return AiHeldChargeThreatMask.maskedDouble(
                dataEntity, self, tag, key);
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/nbt/CompoundTag;m_128347_(Ljava/lang/String;D)V"),
            remap = false)
    private static void jjkbrp$suppressFlyingEvasionDuringTargetStartup(CompoundTag tag, String key, double value) {
        Entity dataEntity = JJKBRP$lastPersistentDataEntity.get();
        Entity self = JJKBRP$currentAiEntity.get();
        if (dataEntity == self
                && NpcMartialProfile.isBaseAiFlyingEvasionMode(key, value)
                && NpcMartialProfile.shouldSuppressNpcDefenseActionAgainstTarget(self)) {
            return;
        }
        tag.putDouble(key, value);
    }
}
