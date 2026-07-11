package net.mcreator.jujutsucraft.addon.tenshadows.ability.water;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Swappable semantic VFX/SFX seam for Piercing Water. */
public interface WaterEffects {
    WaterEffects DEFAULT = DefaultWaterEffects.INSTANCE;

    default void start(ServerLevel level, LivingEntity caster) {
    }

    default void charge(ServerLevel level, LivingEntity caster, Vec3[] orbs, Vec3[] hands,
                        int chargeTicks, int maxChargeTicks, int particleBudget) {
    }

    default void fullCharge(ServerLevel level, LivingEntity caster) {
    }

    default void beam(ServerLevel level, LivingEntity caster, List<Vec3> samples, Vec3 head,
                      int particleBudget) {
    }

    default void entityImpact(ServerLevel level, Vec3 position, Vec3 direction) {
    }

    default void blockImpact(ServerLevel level, Vec3 position, Vec3 direction) {
    }

    default void end(ServerLevel level, LivingEntity caster, PiercingWaterController.EndReason reason) {
    }
}
