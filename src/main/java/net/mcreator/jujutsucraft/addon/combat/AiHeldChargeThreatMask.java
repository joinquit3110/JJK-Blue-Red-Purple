package net.mcreator.jujutsucraft.addon.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

public final class AiHeldChargeThreatMask {
    private AiHeldChargeThreatMask() {
    }

    public static double maskedDouble(Entity dataEntity, Entity self, CompoundTag tag, String key) {
        if ((isForeignHeldChargeStartup(dataEntity, self, tag)
                || isForeignScriptedProjectileStartup(dataEntity, self, tag))
                && ("skill".equals(key) || "Damage".equals(key))) {
            return 0.0D;
        }
        return tag.getDouble(key);
    }

    public static boolean maskedBoolean(Entity dataEntity, Entity self, CompoundTag tag, String key) {
        boolean value = tag.getBoolean(key);
        if ((isForeignHeldChargeStartup(dataEntity, self, tag)
                || isForeignScriptedProjectileStartup(dataEntity, self, tag))
                && ("PRESS_Z".equals(key) || "attack".equals(key))) {
            return false;
        }
        return value;
    }

    public static boolean isHeldChargeStartup(CompoundTag tag) {
        return isHeldChargeStartup(null, tag);
    }

    public static boolean isHeldChargeStartup(Entity dataEntity, CompoundTag tag) {
        long tick = dataEntity != null ? dataEntity.tickCount : Long.MIN_VALUE;
        return NpcMartialProfile.isUncommittedStartup(tag, tick);
    }

    private static boolean isForeignHeldChargeStartup(Entity dataEntity, Entity self, CompoundTag tag) {
        return tag != null
                && dataEntity != null
                && dataEntity != self
                && dataEntity.getPersistentData() == tag
                && isHeldChargeStartup(dataEntity, tag);
    }

    public static boolean isScriptedProjectileStartup(Entity projectile) {
        return projectile != null
                && NpcMartialProfile.shouldIgnoreScriptedProjectileForNpcDefense(
                entityTypeId(projectile), projectile.getPersistentData());
    }

    private static boolean isForeignScriptedProjectileStartup(Entity dataEntity, Entity self, CompoundTag tag) {
        return tag != null
                && dataEntity != null
                && dataEntity != self
                && dataEntity.getPersistentData() == tag
                && isScriptedProjectileStartup(dataEntity);
    }

    private static String entityTypeId(Entity entity) {
        ResourceLocation id = entity == null ? null : ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return id == null ? "" : id.toString();
    }
}
