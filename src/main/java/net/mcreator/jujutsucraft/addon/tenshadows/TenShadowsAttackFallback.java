package net.mcreator.jujutsucraft.addon.tenshadows;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;

/** Uses the real base Attack move as the confirmation fallback for the Target wheel command. */
public final class TenShadowsAttackFallback {
    private TenShadowsAttackFallback() {
    }

    /**
     * @return true when the original sweep was consumed or replaced.
     */
    public static boolean handleSweep(LevelAccessor world, double x, double y, double z, Entity attacker) {
        if (world == null || world.isClientSide() || !(attacker instanceof LivingEntity owner)) {
            return false;
        }
        if (owner.getPersistentData().getInt(TenShadowsTargeting.KEY_AIM_MODE) != TenShadowsTargeting.AIM_NONE) {
            TenShadowsTargeting.confirmAim(owner);
            return true;
        }
        return owner.getPersistentData().getLong(TenShadowsTargeting.KEY_AIM_CONFIRM_TICK)
                == owner.level().getGameTime();
    }

    public static boolean allowsDamage(Entity attacker, Entity target) {
        return true;
    }

    public static boolean isBarrage(Entity attacker) {
        if (attacker == null) {
            return false;
        }
        double counter = attacker.getPersistentData().getDouble("cnt5");
        return counter > 0.0D && counter < 100.0D;
    }
}
