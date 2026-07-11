package net.mcreator.jujutsucraft.addon.tenshadows.ability.water;

import java.util.List;
import net.mcreator.jujutsucraft.addon.combat.NpcMartialProfile;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsBlockPolicy;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.LogicBetrayalProcedure;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Independent water beam sweep; it never reads or writes PiercingBloodState. */
public final class PiercingWaterSweep {
    private static final double HIT_QUERY_SIZE = 1.0D;
    private static final double ATTACK_RANGE = 2.0D;
    private static final double ATTACK_KNOCKBACK = 1.0D;
    private static final double PROJECTILE_TYPE = 1.0D;
    private static final double BLOCK_RANGE = 2.0D;

    private PiercingWaterSweep() {
    }

    public interface Hooks {
        default boolean canHit(ServerLevel level, LivingEntity caster, LivingEntity target) {
            return LogicAttackProcedure.execute(level, caster, target)
                    && !LogicBetrayalProcedure.execute(level, caster, target);
        }
    }

    public static void apply(ServerLevel level, LivingEntity caster, List<Vec3> samples, double damage,
                             double blockDamage, Hooks hooks, WaterEffects effects) {
        if (level == null || caster == null || samples == null || samples.isEmpty()) {
            return;
        }
        Hooks callbacks = hooks == null ? new Hooks() { } : hooks;
        WaterEffects vfx = effects == null ? WaterEffects.DEFAULT : effects;
        boolean entityFx = false;
        boolean blockFx = false;

        for (int i = 0; i < samples.size(); i++) {
            Vec3 sample = samples.get(i);
            if (sample == null) {
                continue;
            }
            Vec3 direction = direction(samples, i);
            AABB hitBox = AABB.ofSize(sample, HIT_QUERY_SIZE, HIT_QUERY_SIZE, HIT_QUERY_SIZE);
            List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, hitBox,
                    target -> target != caster && target.isAlive() && !target.isSpectator()
                            && callbacks.canHit(level, caster, target));
            if (!targets.isEmpty()) {
                writeDamageContract(caster, damage);
                RangeAttackProcedure.execute(level, sample.x, sample.y, sample.z, caster);
                if (!entityFx) {
                    vfx.entityImpact(level, targets.get(0).position().add(0.0D,
                            targets.get(0).getBbHeight() * 0.5D, 0.0D), direction);
                    entityFx = true;
                }
            }

            BlockPos pos = BlockPos.containing(sample);
            if (!level.isEmptyBlock(pos)) {
                int broken = TenShadowsBlockPolicy.breakSphere(level, caster, sample, BLOCK_RANGE,
                        32, (float)Math.max(0.0D, blockDamage));
                if (broken > 0 && !blockFx) {
                    vfx.blockImpact(level, sample, direction);
                    blockFx = true;
                }
            }
        }
    }

    private static void writeDamageContract(LivingEntity caster, double damage) {
        CompoundTag data = caster.getPersistentData();
        NpcMartialProfile.markCommittedSkillHit(data,
                (int)Math.round(data.getDouble("skill")), caster.tickCount);
        data.putDouble("Damage", Math.max(0.0D, damage));
        data.putDouble("Range", ATTACK_RANGE);
        data.putDouble("knockback", ATTACK_KNOCKBACK);
        data.putDouble("projectile_type", PROJECTILE_TYPE);
        data.putDouble("effect", 0.0D);
    }

    private static Vec3 direction(List<Vec3> samples, int index) {
        if (index + 1 < samples.size()) {
            Vec3 direction = samples.get(index + 1).subtract(samples.get(index));
            if (direction.lengthSqr() > 1.0E-8D) {
                return direction.normalize();
            }
        }
        if (index > 0) {
            Vec3 direction = samples.get(index).subtract(samples.get(index - 1));
            if (direction.lengthSqr() > 1.0E-8D) {
                return direction.normalize();
            }
        }
        return new Vec3(0.0D, 1.0D, 0.0D);
    }
}
