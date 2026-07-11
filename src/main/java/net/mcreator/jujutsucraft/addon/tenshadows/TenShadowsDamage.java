package net.mcreator.jujutsucraft.addon.tenshadows;

import java.util.LinkedHashMap;
import java.util.Map;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.LogicBetrayalProcedure;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Original JujutsuCraft summon and DamageFix arithmetic used by Ten Shadows variants. */
public final class TenShadowsDamage {
    private static final double DAMAGE_FIX_STEP = 0.333D;
    private static final double BASELINE_OWNER_ATTACK = 1.0D;
    private static final String[] RANGE_ATTACK_KEYS = {
            "Damage", "Range", "knockback", "swing", "attack", "ExtinctionBlock", "betrayal"
    };

    public enum SourceProfile {
        BLACK_DIVINE_DOG(1.0D, true, 3),
        GREAT_SERPENT(1.0D, true, 5),
        TOAD(1.0D, true, 2),
        MAX_ELEPHANT(1.0D, true, 7),
        PIERCING_OX(1.0D, true, 6),
        RABBIT_ESCAPE(2.0D, false, -1);

        private final double defaultAttackBase;
        private final boolean inheritsOwnerAttack;
        private final int aiStrengthAmplifier;

        SourceProfile(double defaultAttackBase, boolean inheritsOwnerAttack, int aiStrengthAmplifier) {
            this.defaultAttackBase = defaultAttackBase;
            this.inheritsOwnerAttack = inheritsOwnerAttack;
            this.aiStrengthAmplifier = aiStrengthAmplifier;
        }
    }

    private TenShadowsDamage() {
    }

    /** Exact tamed-summon base attribute formula from the original summon procedures. */
    public static double summonedAttackBase(double defaultAttackBase, double ownerAttackBase,
                                             int ownerStrengthAmplifier) {
        return defaultAttackBase + 0.5D * (ownerAttackBase + ownerStrengthAmplifier * 3.0D);
    }

    /** Effective vanilla melee attribute after the original shikigami AI applies Strength. */
    public static double effectiveMeleeAttack(double ownerAttackBase, int ownerStrengthAmplifier,
                                               SourceProfile profile) {
        if (profile == null) {
            return 0.0D;
        }
        double attackBase = sourceAttackBase(ownerAttackBase, ownerStrengthAmplifier, profile);
        if (profile.aiStrengthAmplifier >= 0) {
            attackBase += 3.0D * (profile.aiStrengthAmplifier + 1.0D);
        }
        return Math.max(0.0D, attackBase);
    }

    public static double effectiveMeleeAttack(LivingEntity owner, SourceProfile profile) {
        return effectiveMeleeAttack(ownerAttackBase(owner), ownerStrengthAmplifier(owner), profile);
    }

    public static double blackDogBarrageHit(LivingEntity owner, double damagePercent) {
        return effectiveMeleeAttack(owner, SourceProfile.BLACK_DIVINE_DOG)
                * Math.max(0.0D, damagePercent) / 100.0D;
    }

    /**
     * Applies one focused hit through JJC's real {@link RangeAttackProcedure} pipeline.
     *
     * <p>The supplied amount is the intended damage after {@code DamageFix}, but before the target-side
     * JJC multipliers. The helper compensates for the temporary source entity's own {@code DamageFix}
     * scale, then lets the original procedure perform faction/PvP checks, guard handling, curse damage,
     * defensive multipliers and hit effects. This is the correct bridge for addon constructs whose
     * visual entity is not the original shikigami class.</p>
     *
     * @return {@code true} when the original targeting contract accepted and consumed the contact;
     *         this remains true when guard, deflection or hurt immunity prevents an HP change
     */
    public static boolean applyFinalCurseHit(ServerLevel level, LivingEntity source, LivingEntity target,
                                             double finalDamage, double knockback, boolean attack) {
        if (level == null || source == null || target == null || source == target
                || !source.isAlive() || !target.isAlive() || finalDamage <= 0.0D) {
            return false;
        }
        boolean originalAttack = LogicAttackProcedure.execute(level, source, target);
        boolean originalBetrayal = LogicBetrayalProcedure.execute(level, source, target);
        LivingEntity tacticalOwner = TenShadowsData.ownerOf(source);
        boolean directAllowed = tacticalOwner != null && TenShadowsData.canDamage(tacticalOwner, target);
        boolean consumed = originalAttack || originalBetrayal || directAllowed;
        if (!consumed) {
            return false;
        }
        CompoundTag data = source.getPersistentData();
        Map<String, Tag> saved = saveKeys(data, RANGE_ATTACK_KEYS);
        try {
            double scale = liveDamageFixScale(source, attack);
            data.putDouble("Damage", compensatedRangeAttackBase(finalDamage, scale));
            // The point is inside the target AABB, so a compact range isolates this focused hit.
            data.putDouble("Range", Math.max(0.5D, Math.min(1.5D, target.getBbWidth())));
            data.putDouble("knockback", Math.max(0.0D, knockback));
            data.putBoolean("swing", false);
            data.putBoolean("attack", attack);
            data.putBoolean("ExtinctionBlock", false);
            // JJC's own targeting relation overrides faction peace when a mob is actively attacking
            // the owner or one of their summons. Let RangeAttack consume that same hostile contact.
            if (!originalAttack && !originalBetrayal && directAllowed) {
                data.putBoolean("betrayal", true);
            }
            RangeAttackProcedure.execute(level, target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                    target.getZ(), source);
        } finally {
            restoreKeys(data, saved, RANGE_ATTACK_KEYS);
        }
        // Guard, deflection and vanilla hurt immunity may absorb the damage, but the contact was consumed.
        return true;
    }

    static double compensatedRangeAttackBase(double finalDamage, double liveScale) {
        if (!Double.isFinite(finalDamage) || finalDamage <= 0.0D) {
            return 0.0D;
        }
        return finalDamage / Math.max(1.0E-6D, liveScale);
    }

    /** Applies the full original summon {@code DamageFix} scale to a procedure's configured base damage. */
    public static double procedureDamage(LivingEntity owner, SourceProfile profile,
                                         double configuredBaseDamage) {
        return procedureDamage(configuredBaseDamage, ownerAttackBase(owner),
                ownerStrengthAmplifier(owner), profile);
    }

    public static double procedureDamage(double configuredBaseDamage, double ownerAttackBase,
                                         int ownerStrengthAmplifier, SourceProfile profile) {
        if (profile == null || configuredBaseDamage <= 0.0D) {
            return 0.0D;
        }
        return Math.max(0.0D, configuredBaseDamage
                * profileDamageFixScale(ownerAttackBase, ownerStrengthAmplifier, profile));
    }

    /** Exact DamageFix multiplier, including its intentional 0.333 constants. */
    public static double damageFixScale(double attackDamageBase,
                                        boolean hasStrength, int strengthAmplifier,
                                        boolean hasWeakness, int weaknessAmplifier,
                                        boolean hasZone, int zoneAmplifier,
                                        boolean attack, double passivePowerFix) {
        double strengthLevel = attackDamageBase * DAMAGE_FIX_STEP;
        if (hasStrength) {
            strengthLevel += 1.0D + strengthAmplifier;
        }
        if (hasWeakness) {
            strengthLevel -= 1.0D + weaknessAmplifier;
        }
        double scale = 1.0D + strengthLevel * DAMAGE_FIX_STEP;
        if (hasZone) {
            scale *= 1.2D + 0.1D * zoneAmplifier;
        }
        if (attack) {
            scale *= 1.0D + passivePowerFix;
        }
        return scale;
    }

    static double liveDamageFixScale(LivingEntity source, boolean attack) {
        AttributeInstance damage = source.getAttribute(Attributes.ATTACK_DAMAGE);
        double attackBase = damage == null ? 0.0D : damage.getBaseValue();
        MobEffectInstance strength = source.getEffect(MobEffects.DAMAGE_BOOST);
        MobEffectInstance weakness = source.getEffect(MobEffects.WEAKNESS);
        MobEffectInstance zone = source.getEffect(JujutsucraftModMobEffects.ZONE.get());
        return damageFixScale(attackBase,
                strength != null, strength == null ? 0 : strength.getAmplifier(),
                weakness != null, weakness == null ? 0 : weakness.getAmplifier(),
                zone != null, zone == null ? 0 : zone.getAmplifier(),
                attack, attack ? source.getPersistentData().getDouble("PASSIVE_POWERFIX") : 0.0D);
    }

    static double profileDamageFixScale(double ownerAttackBase, int ownerStrengthAmplifier,
                                        SourceProfile profile) {
        double sourceAttack = sourceAttackBase(ownerAttackBase, ownerStrengthAmplifier, profile);
        return damageFixScale(sourceAttack, profile.aiStrengthAmplifier >= 0,
                Math.max(0, profile.aiStrengthAmplifier), false, 0, false, 0, true, 0.0D);
    }

    private static double sourceAttackBase(double ownerAttackBase, int ownerStrengthAmplifier,
                                           SourceProfile profile) {
        if (!profile.inheritsOwnerAttack) {
            return profile.defaultAttackBase;
        }
        return summonedAttackBase(profile.defaultAttackBase, ownerAttackBase, ownerStrengthAmplifier);
    }

    private static double ownerAttackBase(LivingEntity owner) {
        if (owner == null) {
            return BASELINE_OWNER_ATTACK;
        }
        AttributeInstance attack = owner.getAttribute(Attributes.ATTACK_DAMAGE);
        return attack == null ? 0.0D : attack.getBaseValue();
    }

    private static int ownerStrengthAmplifier(LivingEntity owner) {
        if (owner == null) {
            return 0;
        }
        MobEffectInstance strength = owner.getEffect(MobEffects.DAMAGE_BOOST);
        return strength == null ? 0 : strength.getAmplifier();
    }

    private static Map<String, Tag> saveKeys(CompoundTag data, String[] keys) {
        Map<String, Tag> saved = new LinkedHashMap<>();
        for (String key : keys) {
            Tag value = data.get(key);
            saved.put(key, value == null ? null : value.copy());
        }
        return saved;
    }

    private static void restoreKeys(CompoundTag data, Map<String, Tag> saved, String[] keys) {
        for (String key : keys) {
            Tag value = saved.get(key);
            if (value == null) {
                data.remove(key);
            } else {
                data.put(key, value);
            }
        }
    }
}
