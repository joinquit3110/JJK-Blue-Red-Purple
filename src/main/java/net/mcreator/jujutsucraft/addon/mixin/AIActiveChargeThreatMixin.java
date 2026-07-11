package net.mcreator.jujutsucraft.addon.mixin;

import net.mcreator.jujutsucraft.addon.combat.AiHeldChargeThreatMask;
import net.mcreator.jujutsucraft.procedures.AIActiveProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AIActiveProcedure.class, remap = false)
public class AIActiveChargeThreatMixin {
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
    private static double jjkbrp$hideHeldChargeStartupDouble(CompoundTag tag, String key) {
        return AiHeldChargeThreatMask.maskedDouble(
                JJKBRP$lastPersistentDataEntity.get(), JJKBRP$currentAiEntity.get(), tag, key);
    }

    @Redirect(method = "execute",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/nbt/CompoundTag;m_128471_(Ljava/lang/String;)Z"),
            remap = false)
    private static boolean jjkbrp$hideHeldChargeStartupBoolean(CompoundTag tag, String key) {
        return AiHeldChargeThreatMask.maskedBoolean(
                JJKBRP$lastPersistentDataEntity.get(), JJKBRP$currentAiEntity.get(), tag, key);
    }
}
