package net.mcreator.jujutsucraft.addon.tenshadows;

import java.util.Comparator;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.mcreator.jujutsucraft.init.JujutsucraftModAttributes;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.LogicBetrayalProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

public final class TenShadowsData {
    public static final String KEY_VARIANT = "jjkbrp_ts_variant";
    public static final String KEY_INPUT_TICK = "jjkbrp_ts_input_tick";
    public static final String KEY_INPUT_CROUCH_EDGE_TICK = "jjkbrp_ts_input_crouch_edge_tick";
    public static final String KEY_SHIFT_CAST_TICK = "jjkbrp_ts_shift_cast_tick";
    public static final String KEY_INPUT_CROUCH = "jjkbrp_ts_input_crouch";
    public static final String KEY_INPUT_JUMP = "jjkbrp_ts_input_jump";
    public static final String KEY_INPUT_SPRINT = "jjkbrp_ts_input_sprint";
    public static final String KEY_INPUT_ATTACK = "jjkbrp_ts_input_attack";
    public static final String KEY_INPUT_ATTACK_EDGE_TICK = "jjkbrp_ts_input_attack_edge_tick";
    public static final String KEY_INPUT_ATTACK_START_TICK = "jjkbrp_ts_input_attack_start_tick";
    public static final String KEY_INPUT_FORWARD = "jjkbrp_ts_input_forward";
    public static final String KEY_INPUT_STRAFE = "jjkbrp_ts_input_strafe";
    public static final TagKey<net.minecraft.world.entity.EntityType<?>> TEN_SHADOWS_TAG = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft", "ten_shadows_technique"));

    private TenShadowsData() {
    }

    public static boolean isOwnedBy(@Nullable Entity candidate, @Nullable LivingEntity owner) {
        if (candidate == null || owner == null) {
            return false;
        }
        if (candidate instanceof TenShadowsConstructEntity construct) {
            return construct.ownerId().filter(owner.getUUID()::equals).isPresent();
        }
        String ownerUuid = candidate.getPersistentData().getString("OWNER_UUID");
        return owner.getUUID().toString().equals(ownerUuid);
    }

    @Nullable
    public static LivingEntity ownerOf(@Nullable Entity summon) {
        if (summon == null || !(summon.level() instanceof ServerLevel level)) {
            return null;
        }
        if (summon instanceof TenShadowsConstructEntity construct) {
            return construct.owner();
        }
        UUID ownerId = uuid(summon.getPersistentData(), "OWNER_UUID");
        Entity owner = ownerId == null ? null : level.getEntity(ownerId);
        return owner instanceof LivingEntity living ? living : null;
    }

    public static boolean isBaseSummon(Entity entity) {
        return entity != null && entity.getType().is(TEN_SHADOWS_TAG)
                && !entity.getPersistentData().getBoolean(KEY_VARIANT);
    }

    public static void markOwned(Entity summon, LivingEntity owner, int techniqueSlot) {
        CompoundTag child = summon.getPersistentData();
        CompoundTag parent = owner.getPersistentData();
        child.putString("OWNER_UUID", owner.getUUID().toString());
        child.putDouble("friend_num", parent.getDouble("friend_num"));
        child.putDouble("friend_num2", parent.getDouble("friend_num2"));
        child.putDouble("friend_num_worker", parent.getDouble("friend_num_worker"));
        child.putBoolean("Ambush", true);
        child.putBoolean("Player", parent.getBoolean("Player"));
        child.putBoolean("JujutsuSorcerer", parent.getBoolean("JujutsuSorcerer"));
        child.putBoolean("CurseUser", parent.getBoolean("CurseUser"));
        child.putDouble("BaseCursePower", Math.max(1.0D, parent.getDouble("cnt10")));
        child.putDouble("TenShadowsTechniqueN", -1.0D);
        child.putInt("jjkbrp_ts_slot", techniqueSlot);
        child.putBoolean(KEY_VARIANT, true);
    }

    public static boolean isHostile(LivingEntity owner, Entity candidate) {
        if (!(candidate instanceof LivingEntity living) || !living.isAlive() || candidate == owner
                || isOwnedBy(candidate, owner) || owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)
                || TenShadowsTargeting.protectedAlly(owner) == living) {
            return false;
        }
        // Base JJC's SetTarget evaluates LogicAttack from the NPC toward its prospective target.
        // Resolve shared friend identities first because LogicAttack also applies that final override.
        if (TenShadowsFaction.sharesFriendIdentity(owner.getPersistentData(), living.getPersistentData())) {
            return false;
        }
        if (isActivelyAttackingOwnerOrSummon(owner, living)
                || LogicBetrayalProcedure.execute(owner.level(), living, owner)) {
            return true;
        }
        if (owner instanceof Player && living instanceof Player) {
            return LogicAttackProcedure.execute(owner.level(), living, owner);
        }
        CompoundTag ownerData = owner.getPersistentData();
        CompoundTag candidateData = living.getPersistentData();
        if (TenShadowsFaction.opposingCombatFactions(ownerData, candidateData)) {
            return true;
        }
        if (TenShadowsFaction.sameCombatFaction(ownerData, candidateData)) {
            return false;
        }
        if (living instanceof NeutralMob neutral) {
            if (owner instanceof Player player && neutral.isAngryAt(player)) {
                return true;
            }
            // Neutral mobs that inherit Monster/Enemy are not hostile until their own AI targets the owner.
            return false;
        }
        ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
        if ("jujutsucraft".equals(typeId.getNamespace())) {
            // JJC NPC classes commonly extend Monster even when neutral; without initialized faction
            // NBT, only an actual target/anger state above is authoritative.
            return false;
        }
        return living instanceof Enemy;
    }

    /** Direct variant hits may damage neutral entities, but never ownership/faction/team allies. */
    public static boolean canDamage(LivingEntity owner, Entity candidate) {
        if (!(candidate instanceof LivingEntity living) || !living.isAlive() || candidate == owner
                || isOwnedBy(candidate, owner) || owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)
                || TenShadowsTargeting.protectedAlly(owner) == living
                || TenShadowsFaction.sharesFriendIdentity(owner.getPersistentData(), living.getPersistentData())) {
            return false;
        }
        if (owner instanceof Player && living instanceof Player) {
            return LogicAttackProcedure.execute(owner.level(), owner, living)
                    || LogicBetrayalProcedure.execute(owner.level(), owner, living);
        }
        if (isActivelyAttackingOwnerOrSummon(owner, living)) {
            return true;
        }
        return !TenShadowsFaction.sameCombatFaction(owner.getPersistentData(), living.getPersistentData());
    }

    private static boolean isActivelyAttackingOwnerOrSummon(LivingEntity owner, LivingEntity candidate) {
        if (owner.getLastHurtByMob() == candidate) {
            return true;
        }
        if (candidate instanceof Mob mob) {
            LivingEntity target = mob.getTarget();
            if (target == owner || isOwnedBy(target, owner)) {
                return true;
            }
        }
        LivingEntity lastVictim = candidate.getLastHurtMob();
        return lastVictim == owner || isOwnedBy(lastVictim, owner);
    }

    public static boolean isAllyCandidate(LivingEntity owner, Entity candidate) {
        if (!(candidate instanceof LivingEntity living) || !living.isAlive() || candidate == owner
                || isOwnedBy(candidate, owner) || isHostile(owner, candidate)) {
            return false;
        }
        if (living instanceof Player) {
            if (!(owner instanceof Player)) {
                return false;
            }
            double ownerProfession = owner.getAttributeValue(JujutsucraftModAttributes.PROFESSION.get());
            double otherProfession = living.getAttributeValue(JujutsucraftModAttributes.PROFESSION.get());
            return Double.compare(ownerProfession, otherProfession) == 0;
        }
        return true;
    }

    @Nullable
    public static LivingEntity nearestHostile(ServerLevel level, LivingEntity owner, Vec3 point, double radius) {
        AABB box = AABB.ofSize(point, radius * 2.0D, radius * 2.0D, radius * 2.0D);
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> isHostile(owner, e)).stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(point))).orElse(null);
    }

    public static double attackDamage(LivingEntity entity, double fallback) {
        return entity.getAttribute(Attributes.ATTACK_DAMAGE) == null
                ? fallback : Math.max(0.0D, entity.getAttributeValue(Attributes.ATTACK_DAMAGE));
    }

    public static int breakBlocks(ServerLevel level, Entity source, AABB box, int budget, float maxHardness) {
        return TenShadowsBlockPolicy.breakBox(level, source, box, budget, maxHardness);
    }

    public static Vec3 horizontalLook(LivingEntity entity) {
        Vec3 look = entity.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        if (flat.lengthSqr() < 1.0E-6D) {
            double yaw = Math.toRadians(entity.getYRot());
            flat = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        return flat.normalize();
    }

    /** Steep pitch plus a short block ray ensures the player is actually looking at their feet. */
    public static boolean isLookingAtFeet(LivingEntity entity, int minimumPitch) {
        if (entity == null || entity.getXRot() < minimumPitch) {
            return false;
        }
        Vec3 eye = entity.getEyePosition();
        Vec3 end = eye.add(entity.getLookAngle().normalize().scale(4.0D));
        BlockHitResult hit = entity.level().clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        Vec3 location = hit.getLocation();
        double dx = location.x - entity.getX();
        double dz = location.z - entity.getZ();
        return dx * dx + dz * dz <= 2.25D * 2.25D && location.y <= entity.getY() + 0.75D;
    }

    @Nullable
    public static UUID uuid(CompoundTag tag, String key) {
        if (tag.hasUUID(key)) {
            return tag.getUUID(key);
        }
        String value = tag.getString(key);
        try {
            return value.isEmpty() ? null : UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
