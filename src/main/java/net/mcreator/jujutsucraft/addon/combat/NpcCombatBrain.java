package net.mcreator.jujutsucraft.addon.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.AddonGlowManager;
import net.mcreator.jujutsucraft.addon.combat.ai.AiActionType;
import net.mcreator.jujutsucraft.addon.combat.ai.AiContext;
import net.mcreator.jujutsucraft.addon.combat.ai.AiDecision;
import net.mcreator.jujutsucraft.addon.combat.ai.NpcTechniqueCatalog;
import net.mcreator.jujutsucraft.addon.combat.ai.NpcUtilityBrain;
import net.mcreator.jujutsucraft.addon.limb.LimbCapabilityProvider;
import net.mcreator.jujutsucraft.addon.piercingblood.BloodShardEntity;
import net.mcreator.jujutsucraft.addon.util.DomainAddonUtils;
import net.mcreator.jujutsucraft.addon.yuta.RikaCursedToolStorage;
import net.mcreator.jujutsucraft.addon.yuta.RikaStorageVisualPacket;
import net.mcreator.jujutsucraft.entity.OkkotsuYutaCullingGameEntity;
import net.mcreator.jujutsucraft.entity.OkkotsuYutaEntity;
import net.mcreator.jujutsucraft.entity.Rika2Entity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.GetEntityFromUUIDProcedure;
import net.mcreator.jujutsucraft.procedures.KeyReverseCursedTechniqueOnKeyPressedProcedure;
import net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.LogicStartProcedure;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.mcreator.jujutsucraft.procedures.StartGuardProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueRika1Procedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import software.bernie.geckolib.animatable.GeoEntity;

/**
 * Addon-side adapter brain for JJC NPC combat.
 *
 * <p>The original mod scatters AI decisions across many generated procedures. This class does not
 * replace them; it supplies player-like inputs around the existing dispatcher: guard starts, dodge
 * i-frames, martial grab/beatdown intent, and held-key technique casts for addon skills.</p>
 */
public final class NpcCombatBrain {
    private static final TagKey<net.minecraft.world.entity.EntityType<?>> RANGED_AMMO =
            TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("forge:ranged_ammo"));
    private static final TagKey<net.minecraft.world.entity.EntityType<?>> CANT_COMBAT =
            TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("forge:cant_combat"));
    private static final TagKey<net.minecraft.world.entity.EntityType<?>> NO_GUARD =
            TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft:no_guard"));
    private static final TagKey<net.minecraft.world.entity.EntityType<?>> CAN_USE_SIMPLE_DOMAIN =
            TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft:can_use_simple_domain"));
    private static final TagKey<net.minecraft.world.entity.EntityType<?>> CAN_USE_FALLING_BLOSSOM =
            TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft:can_use_falling_blossom_emotion"));
    private static final TagKey<net.minecraft.world.entity.EntityType<?>> CAN_USE_RCT =
            TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft:can_use_reverse_cursed_technique"));
    private static final TagKey<net.minecraft.world.entity.EntityType<?>> CAN_USE_RCT_OUTPUT =
            TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft:can_use_reverse_cursed_technique_output"));

    private static final String KEY_NEXT_DECISION_TICK = "jjkbrp_npc_brain_next_tick";
    private static final String KEY_MARTIAL_SNEAK_UNTIL = "jjkbrp_npc_martial_sneak_until";
    private static final String KEY_GUARD_NEXT_TICK = "jjkbrp_npc_guard_next_tick";
    private static final String KEY_NEXT_PB_TICK = "jjkbrp_npc_pb_next_tick";
    private static final String KEY_NEXT_GOJO_TICK = "jjkbrp_npc_gojo_next_tick";
    private static final String KEY_TECH_ACTIVE = "jjkbrp_npc_tech_active";
    private static final String KEY_TECH_KIND = "jjkbrp_npc_tech_kind";
    private static final String KEY_TECH_SKILL = "jjkbrp_npc_tech_skill";
    private static final String KEY_TECH_RELEASE_TICK = "jjkbrp_npc_tech_release_tick";
    private static final String KEY_TECH_END_TICK = "jjkbrp_npc_tech_end_tick";
    private static final String KEY_TECH_CROUCH = "jjkbrp_npc_tech_crouch";
    private static final String KEY_TECH_CROUCH_UNTIL = "jjkbrp_npc_tech_crouch_until";
    private static final String KEY_TECH_OWNS_SNEAK = "jjkbrp_npc_tech_owns_sneak";
    private static final String KEY_TECH_OWNS_CURSED_EFFECT = "jjkbrp_npc_tech_owns_cursed_effect";
    private static final String KEY_TECH_MIN_CNT6 = "jjkbrp_npc_tech_min_cnt6";
    private static final String KEY_TECH_FIRED = "jjkbrp_npc_tech_fired";
    private static final String KEY_FORCED_HOSTILE_UNTIL = "jjkbrp_npc_forced_hostile_until";
    private static final String KEY_FORCED_HOSTILE_X = "jjkbrp_npc_forced_hostile_x";
    private static final String KEY_FORCED_HOSTILE_Y = "jjkbrp_npc_forced_hostile_y";
    private static final String KEY_FORCED_HOSTILE_Z = "jjkbrp_npc_forced_hostile_z";
    private static final String KEY_FORCED_HOSTILE_RADIUS = "jjkbrp_npc_forced_hostile_radius";
    private static final String KEY_FORCED_HOSTILE_TARGET_UUID = "jjkbrp_npc_forced_hostile_target_uuid";
    private static final String KEY_DEFENSE_DUMMY_UNTIL = "jjkbrp_npc_defense_dummy_until";
    private static final String KEY_NEXT_FOOTWORK_TICK = "jjkbrp_npc_footwork_next_tick";
    private static final String KEY_NEXT_PROJECTILE_SCAN_TICK = "jjkbrp_npc_projectile_scan_next_tick";
    private static final String KEY_NEXT_FAST_DEFENSE_TICK = "jjkbrp_npc_fast_defense_next_tick";
    private static final String KEY_NEXT_DOMAIN_DEFENSE_TICK = "jjkbrp_npc_domain_defense_next_tick";
    private static final String KEY_NEXT_TARGET_SCAN_TICK = "jjkbrp_npc_target_scan_next_tick";
    private static final String KEY_NEXT_ALLY_ASSIST_TICK = "jjkbrp_npc_ally_assist_next_tick";
    private static final String KEY_NEXT_EMERGENCY_RCT_TICK = "jjkbrp_npc_emergency_rct_next_tick";
    private static final String KEY_NEXT_OUTPUT_RCT_TICK = "jjkbrp_npc_output_rct_next_tick";
    private static final String KEY_NPC_DEFENSE_COOLDOWN_UNTIL = "jjkbrp_npc_defense_cooldown_until";
    private static final String KEY_NPC_DODGE_COOLDOWN_UNTIL = "jjkbrp_npc_dodge_cooldown_until";
    private static final String KEY_NEXT_MARTIAL_TICK = "jjkbrp_npc_martial_next_tick";
    private static final String KEY_NEXT_LIGHT_CHAIN_TICK = "jjkbrp_npc_light_chain_next_tick";
    private static final String KEY_NEXT_GOJO_TELEPORT_TICK = "jjkbrp_npc_gojo_tp_next_tick";
    private static final String KEY_STRAFE_SIGN = "jjkbrp_npc_strafe_sign";
    private static final String KEY_LAST_POS_X = "jjkbrp_npc_last_pos_x";
    private static final String KEY_LAST_POS_Z = "jjkbrp_npc_last_pos_z";
    private static final String KEY_STUCK_TICKS = "jjkbrp_npc_stuck_ticks";
    private static final String KEY_COMMIT_ACTION = "jjkbrp_npc_commit_action";
    private static final String KEY_COMMIT_UNTIL = "jjkbrp_npc_commit_until";
    private static final String KEY_NEXT_GENERIC_TECH_TICK = "jjkbrp_npc_generic_tech_next_tick";
    private static final String KEY_NEXT_CT_TICK = "jjkbrp_npc_ct_next_tick";
    private static final String KEY_GOJO_NUKE_STAGE = "jjkbrp_npc_gojo_nuke_stage";
    private static final String KEY_GOJO_NUKE_NEXT_TICK = "jjkbrp_npc_gojo_nuke_next_tick";
    private static final String KEY_GOJO_NUKE_EXPIRE_TICK = "jjkbrp_npc_gojo_nuke_expire_tick";
    private static final String KEY_NEXT_YUTA_ANTI_DEFENSE_TICK = "jjkbrp_npc_yuta_anti_defense_next_tick";
    private static final String KEY_YUTA_ANTI_DEFENSE_ACTIVE = "jjkbrp_npc_yuta_anti_defense_active";
    private static final String KEY_YUTA_ANTI_DEFENSE_TOOL_ID = "jjkbrp_npc_yuta_anti_defense_tool_id";
    private static final String KEY_YUTA_ANTI_DEFENSE_PENDING_TOOL_ID = "jjkbrp_npc_yuta_anti_defense_pending_tool_id";
    private static final String KEY_YUTA_ANTI_DEFENSE_STAGE = "jjkbrp_npc_yuta_anti_defense_stage";
    private static final String KEY_YUTA_ANTI_DEFENSE_STAGE_TICK = "jjkbrp_npc_yuta_anti_defense_stage_tick";
    private static final String KEY_YUTA_ANTI_DEFENSE_PAGE_START = "jjkbrp_npc_yuta_anti_defense_page_start";
    private static final String KEY_YUTA_ANTI_DEFENSE_TOOL_SLOT = "jjkbrp_npc_yuta_anti_defense_tool_slot";
    private static final String KEY_YUTA_ANTI_DEFENSE_TARGET_UUID = "jjkbrp_npc_yuta_anti_defense_target_uuid";
    private static final String KEY_YUTA_ANTI_DEFENSE_RIKA_X = "jjkbrp_npc_yuta_anti_defense_rika_x";
    private static final String KEY_YUTA_ANTI_DEFENSE_RIKA_Y = "jjkbrp_npc_yuta_anti_defense_rika_y";
    private static final String KEY_YUTA_ANTI_DEFENSE_RIKA_Z = "jjkbrp_npc_yuta_anti_defense_rika_z";

    private static final int KIND_PIERCING_BLOOD = 1;
    private static final int KIND_GOJO = 2;
    private static final int KIND_YUTA = 3;
    private static final int SKILL_PIERCING_BLOOD = 1007;
    private static final int SKILL_GOJO_BLUE = 206;
    private static final int SKILL_GOJO_RED = 207;
    private static final int SKILL_GOJO_BLUE_PUNCH = 208;
    private static final int SKILL_GOJO_PURPLE = 215;
    private static final int SKILL_GOJO_DOMAIN = 220;
    private static final int SKILL_YUTA_RIKA = 510;

    private static final int MIN_TECH_COOLDOWN_TICKS = 45;
    private static final int DEFAULT_DECISION_INTERVAL = 4;
    private static final int NPC_DODGE_IFRAME_SANITY_TICKS = 40;
    private static final double CLOSE_RANGE = 4.25D;
    private static final double IDEAL_MELEE_RANGE = 2.35D;
    private static final double SKILL_MIN_RANGE = 5.0D;
    private static final double SKILL_MAX_RANGE = 42.0D;
    private static final double PROJECTILE_SCAN_RANGE = 18.0D;
    private static final int NPC_DECISION_CAP_PERCENT = 95;
    private static final int NPC_DEFENSE_CAP_PERCENT = 95;
    private static final int NPC_GRAB_RECHECK_MIN_TICKS = 115;
    private static final int NPC_BEATDOWN_RECHECK_MIN_TICKS = 150;
    private static final String TOOL_ID_INVERTED_SPEAR = "jujutsucraft:inverted_spear_of_heaven";
    private static final String TOOL_ID_BLACK_ROPE = "jujutsucraft:black_rope";
    private static final int YUTA_ANTI_STAGE_OPEN = 1;
    private static final int YUTA_ANTI_STAGE_PAGE = 2;
    private static final int YUTA_ANTI_STAGE_SELECT = 3;
    private static final int YUTA_ANTI_STAGE_RETRIEVE = 4;
    private static final int YUTA_ANTI_STAGE_CLOSE = 5;
    private static final int YUTA_ANTI_STAGE_EQUIP = 6;
    private static final int YUTA_ANTI_STORAGE_VISIBLE_TOOLS = 3;
    private static final double YUTA_ANTI_STORAGE_RIKA_DISTANCE = 2.05D;

    private NpcCombatBrain() {
    }

    public static void tickLevel(ServerLevel level, long tick) {
        if (level == null || !AddonGameRules.enabled(level, AddonGameRules.NPC_COMBAT_BRAIN_ENABLED)) {
            return;
        }
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof LivingEntity npc) || npc instanceof Player) {
                continue;
            }
            if (!isEligibleNpc(npc)) {
                continue;
            }
            tickNpc(level, npc, tick);
        }
    }

    public static int forceHostility(ServerLevel level, Vec3 center, double radius, int durationTicks) {
        if (level == null || center == null || radius <= 0.0D || durationTicks <= 0) {
            return 0;
        }
        double safeRadius = Math.min(256.0D, Math.max(1.0D, radius));
        long until = level.getGameTime() + Math.max(1, durationTicks);
        List<LivingEntity> npcs = eligibleNpcsInRadius(level, center, safeRadius);
        for (LivingEntity npc : npcs) {
            CompoundTag data = npc.getPersistentData();
            data.putLong(KEY_FORCED_HOSTILE_UNTIL, until);
            data.putDouble(KEY_FORCED_HOSTILE_X, center.x);
            data.putDouble(KEY_FORCED_HOSTILE_Y, center.y);
            data.putDouble(KEY_FORCED_HOSTILE_Z, center.z);
            data.putDouble(KEY_FORCED_HOSTILE_RADIUS, safeRadius);
        }
        for (LivingEntity npc : npcs) {
            applyForcedHostility(level, npc, npc.getPersistentData(), level.getGameTime());
        }
        return npcs.size();
    }

    public static int clearForcedHostility(ServerLevel level, Vec3 center, double radius) {
        if (level == null || center == null || radius <= 0.0D) {
            return 0;
        }
        int cleared = 0;
        for (LivingEntity npc : eligibleNpcsInRadius(level, center, Math.min(256.0D, Math.max(1.0D, radius)))) {
            CompoundTag data = npc.getPersistentData();
            if (data.contains(KEY_FORCED_HOSTILE_UNTIL)) {
                clearForcedHostility(npc, data);
                cleared++;
            }
        }
        return cleared;
    }

    public static void markDefenseDummy(LivingEntity npc, int durationTicks) {
        if (npc == null || durationTicks <= 0) {
            return;
        }
        CompoundTag data = npc.getPersistentData();
        data.putLong(KEY_DEFENSE_DUMMY_UNTIL, npc.level().getGameTime() + Math.max(1, durationTicks));
        clearForcedHostility(npc, data);
        data.putDouble("cnt_target", 0.0D);
        data.putDouble("skill", 0.0D);
        data.putBoolean("PRESS_Z", false);
        npc.setShiftKeyDown(false);
        ensureMartialProfile(npc);
        if (npc instanceof Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
    }

    public static int clearDefenseDummies(ServerLevel level, Vec3 center, double radius) {
        if (level == null || center == null || radius <= 0.0D) {
            return 0;
        }
        int cleared = 0;
        for (LivingEntity npc : eligibleNpcsInRadius(level, center, Math.min(256.0D, Math.max(1.0D, radius)))) {
            CompoundTag data = npc.getPersistentData();
            if (data.contains(KEY_DEFENSE_DUMMY_UNTIL)) {
                data.remove(KEY_DEFENSE_DUMMY_UNTIL);
                if (npc instanceof Mob mob) {
                    mob.setTarget(null);
                }
                cleared++;
            }
        }
        return cleared;
    }

    public static List<String> inspectNearby(ServerLevel level, Vec3 center, double radius) {
        ArrayList<String> lines = new ArrayList<>();
        if (level == null || center == null || radius <= 0.0D) {
            lines.add("NPC inspect: invalid level/position/radius.");
            return lines;
        }
        double safeRadius = Math.min(256.0D, Math.max(1.0D, radius));
        List<LivingEntity> npcs = eligibleNpcsInRadius(level, center, safeRadius);
        if (npcs.isEmpty()) {
            lines.add("NPC inspect: no eligible JJC NPCs within " + fmt(safeRadius) + " blocks.");
            return lines;
        }
        lines.add("NPC inspect: " + npcs.size() + " eligible NPC(s) within " + fmt(safeRadius) + " blocks.");
        int shown = 0;
        for (LivingEntity npc : npcs) {
            if (shown >= 8) {
                lines.add("... " + (npcs.size() - shown) + " more NPC(s) not shown.");
                break;
            }
            appendNpcInspection(level, npc, lines, shown + 1);
            shown++;
        }
        return lines;
    }

    public static boolean isForcedHostileAttack(LevelAccessor world, Entity attacker, Entity target) {
        if (world == null || attacker == null || target == null || attacker == target) {
            return false;
        }
        if (!AddonGameRules.enabled(world, AddonGameRules.NPC_FORCED_HOSTILE_DAMAGE_BYPASS_ENABLED)) {
            return false;
        }
        Entity attackerOwner = forcedHostileOwner(world, attacker);
        Entity targetOwner = forcedHostileOwner(world, target);
        if (!(attackerOwner instanceof LivingEntity attackerLiving)
                || !(targetOwner instanceof LivingEntity targetLiving)
                || attackerLiving == targetLiving
                || attackerLiving.level() != targetLiving.level()) {
            return false;
        }
        long tick = attackerLiving.level().getGameTime();
        if (!isForcedHostilityActive(attackerLiving.getPersistentData(), tick)
                || !isForcedHostilityActive(targetLiving.getPersistentData(), tick)) {
            return false;
        }
        boolean attackerTargetsVictim = attackerLiving instanceof Mob mob
                && mob.getTarget() == targetLiving
                && attackerLiving.getPersistentData().getDouble("cnt_target") > 6.0D;
        boolean victimTargetsAttacker = targetLiving instanceof Mob mob
                && mob.getTarget() == attackerLiving
                && targetLiving.getPersistentData().getDouble("cnt_target") > 6.0D;
        return attackerTargetsVictim || victimTargetsAttacker;
    }

    public static boolean shouldPreserveForcedHostileTarget(Entity entity) {
        if (!(entity instanceof Mob mob)) {
            return false;
        }
        LivingEntity target = mob.getTarget();
        if (target == null || target == entity || !target.isAlive() || target.level() != entity.level()) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        long tick = entity.level().getGameTime();
        if (!NpcMartialProfile.shouldPreserveForcedHostileTarget(data.getDouble("skill"),
                data.getDouble("cnt_target"),
                isForcedHostilityActive(data, tick),
                isForcedHostilityActive(target.getPersistentData(), tick))) {
            return false;
        }
        return isForcedHostileAttack(entity.level(), entity, target);
    }

    private static void tickNpc(ServerLevel level, LivingEntity npc, long tick) {
        CompoundTag data = npc.getPersistentData();
        sanitizeNpcDodgeIframe(npc);
        ComboHandler.clearStaleMartialLock(npc);
        if (isMartialSuppressed(data)) {
            return;
        }
        ensureMartialProfile(npc);
        clearExpiredInputs(npc, data, tick);
        if (data.getInt(KEY_YUTA_ANTI_DEFENSE_STAGE) > 0) {
            LivingEntity stagingTarget = resolveYutaAntiDefenseTarget(level, npc, data);
            tickYutaAntiDefenseStaging(level, npc, stagingTarget, data, tick);
            return;
        }
        maintainYutaPermanentAntiDefenseTool(level, npc, data);
        if (isDefenseDummyActive(data, tick)) {
            clearForcedHostility(npc, data);
        } else {
            applyForcedHostility(level, npc, data, tick);
        }

        if (AddonGameRules.enabled(level, AddonGameRules.NPC_MARTIAL_COMBO_ENABLED)) {
            ComboHandler.tickCombo(level, npc);
        }
        if (ComboHandler.isMartialActionLocked(npc) || isBusyMartialState(data)) {
            cancelTechniqueForMartial(npc, data);
            return;
        }
        if (tickDefenseDummy(level, npc, data, tick)) {
            return;
        }

        LivingEntity target = currentTarget(npc);
        tickHeldTechnique(level, npc, data, target, tick);
        if (data.getBoolean(KEY_TECH_ACTIVE)) {
            return;
        }

        target = refreshReactiveTarget(level, npc, target, data, tick);
        target = refreshPriorityTarget(level, npc, target, data, tick);
        target = refreshAllyAssistTarget(level, npc, target, data, tick);

        if (target != null && target.isAlive() && tryNpcDomainDefense(level, npc, target, data, tick)) {
            return;
        }

        if (reactToIncomingProjectile(level, npc, data, tick, target)) {
            return;
        }

        if (tryNpcSupportOutputRct(level, npc, target, data, tick)) {
            return;
        }

        if (target == null || !target.isAlive()) {
            return;
        }
        double distance = npc.distanceTo(target);
        faceTarget(npc, target);
        refreshOriginalAiTargetState(npc, target, data);
        maintainCombatFootwork(level, npc, target, data, tick, distance);

        if (tickGojoNukeSequence(level, npc, target, data, tick, distance)) {
            return;
        }
        if (tryYutaAntiDefenseTool(level, npc, target, data, tick, distance)) {
            return;
        }

        // Fast defensive reflex: runs every tick (independent of the coarse decision cadence) so the
        // NPC can dodge/guard an incoming melee swing the instant it is thrown, instead of waiting up
        // to a full decision interval and eating the hit. Only fires on a genuine close-range threat.
        if (AddonGameRules.enabled(level, AddonGameRules.NPC_UTILITY_BRAIN_ENABLED)
                && tickFastMeleeDefense(level, npc, target, data, tick, distance)) {
            return;
        }

        if (tryNpcEmergencyRct(level, npc, target, data, tick, distance)) {
            return;
        }

        int interval = AddonGameRules.positiveInt(level, AddonGameRules.NPC_COMBAT_BRAIN_INTERVAL_TICKS,
                DEFAULT_DECISION_INTERVAL);
        if (tick < data.getLong(KEY_NEXT_DECISION_TICK)) {
            return;
        }
        data.putLong(KEY_NEXT_DECISION_TICK, tick + Math.max(1, interval));

        if (AddonGameRules.enabled(level, AddonGameRules.NPC_UTILITY_BRAIN_ENABLED)) {
            runUtilityBrain(level, npc, target, data, tick, distance);
            return;
        }

        // Legacy path: independent per-action rolls (kept as a fallback when the utility brain
        // gamerule is disabled).
        boolean dangerous = isDangerousTarget(level, npc, target, distance);
        if (dangerous) {
            if (tryNpcDodge(level, npc, target, data, tick, distance)) {
                return;
            }
            tryNpcGuard(level, npc, target, data, tick);
        }

        if (data.getBoolean(KEY_TECH_ACTIVE)) {
            return;
        }
        if (tryPiercingBloodAdapter(level, npc, target, data, tick, distance)) {
            return;
        }
        if (tryGojoAdapter(level, npc, target, data, tick, distance)) {
            return;
        }
        prepareMartialIntent(level, npc, target, data, tick, distance);
    }

    //
    //  UTILITY BRAIN  - single scored decision + stance commitment. Replaces the parallel
    //  per-action random rolls above so NPC combat reads as intentional instead of random.
    //

    private static void runUtilityBrain(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        AiContext ctx = buildContext(level, npc, target, data, tick, distance);
        List<AiDecision> ranked = NpcUtilityBrain.evaluate(ctx);
        AiDecision chosen = pickDecision(npc, ranked);
        for (AiDecision decision : NpcUtilityBrain.executionOrder(ranked, chosen)) {
            if (executeDecision(level, npc, target, data, tick, distance, ctx, decision)) {
                return;
            }
        }
    }

    private static boolean tryNpcDomainDefense(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick) {
        if (level == null || npc == null || target == null || data == null) {
            return false;
        }
        if (tick < data.getLong(KEY_NEXT_DOMAIN_DEFENSE_TICK)) {
            return false;
        }

        MobEffectInstance neutralization =
                npc.getEffect((MobEffect) JujutsucraftModMobEffects.NEUTRALIZATION.get());
        MobEffectInstance simpleDomain =
                npc.getEffect((MobEffect) JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        MobEffectInstance unstable = npc.getEffect((MobEffect) JujutsucraftModMobEffects.UNSTABLE.get());
        boolean hasOwnDomain = npc.hasEffect((MobEffect) JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || data.getDouble("DomainExpansion") != 0.0D;
        boolean simpleDomainActive = simpleDomain != null && simpleDomain.getAmplifier() > 0;
        boolean fallingBlossomActive =
                npc.hasEffect((MobEffect) JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get());
        boolean simpleDomainCooldown =
                npc.hasEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_SIMPLE_DOMAIN.get());
        boolean canSimpleDomain = npc.getType().is(CAN_USE_SIMPLE_DOMAIN);
        boolean canFallingBlossom = npc.getType().is(CAN_USE_FALLING_BLOSSOM);
        boolean skillIdle = data.getDouble("skill") == 0.0D
                && !npc.hasEffect((MobEffect) JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        boolean techniqueActive = data.getBoolean(KEY_TECH_ACTIVE);
        boolean busy = ComboHandler.isMartialActionLocked(npc)
                || isBusyMartialState(data)
                || isMartialSuppressed(data);

        if (!NpcMartialProfile.shouldForceNpcDomainCounter(
                neutralization != null ? neutralization.getAmplifier() : -1,
                neutralization != null ? neutralization.getDuration() : 0,
                unstable != null && unstable.getAmplifier() > 0,
                hasOwnDomain, simpleDomainActive, fallingBlossomActive, simpleDomainCooldown,
                canSimpleDomain, canFallingBlossom, skillIdle, techniqueActive, busy)) {
            return false;
        }

        int recheck = NpcMartialProfile.npcDomainDefenseRecheckTicks(combatGrade(npc), isEliteNpc(npc));
        data.putLong(KEY_NEXT_DOMAIN_DEFENSE_TICK, tick + recheck + npc.getRandom().nextInt(4));
        faceTarget(npc, target);
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        KeySimpleDomainOnKeyPressedProcedure.execute(level, npc.getX(), npc.getY(), npc.getZ(), npc);
        data.putDouble("cnt_simpleDomain_spread", 0.0D);
        return npcDomainDefenseActive(npc);
    }

    private static boolean npcDomainDefenseActive(LivingEntity npc) {
        if (npc == null) {
            return false;
        }
        MobEffectInstance simpleDomain =
                npc.getEffect((MobEffect) JujutsucraftModMobEffects.SIMPLE_DOMAIN.get());
        return (simpleDomain != null && simpleDomain.getAmplifier() > 0)
                || npc.hasEffect((MobEffect) JujutsucraftModMobEffects.FALLING_BLOSSOM_EMOTION.get());
    }

    private static boolean tryNpcEmergencyRct(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (level == null || npc == null || data == null || tick < data.getLong(KEY_NEXT_EMERGENCY_RCT_TICK)) {
            return false;
        }

        double maxHealth = Math.max(1.0D, npc.getMaxHealth());
        double healthFraction = npc.getHealth() / maxHealth;
        boolean canUseRct = npc.getType().is(CAN_USE_RCT) || data.getBoolean("entity_can_use_rct");
        boolean cursedSpirit = data.getBoolean("CursedSpirit");
        boolean hasRct = npc.hasEffect((MobEffect) JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
        boolean pressingRct = data.getBoolean("PRESS_M");
        boolean skillIdle = data.getDouble("skill") == 0.0D
                && !npc.hasEffect((MobEffect) JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        boolean techniqueActive = data.getBoolean(KEY_TECH_ACTIVE);
        boolean busy = ComboHandler.isMartialActionLocked(npc) || isBusyMartialState(data);
        boolean suppressed = isMartialSuppressed(data);
        double reverseLimit = maxHealth >= 800.0D ? 150.0D : 50.0D;
        boolean reverseLimitAvailable = data.getDouble("cnt_reverse_lim") + 1.0D < reverseLimit;
        boolean targetThreatening = target != null && isThreateningTarget(npc, target);

        if (!NpcMartialProfile.shouldForceNpcEmergencyRct(
                healthFraction, distance, targetThreatening, data.getDouble("cnt_target"),
                canUseRct, cursedSpirit, hasRct, pressingRct, skillIdle, techniqueActive, busy,
                suppressed, reverseLimitAvailable)) {
            data.putLong(KEY_NEXT_EMERGENCY_RCT_TICK, tick + NpcMartialProfile.npcEmergencyRctRecheckTicks(
                    combatGrade(npc), isEliteNpc(npc)));
            return false;
        }

        data.putLong(KEY_NEXT_EMERGENCY_RCT_TICK, tick + NpcMartialProfile.npcEmergencyRctRecheckTicks(
                combatGrade(npc), isEliteNpc(npc)) + npc.getRandom().nextInt(4));
        data.putDouble("cnt_reverse_test", Math.max(data.getDouble("cnt_reverse_test"), 100.0D));
        data.putDouble("cnt_reverse", Math.max(data.getDouble("cnt_reverse"), 15.0D));
        faceTarget(npc, target);
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        KeyReverseCursedTechniqueOnKeyPressedProcedure.execute(npc);
        return data.getBoolean("PRESS_M")
                || npc.hasEffect((MobEffect) JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
    }

    private static boolean tryNpcSupportOutputRct(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick) {
        if (level == null || npc == null || data == null || tick < data.getLong(KEY_NEXT_OUTPUT_RCT_TICK)) {
            return false;
        }

        double maxHealth = Math.max(1.0D, npc.getMaxHealth());
        double healthFraction = npc.getHealth() / maxHealth;
        boolean canUseRct = npc.getType().is(CAN_USE_RCT) || data.getBoolean("entity_can_use_rct");
        boolean canOutputRct = npc.getType().is(CAN_USE_RCT_OUTPUT);
        boolean cursedSpirit = data.getBoolean("CursedSpirit");
        boolean hasRct = npc.hasEffect((MobEffect) JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
        boolean pressingRct = data.getBoolean("PRESS_M");
        boolean skillIdle = data.getDouble("skill") == 0.0D
                && !npc.hasEffect((MobEffect) JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        boolean techniqueActive = data.getBoolean(KEY_TECH_ACTIVE);
        boolean busy = ComboHandler.isMartialActionLocked(npc) || isBusyMartialState(data);
        boolean suppressed = isMartialSuppressed(data);
        double reverseLimit = maxHealth >= 800.0D ? 150.0D : 50.0D;
        boolean reverseLimitAvailable = data.getDouble("cnt_reverse_lim") + 1.0D < reverseLimit;
        boolean baseOutputWindow = npc.getType().is(CANT_COMBAT) || data.getDouble("cnt_target") <= 6.0D;
        boolean targetThreatening = target != null && target.isAlive() && isThreateningTarget(npc, target);
        double targetDistance = target != null && target.isAlive() ? npc.distanceTo(target) : Double.MAX_VALUE;

        int recheck = NpcMartialProfile.npcSupportOutputRctRecheckTicks(combatGrade(npc), isEliteNpc(npc));
        if (!NpcMartialProfile.shouldForceNpcSupportOutputRct(
                healthFraction, targetDistance, targetThreatening, canUseRct, canOutputRct,
                cursedSpirit, hasRct, pressingRct, skillIdle, techniqueActive, busy, suppressed,
                reverseLimitAvailable, baseOutputWindow)) {
            data.putLong(KEY_NEXT_OUTPUT_RCT_TICK, tick + recheck);
            return false;
        }

        LivingEntity supportTarget = findOutputRctSupportTarget(level, npc, tick);
        if (supportTarget == null) {
            data.putLong(KEY_NEXT_OUTPUT_RCT_TICK, tick + recheck);
            return false;
        }

        data.putLong(KEY_NEXT_OUTPUT_RCT_TICK, tick + recheck + npc.getRandom().nextInt(5));
        data.putDouble("cnt_reverse_test", Math.max(data.getDouble("cnt_reverse_test"), 100.0D));
        data.putDouble("cnt_reverse", Math.max(data.getDouble("cnt_reverse"), 15.0D));
        faceTarget(npc, supportTarget);
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        KeyReverseCursedTechniqueOnKeyPressedProcedure.execute(npc);
        return data.getBoolean("PRESS_M")
                || npc.hasEffect((MobEffect) JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
    }

    private static LivingEntity findOutputRctSupportTarget(ServerLevel level, LivingEntity npc, long tick) {
        if (level == null || npc == null) {
            return null;
        }
        double radius = outputRctSupportRange(npc);
        double radiusSqr = radius * radius;
        AABB box = npc.getBoundingBox().inflate(radius);
        LivingEntity best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, box,
                candidate -> candidate != null
                        && candidate != npc
                        && candidate.isAlive()
                        && !candidate.isRemoved()
                        && candidate.level() == npc.level()
                        && npc.distanceToSqr(candidate) <= radiusSqr
                        && npc.hasLineOfSight(candidate))) {
            boolean legalAttack = LogicAttackProcedure.execute(level, npc, candidate);
            boolean cursedEnemy = legalAttack && candidate.getPersistentData().getBoolean("CursedSpirit");
            double candidateMax = Math.max(1.0D, candidate.getMaxHealth());
            double candidateHp = candidate.getHealth() / candidateMax;
            boolean injuredAlly = !legalAttack
                    && isValidAssistAlly(level, npc, candidate, tick)
                    && !candidate.getPersistentData().getBoolean("CursedSpirit")
                    && candidateHp <= 0.82D;
            double score = NpcMartialProfile.outputRctSupportTargetScore(
                    npc.distanceToSqr(candidate), candidateHp, injuredAlly, cursedEnemy);
            if (score > bestScore) {
                best = candidate;
                bestScore = score;
            }
        }
        return bestScore > 0.0D ? best : null;
    }

    private static double outputRctSupportRange(LivingEntity npc) {
        if (npc == null) {
            return 1.8D;
        }
        return Math.max(1.8D, Math.min(2.8D, npc.getBbWidth() * 3.2D));
    }

    /**
     * Every-tick close-range defensive reflex. The coarse decision cadence (default 4 ticks) is fine
     * for offense and spacing, but too slow to answer a melee swing that can connect in 1-2 ticks.
     * This runs each tick and, when the target is actively swinging a damaging attack at close range
     * while facing the NPC, reliably triggers a dodge (preferred, i-frames) or a guard. It respects
     * the same dodge/guard cooldowns so it cannot spam, and never fires while the NPC is mid-cast or
     * mid-martial-action.
     */
    private static boolean tickFastMeleeDefense(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (data.getBoolean(KEY_TECH_ACTIVE) || isBusyMartialState(data) || isMartialSuppressed(data)
                || isGuarding(npc)) {
            return false;
        }
        if (distance > 5.5D) {
            return false;
        }
        // Is the target actually threatening a hit right now? Physical swing or an active damaging
        // skill, aimed at us. Holding/charging a skill (PRESS_Z) is only startup intent; reacting
        // to it made NPCs dodge/guard before the player actually released a move.
        CompoundTag t = target.getPersistentData();
        boolean physicalSwing = NpcMartialProfile.physicalAttackThreat(t,
                ComboHandler.isRecentPhysicalAttack(target), target.tickCount);
        boolean activeSkill = NpcMartialProfile.activeSkillDamageThreat(t, target.tickCount);
        if (!physicalSwing && !activeSkill) {
            return false;
        }
        boolean validEnemy = (isDefenseDummyActive(data, tick) && target instanceof Player)
                || isForcedHostilityActive(data, tick)
                || LogicAttackProcedure.execute(level, npc, target);
        if (!validEnemy) {
            return false;
        }
        if (tick < data.getLong(KEY_NEXT_FAST_DEFENSE_TICK)) {
            return false;
        }
        data.putLong(KEY_NEXT_FAST_DEFENSE_TICK, tick + npcFastDefenseCadenceTicks(npc));
        int reactionChance = npcDefenseReactionChance(level, npc, AddonGameRules.NPC_DODGE_CHANCE_PERCENT, 42,
                (activeSkill ? 8 : 0) + (distance < 2.2D ? 6 : 0));
        if (reactionChance <= 0 || npc.getRandom().nextInt(100) >= reactionChance) {
            return false;
        }
        // Require the attacker to be roughly facing us (or point-blank) so we don't burn i-frames on
        // swings that would whiff anyway.
        if (distance > 3.0D && !isFacing(npc, target, 0.28D)) {
            return false;
        }

        boolean dodgeReady = AddonGameRules.enabled(level, AddonGameRules.NPC_DODGE_ENABLED)
                && AddonGameRules.enabled(level, AddonGameRules.MARTIAL_DODGE_ENABLED)
                && npcDefenseReady(data, tick)
                && !LimbCapabilityProvider.get(npc).map(limbs -> limbs.countSeveredLegs() >= 2).orElse(false);
        boolean guardReady = AddonGameRules.enabled(level, AddonGameRules.NPC_GUARD_ENABLED)
                && npcDefenseReady(data, tick) && !isGuardOnCooldown(npc);

        // Choose the smart answer by geometry, not a coin flip:
        //  - A swing from outside our front arc can't be guarded -> must dodge.
        //  - A frontal swing is best answered by a guard/parry, strongest for parry-capable elites.
        //  - When hurt, favour evasion to create space instead of trading in a block.
        //  - Otherwise default to the i-frame dodge, which is the reliable universal answer.
        boolean canGuardThisHit = isFacing(npc, target, 0.15D);
        boolean parryElite = isEliteNpc(npc) && MartialSkills.parryUnlocked(npc);
        boolean lowHp = npc.getMaxHealth() > 0.0F && npc.getHealth() / npc.getMaxHealth() <= 0.35D;

        boolean preferGuard = guardReady && canGuardThisHit && !lowHp
                && npc.getRandom().nextInt(100) < (parryElite ? 70 : 35);

        if (preferGuard && forceNpcGuard(level, npc, target, data, tick)) {
            return true;
        }
        if (dodgeReady && forceNpcDodge(level, npc, target, data, tick, distance)) {
            return true;
        }
        // Dodge on cooldown but a guardable frontal hit -> block it rather than eat it.
        if (guardReady && canGuardThisHit && forceNpcGuard(level, npc, target, data, tick)) {
            return true;
        }
        return false;
    }

    /**
     * Picks the winning decision. Normally the top-ranked action, but applies a small deterministic
     * jitter between near-tied candidates so identical NPCs do not act in lockstep. Defensive picks
     * are never jittered away - reliability matters more there.
     */
    private static AiDecision pickDecision(LivingEntity npc, List<AiDecision> ranked) {
        if (ranked.isEmpty()) {
            return AiDecision.of(AiActionType.IDLE, 0.0D, "empty");
        }
        AiDecision top = ranked.get(0);
        if (top.action().isDefensive() || ranked.size() == 1) {
            return top;
        }
        // Consider the top few candidates within a small score band; pick weighted by score.
        double band = 10.0D;
        List<AiDecision> pool = new ArrayList<>();
        double total = 0.0D;
        for (AiDecision d : ranked) {
            if (top.score() - d.score() > band || d.action() == AiActionType.IDLE) {
                continue;
            }
            pool.add(d);
            total += Math.max(0.5D, d.score());
        }
        if (pool.size() <= 1 || total <= 0.0D) {
            return top;
        }
        double roll = npc.getRandom().nextDouble() * total;
        for (AiDecision d : pool) {
            roll -= Math.max(0.5D, d.score());
            if (roll <= 0.0D) {
                return d;
            }
        }
        return top;
    }

    private static AiContext buildContext(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        double selfHp = npc.getMaxHealth() > 0.0F ? npc.getHealth() / npc.getMaxHealth() : 1.0D;
        double targetHp = target.getMaxHealth() > 0.0F ? target.getHealth() / target.getMaxHealth() : 1.0D;
        double combatTicks = Math.max(0.0D, data.getDouble("cnt_target"));
        int stuckTicks = data.getInt(KEY_STUCK_TICKS);
        boolean facing = isFacing(npc, target, 0.35D);
        boolean targetFacing = isFacing(target, npc, 0.35D);
        boolean techniqueActive = data.getBoolean(KEY_TECH_ACTIVE);
        boolean busy = ComboHandler.isMartialActionLocked(npc) || isBusyMartialState(data);

        ProjectileThreat threat = null;
        if (AddonGameRules.enabled(level, AddonGameRules.NPC_PROJECTILE_REACTION_ENABLED)
                && !techniqueActive && !busy
                && !NpcMartialProfile.shouldSuppressProjectileDefenseForTarget(target)) {
            threat = findIncomingProjectileThreat(level, npc, target);
        }
        CompoundTag t = target.getPersistentData();
        boolean targetAttacking = NpcMartialProfile.physicalAttackThreat(t,
                ComboHandler.isRecentPhysicalAttack(target), target.tickCount)
                || NpcMartialProfile.activeSkillDamageThreat(t, target.tickCount);

        boolean canGuard = AddonGameRules.enabled(level, AddonGameRules.NPC_GUARD_ENABLED)
                && npcDefenseReady(data, tick) && !isGuardOnCooldown(npc) && !isGuarding(npc);
        boolean legsOk = !LimbCapabilityProvider.get(npc).map(limbs -> limbs.countSeveredLegs() >= 2).orElse(false);
        boolean canDodge = AddonGameRules.enabled(level, AddonGameRules.NPC_DODGE_ENABLED)
                && AddonGameRules.enabled(level, AddonGameRules.MARTIAL_DODGE_ENABLED)
                && npcDefenseReady(data, tick) && legsOk;
        boolean canGrab = AddonGameRules.enabled(level, AddonGameRules.NPC_GRAB_BEATDOWN_ENABLED)
                && AddonGameRules.enabled(level, AddonGameRules.GRAB_ENABLED)
                && tick >= data.getLong(KEY_NEXT_MARTIAL_TICK) && MartialSkills.grabUnlocked(npc)
                && data.getDouble("skill") == 0.0D;
        boolean canBeatdown = canGrab && AddonGameRules.enabled(level, AddonGameRules.BEATDOWN_ENABLED)
                && MartialSkills.beatdownChainUnlocked(npc);

        boolean bloodNpc = isBloodManipulationNpc(npc);
        boolean gojoNpc = isGojoNpc(npc);
        boolean pbReady = bloodNpc
                && AddonGameRules.enabled(level, AddonGameRules.NPC_PIERCING_BLOOD_ADAPTER_ENABLED)
                && tick >= data.getLong(KEY_NEXT_PB_TICK) && data.getDouble("skill") == 0.0D;
        boolean gojoReady = gojoNpc
                && AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_ADAPTER_ENABLED)
                && tick >= data.getLong(KEY_NEXT_GOJO_TICK) && data.getDouble("skill") == 0.0D;
        boolean gojoAdvancedReady = gojoReady
                && AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_ADVANCED_TECHNIQUES_ENABLED);
        boolean teleportReady = gojoNpc && AddonGameRules.gojoTeleport(npc)
                && AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_TACTICAL_TELEPORT_ENABLED)
                && tick >= data.getLong(KEY_NEXT_GOJO_TELEPORT_TICK);
        boolean gojoInfinityActive = gojoNpc && hasInfinityDefense(npc);
        boolean targetDomainActive = DomainAddonUtils.hasActiveDomainExpansion(target);
        boolean targetStrongDefense = hasStrongTechniqueDefense(target);

        // Generic base-mod cursed technique lever: only base AI procedures catalogued as explicitly
        // reading UseCursedTechnique are eligible. Dedicated addon adapters handle Gojo/Blood.
        NpcTechniqueCatalog.Profile techniqueProfile = (!bloodNpc && !gojoNpc)
                ? NpcTechniqueCatalog.forEntityId(entityId(npc))
                : NpcTechniqueCatalog.NONE;
        boolean ctNpc = techniqueProfile.supportsBaseTechniqueLever();
        boolean ctReady = ctNpc
                && AddonGameRules.enabled(level, AddonGameRules.NPC_GENERIC_TECHNIQUE_ADAPTER_ENABLED)
                && tick >= data.getLong(KEY_NEXT_GENERIC_TECH_TICK)
                && data.getDouble("skill") == 0.0D && !techniqueActive
                && !npc.hasEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME.get())
                && LogicStartProcedure.execute(npc);

        AiActionType committed = readCommitment(data, tick);
        int commitLeft = committed == null ? 0 : (int)Math.max(0L, data.getLong(KEY_COMMIT_UNTIL) - tick);

        return new AiContext(distance, selfHp, targetHp, combatTicks, stuckTicks, facing, targetFacing,
                npc.hasLineOfSight(target), isEliteNpc(npc), combatGrade(npc),
                threat != null, threat != null ? threat.ticksToImpact() : Double.MAX_VALUE,
                targetAttacking, canGrab, canBeatdown, canGuard, canDodge, bloodNpc, gojoNpc,
                pbReady, gojoReady, gojoAdvancedReady, teleportReady, gojoInfinityActive, targetDomainActive,
                targetStrongDefense, techniqueProfile, ctNpc, ctReady, techniqueActive, busy, committed, commitLeft);
    }

    private static AiActionType readCommitment(CompoundTag data, long tick) {
        if (data.getLong(KEY_COMMIT_UNTIL) <= tick) {
            return null;
        }
        int ordinal = data.getInt(KEY_COMMIT_ACTION);
        AiActionType[] values = AiActionType.values();
        if (ordinal < 0 || ordinal >= values.length) {
            return null;
        }
        return values[ordinal];
    }

    private static void writeCommitment(CompoundTag data, long tick, AiActionType action) {
        if (action == null || action == AiActionType.IDLE) {
            data.remove(KEY_COMMIT_ACTION);
            data.remove(KEY_COMMIT_UNTIL);
            return;
        }
        int commitTicks = 20;
        data.putInt(KEY_COMMIT_ACTION, action.ordinal());
        data.putLong(KEY_COMMIT_UNTIL, tick + commitTicks);
    }

    private static boolean executeDecision(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance, AiContext ctx, AiDecision chosen) {
        AiActionType action = chosen.action();
        boolean ok = switch (action) {
            case DODGE -> passUtilityDefenseReactionGate(level, npc, data, tick, ctx, true)
                    && forceNpcDodge(level, npc, target, data, tick, distance);
            case GUARD -> passUtilityDefenseReactionGate(level, npc, data, tick, ctx, false)
                    && forceNpcGuard(level, npc, target, data, tick);
            case GRAB, BEATDOWN, ATTACK_MELEE ->
                    executeMartialDecision(level, npc, target, data, tick, distance, action);
            case PIERCING_BLOOD -> castPiercingBlood(level, npc, target, data, tick, distance);
            case GOJO_BLUE -> castGojo(level, npc, target, data, tick, distance, SKILL_GOJO_BLUE, false, 55);
            case GOJO_RED -> castGojo(level, npc, target, data, tick, distance, SKILL_GOJO_RED, false, 55);
            case GOJO_PURPLE -> castGojo(level, npc, target, data, tick, distance, SKILL_GOJO_PURPLE, false, 75);
            case GOJO_RED_FULL_TP -> castGojoAdvanced(level, npc, target, data, tick, distance,
                    SKILL_GOJO_RED, true, 48, 5.0D, 16, false, 12);
            case GOJO_BLUE_FULL_CONTROL -> castGojoAdvanced(level, npc, target, data, tick, distance,
                    SKILL_GOJO_BLUE, true,
                    AddonGameRules.positiveInt(level, AddonGameRules.GOJO_BLUE_AIM_DURATION_TICKS, 90) + 16,
                    5.0D, 8, false, 12);
            case GOJO_PURPLE_NUKE -> startGojoPurpleNukeSequence(level, npc, target, data, tick, distance);
            case GOJO_BLUE_PUNCH -> castGojo(level, npc, target, data, tick, distance, SKILL_GOJO_BLUE_PUNCH, false, 12);
            case GOJO_DOMAIN -> castGojo(level, npc, target, data, tick, distance, SKILL_GOJO_DOMAIN, false, 12);
            case GOJO_TELEPORT -> tryGojoTacticalTeleport(level, npc, target, data, tick, distance);
            case GENERIC_TECHNIQUE -> triggerGenericTechnique(level, npc, target, data, tick, distance);
            case ENGAGE -> executeNeutralMovementDecision(npc, target, data, tick, distance, false);
            case REPOSITION -> executeNeutralMovementDecision(npc, target, data, tick, distance, true);
            case IDLE -> false;
        };
        // Commit to offensive/mobility stances so the NPC does not flip-flop; defensive reactions are
        // instantaneous and are re-evaluated fresh each cycle.
        if (ok && (action.isOffensive() || action == AiActionType.GOJO_TELEPORT
                || action == AiActionType.ENGAGE || action == AiActionType.REPOSITION)) {
            writeCommitment(data, tick, action);
        }
        return ok;
    }

    private static boolean passUtilityDefenseReactionGate(ServerLevel level, LivingEntity npc, CompoundTag data,
            long tick, AiContext ctx, boolean dodge) {
        if (ctx == null || data == null) {
            return false;
        }
        // Dedicated fast-reflex/projectile paths run before the utility brain and already roll the
        // configured reaction chance. Do not let utility defense immediately reroll and turn a
        // failed read into guaranteed i-frames/guard on the same cadence window.
        if (ctx.incomingThreat() && tick < data.getLong(KEY_NEXT_PROJECTILE_SCAN_TICK)) {
            return false;
        }
        if (ctx.targetAttacking() && tick < data.getLong(KEY_NEXT_FAST_DEFENSE_TICK)) {
            return false;
        }

        int bonus = 0;
        if (ctx.incomingThreat()) {
            bonus += ctx.threatTicksToHit() <= 4.0D ? 16 : 6;
        }
        if (ctx.targetAttacking()) {
            bonus += ctx.distance() < 2.2D ? 6 : 0;
            if (!dodge && ctx.facingTarget()) {
                bonus += ctx.elite() ? 8 : 3;
            }
        }
        if (dodge && ctx.selfLowHp()) {
            bonus += 8;
        }

        net.minecraft.world.level.GameRules.Key<net.minecraft.world.level.GameRules.IntegerValue> rule =
                dodge ? AddonGameRules.NPC_DODGE_CHANCE_PERCENT : AddonGameRules.NPC_GUARD_CHANCE_PERCENT;
        int fallback = dodge ? 42 : 58;
        int chance = npcDefenseReactionChance(level, npc, rule, fallback, bonus);
        if (chance <= 0) {
            return false;
        }
        boolean passed = npc.getRandom().nextInt(100) < chance;
        if (!passed) {
            if (ctx.incomingThreat()) {
                data.putLong(KEY_NEXT_PROJECTILE_SCAN_TICK, tick + npcProjectileScanCadenceTicks(npc));
            }
            if (ctx.targetAttacking()) {
                data.putLong(KEY_NEXT_FAST_DEFENSE_TICK, tick + npcFastDefenseCadenceTicks(npc));
            }
        }
        return passed;
    }

    private static boolean executeMartialDecision(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance, AiActionType action) {
        if (distance > CLOSE_RANGE || data.getDouble("skill") != 0.0D
                || isBusyMartialState(data) || isMartialSuppressed(data)) {
            return false;
        }
        if (action == AiActionType.ATTACK_MELEE) {
            return tryNpcLightChainStrike(level, npc, target, data, tick);
        }
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_GRAB_BEATDOWN_ENABLED)
                || !AddonGameRules.enabled(level, AddonGameRules.GRAB_ENABLED)) {
            return tryNpcLightChainStrike(level, npc, target, data, tick);
        }
        boolean preferBeatdown = action == AiActionType.BEATDOWN;
        if (preferBeatdown) {
            int chance = AddonGameRules.enabled(level, AddonGameRules.BEATDOWN_ENABLED)
                    && MartialSkills.beatdownChainUnlocked(npc)
                    ? npcBeatdownChance(level, npc, target, data, distance, false)
                    : 0;
            if (chance <= 0 || npc.getRandom().nextInt(100) >= chance) {
                data.putLong(KEY_NEXT_MARTIAL_TICK, tick + (chance <= 0 ? 36L : 70L));
                return tryNpcLightChainStrike(level, npc, target, data, tick);
            }
        } else if (action == AiActionType.GRAB) {
            int chance = npcGrabChance(level, npc, data, distance);
            if (chance <= 0 || npc.getRandom().nextInt(100) >= chance) {
                data.putLong(KEY_NEXT_MARTIAL_TICK, tick + (chance <= 0 ? 28L : 55L));
                return tryNpcLightChainStrike(level, npc, target, data, tick);
            }
        }
        faceTarget(npc, target);
        boolean opened = AddonGameRules.enabled(level, AddonGameRules.NPC_DIRECT_MARTIAL_OPENERS_ENABLED)
                && ComboHandler.tryNpcMartialOpener(level, npc, target, preferBeatdown);
        if (opened) {
            data.putLong(KEY_NEXT_MARTIAL_TICK, tick + (preferBeatdown
                    ? npcBeatdownRecheckTicks(npc) : npcGrabRecheckTicks(npc)));
            return true;
        }
        data.putLong(KEY_NEXT_MARTIAL_TICK, tick + npcGrabRecheckTicks(npc));
        return tryNpcLightChainStrike(level, npc, target, data, tick);
    }

    private static boolean tryNpcLightChainStrike(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_MARTIAL_COMBO_ENABLED)
                || tick < data.getLong(KEY_NEXT_LIGHT_CHAIN_TICK)) {
            return false;
        }
        boolean struck = ComboHandler.tryNpcLightChainStrike(level, npc, target);
        data.putLong(KEY_NEXT_LIGHT_CHAIN_TICK, tick + npcLightChainRecheckTicks(npc));
        return struck;
    }

    //
    //  FORCED EXECUTORS  - the utility brain already picked an action. Defense actions pass their
    //  reaction-chance gate before reaching this point; these helpers enforce cooldowns, gamerules,
    //  limb blockers, and final charge-startup suppression.
    //

    private static boolean forceNpcDodge(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distanceToTarget) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_DODGE_ENABLED)
                || !AddonGameRules.enabled(level, AddonGameRules.MARTIAL_DODGE_ENABLED)
                || !npcDefenseReady(data, tick)
                || isBusyMartialState(data)) {
            return false;
        }
        if (NpcMartialProfile.shouldSuppressAddonDefenseExecutorForTarget(target)) {
            return false;
        }
        if (LimbCapabilityProvider.get(npc).map(limbs -> limbs.countSeveredLegs() >= 2).orElse(false)) {
            return false;
        }

        int iframeTicks = npcDodgeIframeTicks(level, npc);
        int cooldownTicks = npcDefenseCooldownTicks(level, npc);
        double baseDistance = AddonGameRules.martialDodgeDistance(npc);
        double distance = MartialSkills.effectiveDodgeDistance(npc, baseDistance, Math.max(baseDistance, 1.5D));

        Vec3 away = npc.position().subtract(target.position());
        if (away.lengthSqr() < 1.0E-6D) {
            away = npc.getLookAngle().scale(-1.0D);
        }
        away = new Vec3(away.x, 0.0D, away.z);
        if (away.lengthSqr() < 1.0E-6D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        away = away.normalize();
        Vec3 lateral = new Vec3(-away.z, 0.0D, away.x);
        if (npc.getRandom().nextBoolean()) {
            lateral = lateral.scale(-1.0D);
        }
        Vec3 direction = away.scale(0.72D).add(lateral.scale(0.42D)).normalize();
        Vec3 current = npc.getDeltaMovement();
        Vec3 push = direction.scale(distance);
        npc.setDeltaMovement(push.x, Math.max(current.y * 0.25D, 0.05D), push.z);
        npc.hasImpulse = true;
        npc.hurtMarked = true;
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }

        setNpcDefenseCooldown(data, tick + cooldownTicks);
        setNpcDodgeIframe(data, npc, iframeTicks);
        ComboHandler.primeNpcMartialResources(npc, 2);
        npc.invulnerableTime = Math.max(npc.invulnerableTime, iframeTicks);
        AddonGlowManager.applyIframeGlow(npc, iframeTicks);
        playNpcDodgeFeedback(level, npc, direction);
        return true;
    }

    private static boolean forceNpcGuard(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_GUARD_ENABLED)
                || !npcDefenseReady(data, tick) || isGuardOnCooldown(npc) || isGuarding(npc)
                || isBusyMartialState(data)) {
            return false;
        }
        if (NpcMartialProfile.shouldSuppressAddonDefenseExecutorForTarget(target)) {
            return false;
        }
        faceTarget(npc, target);
        ComboHandler.primeNpcMartialResources(npc, 4);
        return startNpcGuard(level, npc, data, tick);
    }

    private static boolean executeNeutralMovementDecision(LivingEntity npc, LivingEntity target, CompoundTag data,
            long tick, double distance, boolean reposition) {
        if (!(npc instanceof Mob mob) || target == null || !target.isAlive()) {
            return false;
        }
        if (data.getBoolean(KEY_TECH_ACTIVE) || data.getDouble("skill") != 0.0D
                || isGuarding(npc) || isBusyMartialState(data) || isMartialSuppressed(data)) {
            return false;
        }

        Vec3 away = flat(npc.position().subtract(target.position()));
        if (away.lengthSqr() < 1.0E-5D) {
            away = flat(npc.getLookAngle().scale(-1.0D));
        }
        if (away.lengthSqr() < 1.0E-5D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        away = away.normalize();
        Vec3 lateral = new Vec3(-away.z, 0.0D, away.x);
        int strafeSign = data.getInt(KEY_STRAFE_SIGN);
        if (strafeSign == 0 || npc.getRandom().nextInt(reposition ? 10 : 18) == 0) {
            strafeSign = npc.getRandom().nextBoolean() ? 1 : -1;
            data.putInt(KEY_STRAFE_SIGN, strafeSign);
        }
        lateral = lateral.scale(strafeSign);

        faceTarget(npc, target);
        double speed = footworkSpeed(npc);
        int stuckTicks = data.getInt(KEY_STUCK_TICKS);

        if (reposition) {
            double desiredRange = prefersRangedFootwork(npc)
                    ? preferredRangedFootworkRange(npc, target, data, distance)
                    : Math.max(CLOSE_RANGE + 1.8D, Math.min(11.0D, distance + 3.5D));
            Vec3 desired = target.position()
                    .add(away.scale(desiredRange))
                    .add(lateral.scale(stuckTicks > 5 ? 3.0D : 1.8D));
            if (distance < 2.25D) {
                Vec3 current = npc.getDeltaMovement();
                Vec3 push = away.scale(0.28D).add(lateral.scale(0.16D));
                npc.setDeltaMovement(push.x, Math.max(current.y, 0.04D), push.z);
                npc.hasImpulse = true;
                npc.hurtMarked = true;
            }
            data.putLong(KEY_NEXT_FOOTWORK_TICK, tick + 2L);
            mob.getNavigation().moveTo(desired.x, desired.y, desired.z, speed + 0.12D);
            return true;
        }

        data.putLong(KEY_NEXT_FOOTWORK_TICK, tick + 2L);
        if (!npc.hasLineOfSight(target) || distance > CLOSE_RANGE + 0.4D) {
            return mob.getNavigation().moveTo(target, speed + (stuckTicks > 5 ? 0.18D : 0.1D));
        }
        Vec3 desired = target.position()
                .add(away.scale(IDEAL_MELEE_RANGE))
                .add(lateral.scale(stuckTicks > 4 ? 2.0D : 1.15D));
        return mob.getNavigation().moveTo(desired.x, desired.y, desired.z, speed);
    }

    private static boolean castPiercingBlood(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_PIERCING_BLOOD_ADAPTER_ENABLED)
                || !isBloodManipulationNpc(npc) || distance < SKILL_MIN_RANGE || distance > SKILL_MAX_RANGE
                || tick < data.getLong(KEY_NEXT_PB_TICK) || data.getDouble("skill") != 0.0D
                || data.getBoolean(KEY_TECH_ACTIVE) || !LogicStartProcedure.execute(npc)) {
            return false;
        }
        if (!passPiercingBloodDecisionGate(level, npc, target, data, tick, distance)) {
            return false;
        }
        int crouchChance = npcPiercingBloodCrouchChance(level, npc, target, data, distance);
        boolean crouch = npc.getRandom().nextInt(100) < crouchChance;
        int holdTicks = npcPiercingBloodHoldTicks(level, npc, target, data, crouch, distance);
        faceTarget(npc, target);
        startHeldTechnique(npc, data, KIND_PIERCING_BLOOD, SKILL_PIERCING_BLOOD, holdTicks, crouch, tick);
        data.putLong(KEY_NEXT_PB_TICK, tick + Math.max(MIN_TECH_COOLDOWN_TICKS, holdTicks + 70L));
        return true;
    }

    private static boolean castGojo(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance, int skill, boolean crouchOverride, int holdTicksBase) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_ADAPTER_ENABLED)
                || !isGojoNpc(npc) || tick < data.getLong(KEY_NEXT_GOJO_TICK)
                || data.getDouble("skill") != 0.0D || data.getBoolean(KEY_TECH_ACTIVE)
                || !LogicStartProcedure.execute(npc)) {
            return false;
        }
        int holdTicks = AddonGameRules.positiveInt(level, AddonGameRules.NPC_GOJO_HOLD_TICKS, 55);
        holdTicks = Math.min(holdTicks, Math.max(12, holdTicksBase));
        if (skill == SKILL_GOJO_PURPLE) {
            holdTicks = Math.max(holdTicks, 70);
        }
        int decisionBonus = gojoStandardDecisionBonus(skill);
        if (skill == SKILL_GOJO_DOMAIN && DomainAddonUtils.hasActiveDomainExpansion(target)) {
            decisionBonus += 40;
        }
        if (!passGojoDecisionGate(level, npc, data, tick, decisionBonus)) {
            return false;
        }
        boolean crouch = crouchOverride;
        if (!crouch && (skill == SKILL_GOJO_RED || skill == SKILL_GOJO_BLUE)) {
            int crouchChance = skill == SKILL_GOJO_BLUE ? 45 : 28;
            crouch = npc.getRandom().nextInt(100) < crouchChance;
        }
        faceTarget(npc, target);
        startHeldTechnique(npc, data, KIND_GOJO, skill, holdTicks, crouch, tick, 0.0D,
                NpcMartialProfile.gojoPostReleaseCrouchTicks(skill, crouch));
        data.putLong(KEY_NEXT_GOJO_TICK, tick + Math.max(MIN_TECH_COOLDOWN_TICKS, holdTicks + 80L));
        return true;
    }

    private static boolean castGojoAdvanced(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance, int skill, boolean crouch, int holdTicks,
            double initialCnt6, int postReleaseCrouchTicks, boolean ignoreGojoCooldown, int decisionBonus) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_ADAPTER_ENABLED)
                || !AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_ADVANCED_TECHNIQUES_ENABLED)
                || !isGojoNpc(npc)
                || (!ignoreGojoCooldown && tick < data.getLong(KEY_NEXT_GOJO_TICK))
                || data.getDouble("skill") != 0.0D || data.getBoolean(KEY_TECH_ACTIVE)
                || !LogicStartProcedure.execute(npc)) {
            return false;
        }
        if (!ignoreGojoCooldown && !passGojoDecisionGate(level, npc, data, tick, decisionBonus)) {
            return false;
        }
        faceTarget(npc, target);
        int safeHold = Math.max(12, holdTicks);
        int routeCrouchTicks = Math.max(postReleaseCrouchTicks,
                NpcMartialProfile.gojoPostReleaseCrouchTicks(skill, crouch));
        startHeldTechnique(npc, data, KIND_GOJO, skill, safeHold, crouch, tick,
                Math.max(5.0D, initialCnt6), routeCrouchTicks);
        data.putLong(KEY_NEXT_GOJO_TICK, tick + Math.max(MIN_TECH_COOLDOWN_TICKS, safeHold + 105L));
        return true;
    }

    private static boolean startGojoPurpleNukeSequence(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_ADVANCED_TECHNIQUES_ENABLED)
                || !isGojoNpc(npc) || !hasInfinityDefense(npc)
                || data.getInt(KEY_GOJO_NUKE_STAGE) != 0) {
            return false;
        }
        int hpThreshold = AddonGameRules.clampedInt(level, AddonGameRules.GOJO_PURPLE_HP_THRESHOLD_PERCENT, 30, 1, 100);
        double hpPercent = npc.getMaxHealth() > 0.0F ? (npc.getHealth() / npc.getMaxHealth()) * 100.0D : 100.0D;
        if (hpPercent > Math.max(35, hpThreshold)) {
            return false;
        }
        int aimTicks = AddonGameRules.positiveInt(level, AddonGameRules.GOJO_BLUE_AIM_DURATION_TICKS, 90);
        int holdTicks = aimTicks + 16;
        if (!castGojoAdvanced(level, npc, target, data, tick, distance, SKILL_GOJO_BLUE,
                true, holdTicks, 5.0D, 8, false, 28)) {
            return false;
        }
        data.putInt(KEY_GOJO_NUKE_STAGE, 1);
        data.putLong(KEY_GOJO_NUKE_NEXT_TICK, tick + holdTicks + 22L);
        data.putLong(KEY_GOJO_NUKE_EXPIRE_TICK, tick + holdTicks + 170L);
        data.putLong(KEY_NEXT_GOJO_TICK, tick + holdTicks + 180L);
        return true;
    }

    private static boolean tickGojoNukeSequence(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (data.getInt(KEY_GOJO_NUKE_STAGE) != 1) {
            return false;
        }
        if (!isGojoNpc(npc) || target == null || !target.isAlive()
                || !AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_ADVANCED_TECHNIQUES_ENABLED)) {
            clearGojoNukeSequence(data);
            return false;
        }
        if (NpcMartialProfile.gojoNukeFollowupExpired(tick, data.getLong(KEY_GOJO_NUKE_EXPIRE_TICK))) {
            clearGojoNukeSequence(data);
            data.putLong(KEY_NEXT_GOJO_TICK, Math.max(data.getLong(KEY_NEXT_GOJO_TICK), tick + 120L));
            return false;
        }
        if (tick < data.getLong(KEY_GOJO_NUKE_NEXT_TICK)) {
            return false;
        }
        if (data.getBoolean(KEY_TECH_ACTIVE) || data.getDouble("skill") != 0.0D) {
            data.putLong(KEY_GOJO_NUKE_NEXT_TICK, tick + 8L);
            return false;
        }
        boolean cast = castGojoAdvanced(level, npc, target, data, tick, distance, SKILL_GOJO_RED,
                false, 46, 5.0D, 0, true, 0);
        if (cast) {
            clearGojoNukeSequence(data);
            data.putLong(KEY_NEXT_GOJO_TICK, tick + 230L);
            return true;
        }
        data.putLong(KEY_GOJO_NUKE_NEXT_TICK, tick + 10L);
        return false;
    }

    private static void clearGojoNukeSequence(CompoundTag data) {
        if (data == null) {
            return;
        }
        data.remove(KEY_GOJO_NUKE_STAGE);
        data.remove(KEY_GOJO_NUKE_NEXT_TICK);
        data.remove(KEY_GOJO_NUKE_EXPIRE_TICK);
    }

    private static boolean passGojoDecisionGate(ServerLevel level, LivingEntity npc, CompoundTag data,
            long tick, int bonus) {
        int chance = npcDecisionChance(level, npc, AddonGameRules.NPC_GOJO_DECISION_CHANCE_PERCENT, 25, bonus);
        if (chance > 0 && npc.getRandom().nextInt(100) < chance) {
            return true;
        }
        if (data != null) {
            int recheck = isEliteNpc(npc) ? 12 : 18;
            data.putLong(KEY_NEXT_GOJO_TICK, tick + recheck);
        }
        return false;
    }

    private static int gojoStandardDecisionBonus(int skill) {
        return switch (skill) {
            case SKILL_GOJO_PURPLE -> 6;
            case SKILL_GOJO_DOMAIN -> 10;
            case SKILL_GOJO_BLUE_PUNCH -> 4;
            default -> 0;
        };
    }

    private static boolean tryYutaAntiDefenseTool(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_YUTA_ANTI_DEFENSE_TOOL_ENABLED)
                || !isYutaNpc(npc)) {
            return false;
        }
        if (data.getInt(KEY_YUTA_ANTI_DEFENSE_STAGE) > 0) {
            return tickYutaAntiDefenseStaging(level, npc, target, data, tick);
        }
        if (target == null || !target.isAlive() || !hasStrongTechniqueDefense(target)) {
            clearYutaAntiDefenseStaging(data);
            return false;
        }
        if (distance > 48.0D || tick < data.getLong(KEY_NEXT_YUTA_ANTI_DEFENSE_TICK)) {
            return false;
        }
        if (isYutaAntiDefenseTool(npc.getMainHandItem())) {
            rememberEquippedYutaAntiDefenseTool(npc, data);
            data.putBoolean(KEY_YUTA_ANTI_DEFENSE_ACTIVE, true);
            return false;
        }
        ItemStack chosenTool = chosenYutaAntiDefenseTool(npc, data);
        if (!chosenTool.isEmpty()) {
            npc.setItemInHand(InteractionHand.MAIN_HAND, chosenTool.copy());
            data.putBoolean(KEY_YUTA_ANTI_DEFENSE_ACTIVE, true);
            data.putLong(KEY_NEXT_YUTA_ANTI_DEFENSE_TICK, tick + 80L);
            return true;
        }
        if (data.getBoolean(KEY_TECH_ACTIVE) || data.getDouble("skill") != 0.0D || isBusyMartialState(data)) {
            data.putLong(KEY_NEXT_YUTA_ANTI_DEFENSE_TICK, tick + 10L);
            return false;
        }
        Entity rika = findOwnedRika2(level, npc);
        if (!(rika instanceof Rika2Entity)) {
            if (summonNpcYutaRika2(level, npc, target, data, tick)) {
                data.putLong(KEY_NEXT_YUTA_ANTI_DEFENSE_TICK, tick + 38L);
                return true;
            }
            data.putLong(KEY_NEXT_YUTA_ANTI_DEFENSE_TICK, tick + 20L);
            return false;
        }
        if (isRikaBusyBeforeStorage(rika)) {
            data.putString(KEY_YUTA_ANTI_DEFENSE_TARGET_UUID, target.getStringUUID());
            data.putLong(KEY_NEXT_YUTA_ANTI_DEFENSE_TICK, tick + 1L);
            return true;
        }
        ItemStack rolledTool = rollYutaAntiDefenseTool(npc);
        int targetPage = 3 + npc.getRandom().nextInt(2);
        data.putString(KEY_YUTA_ANTI_DEFENSE_PENDING_TOOL_ID, yutaAntiDefenseToolId(rolledTool));
        data.putString(KEY_YUTA_ANTI_DEFENSE_TARGET_UUID, target.getStringUUID());
        data.putInt(KEY_YUTA_ANTI_DEFENSE_PAGE_START, (targetPage - 1) * YUTA_ANTI_STORAGE_VISIBLE_TOOLS);
        data.putInt(KEY_YUTA_ANTI_DEFENSE_TOOL_SLOT, npc.getRandom().nextInt(YUTA_ANTI_STORAGE_VISIBLE_TOOLS));
        initYutaAntiDefenseStorageAnchor(npc, rika, data);
        beginYutaAntiDefenseStoragePose(npc, rika, data, tick);
        data.putInt(KEY_YUTA_ANTI_DEFENSE_STAGE, YUTA_ANTI_STAGE_OPEN);
        data.putLong(KEY_YUTA_ANTI_DEFENSE_STAGE_TICK, tick);
        data.putLong(KEY_NEXT_YUTA_ANTI_DEFENSE_TICK, tick + 120L);
        return tickYutaAntiDefenseStaging(level, npc, target, data, tick);
    }

    private static boolean tickYutaAntiDefenseStaging(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick) {
        int stage = data.getInt(KEY_YUTA_ANTI_DEFENSE_STAGE);
        if (stage <= 0) {
            return false;
        }
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_YUTA_ANTI_DEFENSE_TOOL_ENABLED)
                || !isYutaNpc(npc) || target == null || !target.isAlive()
                || !hasStrongTechniqueDefense(target)) {
            closeYutaAntiDefenseStagingStorage(level, npc, data);
            clearYutaAntiDefenseStaging(data);
            return false;
        }
        Entity rika = findOwnedRika2(level, npc);
        if (!(rika instanceof Rika2Entity)) {
            clearYutaAntiDefenseStaging(data);
            data.putLong(KEY_NEXT_YUTA_ANTI_DEFENSE_TICK, tick + 30L);
            return false;
        }
        ItemStack pending = pendingYutaAntiDefenseTool(data);
        if (pending.isEmpty()) {
            closeYutaAntiDefenseStagingStorage(level, npc, data);
            clearYutaAntiDefenseStaging(data);
            return false;
        }

        int pageStart = Math.max(0, data.getInt(KEY_YUTA_ANTI_DEFENSE_PAGE_START));
        int toolSlot = Math.max(0, Math.min(YUTA_ANTI_STORAGE_VISIBLE_TOOLS - 1,
                data.contains(KEY_YUTA_ANTI_DEFENSE_TOOL_SLOT) ? data.getInt(KEY_YUTA_ANTI_DEFENSE_TOOL_SLOT) : 1));
        freezeYutaAntiDefenseStagingNpc(npc, rika);
        freezeYutaAntiDefenseStagingRika(rika, npc, tick);
        arrangeYutaAntiDefenseStoragePose(npc, rika, data);
        if (tick < data.getLong(KEY_YUTA_ANTI_DEFENSE_STAGE_TICK)) {
            return true;
        }

        switch (stage) {
            case YUTA_ANTI_STAGE_OPEN -> {
                RikaCursedToolStorage.showNpcCursedToolSelectionStage(rika, npc, pending,
                        RikaStorageVisualPacket.MODE_OPEN, 0, -1, -1, 155L);
                data.putInt(KEY_YUTA_ANTI_DEFENSE_STAGE, YUTA_ANTI_STAGE_PAGE);
                data.putLong(KEY_YUTA_ANTI_DEFENSE_STAGE_TICK, tick + 46L);
            }
            case YUTA_ANTI_STAGE_PAGE -> {
                RikaCursedToolStorage.showNpcCursedToolSelectionStage(rika, npc, pending,
                        RikaStorageVisualPacket.MODE_PAGE_RIGHT, pageStart, toolSlot, -1, 110L);
                data.putInt(KEY_YUTA_ANTI_DEFENSE_STAGE, YUTA_ANTI_STAGE_SELECT);
                data.putLong(KEY_YUTA_ANTI_DEFENSE_STAGE_TICK, tick + 28L);
            }
            case YUTA_ANTI_STAGE_SELECT -> {
                RikaCursedToolStorage.showNpcCursedToolSelectionStage(rika, npc, pending,
                        RikaStorageVisualPacket.MODE_REFRESH, pageStart, toolSlot, toolSlot, 78L);
                data.putInt(KEY_YUTA_ANTI_DEFENSE_STAGE, YUTA_ANTI_STAGE_RETRIEVE);
                data.putLong(KEY_YUTA_ANTI_DEFENSE_STAGE_TICK, tick + 24L);
            }
            case YUTA_ANTI_STAGE_RETRIEVE -> {
                RikaCursedToolStorage.showNpcCursedToolSelectionStage(rika, npc, pending,
                        RikaStorageVisualPacket.MODE_RETRIEVE, pageStart, toolSlot, toolSlot, 76L);
                data.putInt(KEY_YUTA_ANTI_DEFENSE_STAGE, YUTA_ANTI_STAGE_CLOSE);
                data.putLong(KEY_YUTA_ANTI_DEFENSE_STAGE_TICK, tick + 38L);
            }
            case YUTA_ANTI_STAGE_CLOSE -> {
                RikaCursedToolStorage.showNpcCursedToolSelectionStage(rika, npc, pending,
                        RikaStorageVisualPacket.MODE_CLOSE, pageStart, toolSlot, toolSlot, 36L);
                data.putInt(KEY_YUTA_ANTI_DEFENSE_STAGE, YUTA_ANTI_STAGE_EQUIP);
                data.putLong(KEY_YUTA_ANTI_DEFENSE_STAGE_TICK, tick + 22L);
            }
            case YUTA_ANTI_STAGE_EQUIP -> {
                data.putString(KEY_YUTA_ANTI_DEFENSE_TOOL_ID, yutaAntiDefenseToolId(pending));
                npc.setItemInHand(InteractionHand.MAIN_HAND, pending.copy());
                data.putBoolean(KEY_YUTA_ANTI_DEFENSE_ACTIVE, true);
                restoreYutaAntiDefenseTarget(level, npc, data);
                clearYutaAntiDefenseStaging(data);
                data.putLong(KEY_NEXT_YUTA_ANTI_DEFENSE_TICK, tick + 140L);
            }
            default -> clearYutaAntiDefenseStaging(data);
        }
        return true;
    }

    private static LivingEntity resolveYutaAntiDefenseTarget(ServerLevel level, LivingEntity npc, CompoundTag data) {
        if (level == null || npc == null || data == null) {
            return null;
        }
        String uuid = data.getString(KEY_YUTA_ANTI_DEFENSE_TARGET_UUID);
        if (!uuid.isBlank()) {
            Entity entity = GetEntityFromUUIDProcedure.execute(level, uuid);
            if (entity instanceof LivingEntity living && living.isAlive() && living.level() == npc.level()) {
                return living;
            }
        }
        return currentTarget(npc);
    }

    private static void restoreYutaAntiDefenseTarget(ServerLevel level, LivingEntity npc, CompoundTag data) {
        LivingEntity target = resolveYutaAntiDefenseTarget(level, npc, data);
        if (target != null && npc instanceof Mob mob) {
            mob.setTarget(target);
            data.putString("TARGET_UUID", target.getStringUUID());
            data.putDouble("cnt_target", Math.max(data.getDouble("cnt_target"), 12.0D));
        }
    }

    private static void closeYutaAntiDefenseStagingStorage(ServerLevel level, LivingEntity npc, CompoundTag data) {
        if (level == null || npc == null || data == null) {
            return;
        }
        Entity rika = findOwnedRika2(level, npc);
        if (!(rika instanceof Rika2Entity)) {
            return;
        }
        ItemStack pending = pendingYutaAntiDefenseTool(data);
        if (pending.isEmpty()) {
            return;
        }
        int pageStart = Math.max(0, data.getInt(KEY_YUTA_ANTI_DEFENSE_PAGE_START));
        int toolSlot = Math.max(0, Math.min(YUTA_ANTI_STORAGE_VISIBLE_TOOLS - 1,
                data.contains(KEY_YUTA_ANTI_DEFENSE_TOOL_SLOT) ? data.getInt(KEY_YUTA_ANTI_DEFENSE_TOOL_SLOT) : 1));
        RikaCursedToolStorage.showNpcCursedToolSelectionStage(rika, npc, pending,
                RikaStorageVisualPacket.MODE_CLOSE, pageStart, toolSlot, toolSlot, 28L);
    }

    private static void arrangeYutaAntiDefenseStoragePose(LivingEntity npc, Entity rika, CompoundTag data) {
        if (npc == null || rika == null || data == null) {
            return;
        }
        initYutaAntiDefenseStorageAnchor(npc, rika, data);
        Vec3 pos = yutaAntiDefenseStorageAnchor(npc, data);
        Vec3 delta = pos.subtract(rika.position());
        Vec3 flatDelta = new Vec3(delta.x, 0.0D, delta.z);
        double flatDistance = flatDelta.length();
        double vertical = pos.y - rika.getY();
        if (rika instanceof Mob mob) {
            mob.setTarget(null);
            mob.setAggressive(false);
            mob.getNavigation().stop();
        }
        clearRikaStorageFlight(rika);
        if (flatDistance > 0.18D || Math.abs(vertical) > 0.75D) {
            Vec3 step = flatDistance > 0.0001D
                    ? flatDelta.normalize().scale(Math.min(0.28D, Math.max(0.12D, flatDistance * 0.18D)))
                    : Vec3.ZERO;
            double yMotion = 0.0D;
            if (vertical < -0.75D) {
                yMotion = -0.28D;
            }
            rika.setDeltaMovement(step.x, yMotion, step.z);
            rika.setSprinting(flatDistance > 1.4D);
        } else {
            double snapY = rika.getY() > pos.y ? pos.y : rika.getY();
            rika.teleportTo(pos.x, snapY, pos.z);
            rika.setDeltaMovement(Vec3.ZERO);
            rika.setSprinting(false);
        }
        if (rika instanceof LivingEntity livingRika) {
            forceLookAtEntity(npc, livingRika);
            forceLookAtEntity(livingRika, npc);
        }
    }

    private static void initYutaAntiDefenseStorageAnchor(LivingEntity npc, Entity rika, CompoundTag data) {
        if (npc == null || rika == null || data == null || data.contains(KEY_YUTA_ANTI_DEFENSE_RIKA_X)) {
            return;
        }
        Vec3 direction = new Vec3(rika.getX() - npc.getX(), 0.0D, rika.getZ() - npc.getZ());
        if (direction.lengthSqr() < 0.25D || direction.lengthSqr() > 144.0D) {
            direction = npc.getLookAngle();
            direction = new Vec3(direction.x, 0.0D, direction.z);
        }
        if (direction.lengthSqr() < 0.0001D) {
            direction = Vec3.directionFromRotation(0.0F, npc.getYRot());
            direction = new Vec3(direction.x, 0.0D, direction.z);
        }
        direction = direction.normalize();
        Vec3 pos = npc.position().add(direction.scale(YUTA_ANTI_STORAGE_RIKA_DISTANCE));
        data.putDouble(KEY_YUTA_ANTI_DEFENSE_RIKA_X, pos.x);
        data.putDouble(KEY_YUTA_ANTI_DEFENSE_RIKA_Y, npc.getY());
        data.putDouble(KEY_YUTA_ANTI_DEFENSE_RIKA_Z, pos.z);
    }

    private static Vec3 yutaAntiDefenseStorageAnchor(LivingEntity npc, CompoundTag data) {
        if (npc == null || data == null || !data.contains(KEY_YUTA_ANTI_DEFENSE_RIKA_X)) {
            return npc != null ? npc.position() : Vec3.ZERO;
        }
        return new Vec3(
                data.getDouble(KEY_YUTA_ANTI_DEFENSE_RIKA_X),
                data.getDouble(KEY_YUTA_ANTI_DEFENSE_RIKA_Y),
                data.getDouble(KEY_YUTA_ANTI_DEFENSE_RIKA_Z));
    }

    private static boolean isRikaBusyBeforeStorage(Entity rika) {
        if (!(rika instanceof Rika2Entity) || !rika.isAlive() || rika.isRemoved()) {
            return false;
        }
        CompoundTag data = rika.getPersistentData();
        return data.getDouble("skill") != 0.0D || data.getBoolean("flag_attack");
    }

    private static void beginYutaAntiDefenseStoragePose(LivingEntity npc, Entity rika, CompoundTag data, long tick) {
        if (!(rika instanceof Rika2Entity) || npc == null || data == null) {
            return;
        }
        rika.getPersistentData().putBoolean("jjkbrp_rika_cursed_tool_storage_frozen", true);
        rika.getPersistentData().putLong("jjkbrp_rika_cursed_tool_storage_npc_freeze_until", tick + 40L);
        boolean wasCombatFlying = rika.getPersistentData().getDouble("skill") != 0.0D
                || rika.getPersistentData().getBoolean("canFly")
                || rika.getPersistentData().getBoolean("flag_attack")
                || rika.getDeltaMovement().lengthSqr() > 0.16D
                || !rika.onGround();
        clearRikaStorageCombatState(rika);
        Vec3 pos = yutaAntiDefenseStorageAnchor(npc, data);
        double verticalFromAnchor = Math.abs(rika.getY() - pos.y);
        double flatDistance = new Vec3(rika.getX() - pos.x, 0.0D, rika.getZ() - pos.z).length();
        if (wasCombatFlying || verticalFromAnchor > 1.0D || flatDistance > 4.0D) {
            rika.teleportTo(pos.x, pos.y, pos.z);
            rika.setDeltaMovement(Vec3.ZERO);
            rika.setSprinting(false);
        }
        if (rika instanceof LivingEntity livingRika) {
            forceLookAtEntity(npc, livingRika);
            forceLookAtEntity(livingRika, npc);
        }
        rika.hurtMarked = true;
    }

    private static void clearRikaStorageFlight(Entity rika) {
        if (rika == null) {
            return;
        }
        CompoundTag data = rika.getPersistentData();
        data.putBoolean("canFly", false);
        data.putDouble("x_power", 0.0D);
        data.putDouble("y_power", 0.0D);
        data.putDouble("z_power", 0.0D);
        rika.setNoGravity(false);
        rika.setDeltaMovement(Vec3.ZERO);
        rika.fallDistance = 0.0F;
        rika.hurtMarked = true;
    }

    private static void clearRikaStorageCombatState(Entity rika) {
        if (rika == null) {
            return;
        }
        CompoundTag data = rika.getPersistentData();
        data.putString("TARGET_UUID", "");
        data.putDouble("cnt_target", 0.0D);
        data.putBoolean("flag_attack", false);
        data.putBoolean("attack", false);
        data.putBoolean("swing", false);
        data.putDouble("skill", 0.0D);
        data.putDouble("cnt_x", 0.0D);
        data.putDouble("cnt1", 0.0D);
        data.putDouble("cnt2", 0.0D);
        data.putDouble("cnt3", 0.0D);
        data.putDouble("cnt4", 0.0D);
        data.putDouble("cnt5", 0.0D);
        data.putDouble("cnt6", 0.0D);
        data.putDouble("mode_fly", 0.0D);
        data.putDouble("Damage", 0.0D);
        data.putDouble("Range", 0.0D);
        data.putDouble("knockback", 0.0D);
        data.putDouble("effect", 0.0D);
        data.putDouble("BlockDamage", 0.0D);
        data.putDouble("BlockRange", 0.0D);
        clearRikaStorageFlight(rika);
        if (rika instanceof Mob mob) {
            mob.setTarget(null);
            mob.setAggressive(false);
            mob.getNavigation().stop();
        }
    }

    private static void freezeYutaAntiDefenseStagingNpc(LivingEntity npc, Entity rika) {
        if (npc == null) {
            return;
        }
        if (rika instanceof LivingEntity livingRika) {
            forceLookAtEntity(npc, livingRika);
        }
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
            mob.setAggressive(false);
        }
        CompoundTag data = npc.getPersistentData();
        data.putBoolean(KEY_TECH_ACTIVE, false);
        data.putDouble("skill", 0.0D);
        data.putDouble("cnt_x", 0.0D);
        data.putBoolean("attack", false);
        data.putBoolean("PRESS_Z", false);
        npc.setDeltaMovement(0.0D, Math.min(0.0D, npc.getDeltaMovement().y), 0.0D);
        npc.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 8, 9, false, false));
        npc.hurtMarked = true;
    }

    private static void freezeYutaAntiDefenseStagingRika(Entity rika, LivingEntity npc, long tick) {
        if (!(rika instanceof Rika2Entity)) {
            return;
        }
        rika.getPersistentData().putBoolean("jjkbrp_rika_cursed_tool_storage_frozen", true);
        rika.getPersistentData().putLong("jjkbrp_rika_cursed_tool_storage_npc_freeze_until", tick + 12L);
        RikaCursedToolStorage.freezeOpenStorageRika(rika);
        if (rika instanceof LivingEntity living && npc != null) {
            forceLookAtEntity(living, npc);
        }
    }

    public static boolean isYutaAntiDefenseStagingEntity(Entity entity) {
        return entity instanceof LivingEntity living
                && isYutaNpc(living)
                && living.getPersistentData().getInt(KEY_YUTA_ANTI_DEFENSE_STAGE) > 0;
    }

    public static boolean freezeYutaAntiDefenseStorageAi(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !isYutaAntiDefenseStagingEntity(entity)) {
            return false;
        }
        CompoundTag data = living.getPersistentData();
        data.putBoolean(KEY_TECH_ACTIVE, false);
        data.putDouble("skill", 0.0D);
        data.putDouble("cnt_x", 0.0D);
        data.putBoolean("attack", false);
        data.putBoolean("PRESS_Z", false);
        if (living instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
            mob.setAggressive(false);
        }
        living.setLastHurtByMob(null);
        living.setShiftKeyDown(false);
        living.setDeltaMovement(0.0D, Math.min(0.0D, living.getDeltaMovement().y), 0.0D);
        if (living.level() instanceof ServerLevel level) {
            Entity rika = findOwnedRika2(level, living);
            if (rika instanceof LivingEntity livingRika) {
                forceLookAtEntity(living, livingRika);
                forceLookAtEntity(livingRika, living);
            }
        }
        living.hurtMarked = true;
        return true;
    }

    private static ItemStack pendingYutaAntiDefenseTool(CompoundTag data) {
        if (data == null || !data.contains(KEY_YUTA_ANTI_DEFENSE_PENDING_TOOL_ID)) {
            return ItemStack.EMPTY;
        }
        String id = data.getString(KEY_YUTA_ANTI_DEFENSE_PENDING_TOOL_ID);
        if (TOOL_ID_BLACK_ROPE.equals(id)) {
            return new ItemStack(JujutsucraftModItems.BLACK_ROPE.get());
        }
        if (TOOL_ID_INVERTED_SPEAR.equals(id)) {
            return new ItemStack(JujutsucraftModItems.INVERTED_SPEAR_OF_HEAVEN.get());
        }
        return ItemStack.EMPTY;
    }

    private static void clearYutaAntiDefenseStaging(CompoundTag data) {
        if (data == null) {
            return;
        }
        data.remove(KEY_YUTA_ANTI_DEFENSE_PENDING_TOOL_ID);
        data.remove(KEY_YUTA_ANTI_DEFENSE_STAGE);
        data.remove(KEY_YUTA_ANTI_DEFENSE_STAGE_TICK);
        data.remove(KEY_YUTA_ANTI_DEFENSE_PAGE_START);
        data.remove(KEY_YUTA_ANTI_DEFENSE_TOOL_SLOT);
        data.remove(KEY_YUTA_ANTI_DEFENSE_TARGET_UUID);
        data.remove(KEY_YUTA_ANTI_DEFENSE_RIKA_X);
        data.remove(KEY_YUTA_ANTI_DEFENSE_RIKA_Y);
        data.remove(KEY_YUTA_ANTI_DEFENSE_RIKA_Z);
    }

    private static void maintainYutaPermanentAntiDefenseTool(ServerLevel level, LivingEntity npc, CompoundTag data) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_YUTA_ANTI_DEFENSE_TOOL_ENABLED) || !isYutaNpc(npc)) {
            return;
        }
        if (data.getInt(KEY_YUTA_ANTI_DEFENSE_STAGE) > 0) {
            return;
        }
        if (isYutaAntiDefenseTool(npc.getMainHandItem())) {
            rememberEquippedYutaAntiDefenseTool(npc, data);
            data.putBoolean(KEY_YUTA_ANTI_DEFENSE_ACTIVE, true);
            return;
        }
        ItemStack chosenTool = chosenYutaAntiDefenseTool(npc, data);
        if (!chosenTool.isEmpty()) {
            npc.setItemInHand(InteractionHand.MAIN_HAND, chosenTool.copy());
            data.putBoolean(KEY_YUTA_ANTI_DEFENSE_ACTIVE, true);
        }
    }

    private static boolean summonNpcYutaRika2(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick) {
        if (data.getBoolean(KEY_TECH_ACTIVE) || data.getDouble("skill") != 0.0D) {
            return false;
        }
        faceTarget(npc, target);
        startHeldTechnique(npc, data, KIND_YUTA, SKILL_YUTA_RIKA, 24, false, tick);
        data.putDouble("cnt3", 1.0D);
        TechniqueRika1Procedure.execute(level, npc);
        return true;
    }

    private static Entity findOwnedRika2(ServerLevel level, LivingEntity owner) {
        if (level == null || owner == null) {
            return null;
        }
        Entity direct = GetEntityFromUUIDProcedure.execute(level, owner.getPersistentData().getString("RIKA_UUID"));
        if (isOwnedRika2(direct, owner)) {
            return direct;
        }
        for (Entity entity : level.getAllEntities()) {
            if (isOwnedRika2(entity, owner)) {
                return entity;
            }
        }
        return null;
    }

    private static boolean isOwnedRika2(Entity rika, LivingEntity owner) {
        if (!(rika instanceof Rika2Entity) || owner == null || !rika.isAlive() || rika.isRemoved()
                || rika.level() != owner.level()) {
            return false;
        }
        CompoundTag rikaData = rika.getPersistentData();
        String ownerUuid = rikaData.getString("OWNER_UUID");
        if (owner.getStringUUID().equals(ownerUuid)) {
            return true;
        }
        double ownerFriend = owner.getPersistentData().getDouble("friend_num");
        return ownerFriend != 0.0D && ownerFriend == rikaData.getDouble("friend_num");
    }

    private static ItemStack chosenYutaAntiDefenseTool(LivingEntity npc, CompoundTag data) {
        if (data == null || !data.contains(KEY_YUTA_ANTI_DEFENSE_TOOL_ID)) {
            return ItemStack.EMPTY;
        }
        String id = data.getString(KEY_YUTA_ANTI_DEFENSE_TOOL_ID);
        if (TOOL_ID_BLACK_ROPE.equals(id)) {
            return new ItemStack(JujutsucraftModItems.BLACK_ROPE.get());
        }
        if (TOOL_ID_INVERTED_SPEAR.equals(id)) {
            return new ItemStack(JujutsucraftModItems.INVERTED_SPEAR_OF_HEAVEN.get());
        }
        if (npc != null) {
            data.remove(KEY_YUTA_ANTI_DEFENSE_TOOL_ID);
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack rollYutaAntiDefenseTool(LivingEntity npc) {
        if (npc != null && npc.getRandom().nextBoolean()) {
            return new ItemStack(JujutsucraftModItems.BLACK_ROPE.get());
        }
        return new ItemStack(JujutsucraftModItems.INVERTED_SPEAR_OF_HEAVEN.get());
    }

    private static boolean isYutaAntiDefenseTool(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.is(JujutsucraftModItems.INVERTED_SPEAR_OF_HEAVEN.get())
                || stack.is(JujutsucraftModItems.BLACK_ROPE.get()));
    }

    private static void rememberEquippedYutaAntiDefenseTool(LivingEntity npc, CompoundTag data) {
        if (npc == null || data == null || data.contains(KEY_YUTA_ANTI_DEFENSE_TOOL_ID)) {
            return;
        }
        String id = yutaAntiDefenseToolId(npc.getMainHandItem());
        if (!id.isEmpty()) {
            data.putString(KEY_YUTA_ANTI_DEFENSE_TOOL_ID, id);
        }
    }

    private static String yutaAntiDefenseToolId(ItemStack stack) {
        if (stack != null && stack.is(JujutsucraftModItems.BLACK_ROPE.get())) {
            return TOOL_ID_BLACK_ROPE;
        }
        if (stack != null && stack.is(JujutsucraftModItems.INVERTED_SPEAR_OF_HEAVEN.get())) {
            return TOOL_ID_INVERTED_SPEAR;
        }
        return "";
    }

    public static boolean hasPermanentYutaAntiDefenseTool(LivingEntity entity) {
        if (!isYutaNpc(entity)) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        return data.getBoolean(KEY_YUTA_ANTI_DEFENSE_ACTIVE)
                || data.contains(KEY_YUTA_ANTI_DEFENSE_TOOL_ID)
                || isYutaAntiDefenseTool(entity.getMainHandItem());
    }

    private static boolean hasStrongTechniqueDefense(LivingEntity target) {
        return hasInfinityDefense(target);
    }

    private static boolean hasInfinityDefense(LivingEntity entity) {
        return entity != null
                && (entity.hasEffect((MobEffect)JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                || entity.getPersistentData().getBoolean("infinity"));
    }

    private static boolean isEligibleNpc(LivingEntity npc) {
        if (npc == null || !npc.isAlive() || npc.isRemoved()) {
            return false;
        }
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(npc.getType());
        boolean jjcNamespace = id != null && "jujutsucraft".equals(id.getNamespace());
        String typeId = id == null ? "" : id.toString().toLowerCase(Locale.ROOT);
        boolean jjkChara = npc.getPersistentData().getBoolean("jjkChara");
        boolean geckoCombatant = npc instanceof GeoEntity;
        boolean rangedAmmo = npc.getType().is(RANGED_AMMO);
        boolean noGuard = npc.getType().is(NO_GUARD);
        return (jjcNamespace || jjkChara) && geckoCombatant && !rangedAmmo && !noGuard
                && !isProjectileEntityId(typeId);
    }

    private static LivingEntity currentTarget(LivingEntity npc) {
        if (!(npc instanceof Mob mob)) {
            return null;
        }
        LivingEntity target = mob.getTarget();
        if (target == null || target == npc || !target.isAlive() || target.level() != npc.level()) {
            return null;
        }
        if (!isForcedHostilityActive(npc.getPersistentData(), npc.level().getGameTime())
                && !LogicAttackProcedure.execute(npc.level(), npc, target)) {
            return null;
        }
        return target;
    }

    private static LivingEntity refreshReactiveTarget(ServerLevel level, LivingEntity npc, LivingEntity current,
            CompoundTag data, long tick) {
        if (!(npc instanceof Mob mob) || data == null || isForcedHostilityActive(data, tick)
                || isDefenseDummyActive(data, tick)) {
            return current;
        }
        LivingEntity attacker = npc.getLastHurtByMob();
        if (!isValidReactiveTarget(level, npc, attacker) || attacker == current) {
            return current;
        }
        int lastHurtTick = npc.getLastHurtByMobTimestamp();
        int ticksSinceHurt = lastHurtTick > 0 ? npc.tickCount - lastHurtTick : Integer.MAX_VALUE;
        boolean hasCurrent = current != null && current.isAlive() && current.level() == npc.level();
        double currentDistanceSqr = hasCurrent ? npc.distanceToSqr(current) : Double.MAX_VALUE;
        double attackerDistanceSqr = npc.distanceToSqr(attacker);
        boolean currentLineOfSight = hasCurrent && npc.hasLineOfSight(current);
        boolean attackerLineOfSight = npc.hasLineOfSight(attacker);

        if (!NpcMartialProfile.shouldSwitchToRecentAttacker(ticksSinceHurt, hasCurrent,
                currentDistanceSqr, attackerDistanceSqr, currentLineOfSight, attackerLineOfSight,
                data.getDouble("cnt_target"))) {
            return current;
        }

        mob.setTarget(attacker);
        data.putString("TARGET_UUID", attacker.getStringUUID());
        data.putDouble("cnt_target", Math.max(data.getDouble("cnt_target"), 8.0D));
        faceTarget(npc, attacker);
        return attacker;
    }

    private static boolean isValidReactiveTarget(ServerLevel level, LivingEntity npc, LivingEntity attacker) {
        return level != null
                && npc != null
                && attacker != null
                && attacker != npc
                && attacker.isAlive()
                && !attacker.isRemoved()
                && attacker.level() == npc.level()
                && LogicAttackProcedure.execute(level, npc, attacker);
    }

    private static LivingEntity refreshPriorityTarget(ServerLevel level, LivingEntity npc, LivingEntity current,
            CompoundTag data, long tick) {
        if (!(npc instanceof Mob mob) || level == null || data == null
                || isForcedHostilityActive(data, tick) || isDefenseDummyActive(data, tick)
                || data.getBoolean(KEY_TECH_ACTIVE) || isBusyMartialState(data) || isMartialSuppressed(data)) {
            return current;
        }
        if (tick < data.getLong(KEY_NEXT_TARGET_SCAN_TICK)) {
            return current;
        }
        data.putLong(KEY_NEXT_TARGET_SCAN_TICK, tick + NpcMartialProfile.npcTargetScanRecheckTicks(
                combatGrade(npc), isEliteNpc(npc)));

        boolean hasCurrent = isValidPriorityTarget(level, npc, current);
        double currentScore = hasCurrent ? priorityTargetScore(npc, current) : Double.NEGATIVE_INFINITY;
        LivingEntity best = hasCurrent ? current : null;
        double bestScore = currentScore;

        AABB box = npc.getBoundingBox().inflate(32.0D);
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, box,
                candidate -> isValidPriorityTarget(level, npc, candidate))) {
            if (candidate == current) {
                continue;
            }
            double score = priorityTargetScore(npc, candidate);
            if (score > bestScore) {
                best = candidate;
                bestScore = score;
            }
        }

        if (best == null || best == current
                || !NpcMartialProfile.shouldSwitchToPriorityTarget(
                        hasCurrent, currentScore, bestScore, data.getDouble("cnt_target"))) {
            return current;
        }

        mob.setTarget(best);
        data.putString("TARGET_UUID", best.getStringUUID());
        data.putDouble("cnt_target", Math.max(data.getDouble("cnt_target"), 8.0D));
        faceTarget(npc, best);
        return best;
    }

    private static boolean isValidPriorityTarget(ServerLevel level, LivingEntity npc, LivingEntity candidate) {
        return level != null
                && npc != null
                && candidate != null
                && candidate != npc
                && candidate.isAlive()
                && !candidate.isRemoved()
                && candidate.level() == npc.level()
                && npc.distanceToSqr(candidate) <= 32.0D * 32.0D
                && LogicAttackProcedure.execute(level, npc, candidate);
    }

    private static double priorityTargetScore(LivingEntity npc, LivingEntity candidate) {
        boolean lineOfSight = npc.hasLineOfSight(candidate);
        boolean targetAttacking = isThreateningTarget(npc, candidate);
        boolean targetLowHp = candidate.getMaxHealth() > 0.0F
                && candidate.getHealth() / candidate.getMaxHealth() <= 0.35D;
        boolean selfLowHp = npc.getMaxHealth() > 0.0F
                && npc.getHealth() / npc.getMaxHealth() <= 0.35D;
        return NpcMartialProfile.targetPriorityScore(
                npc.distanceToSqr(candidate), lineOfSight, targetAttacking, targetLowHp, selfLowHp);
    }

    private static boolean isThreateningTarget(LivingEntity npc, LivingEntity candidate) {
        if (candidate instanceof Mob mob && mob.getTarget() == npc) {
            return true;
        }
        CompoundTag targetData = candidate.getPersistentData();
        boolean activeThreat = NpcMartialProfile.physicalAttackThreat(targetData,
                ComboHandler.isRecentPhysicalAttack(candidate), candidate.tickCount)
                || NpcMartialProfile.activeSkillDamageThreat(targetData, candidate.tickCount);
        return activeThreat && (npc.distanceTo(candidate) < 5.5D || isFacing(candidate, npc, 0.25D));
    }

    private static LivingEntity refreshAllyAssistTarget(ServerLevel level, LivingEntity npc, LivingEntity current,
            CompoundTag data, long tick) {
        if (!(npc instanceof Mob mob) || level == null || data == null
                || isForcedHostilityActive(data, tick) || isDefenseDummyActive(data, tick)
                || data.getBoolean(KEY_TECH_ACTIVE) || isBusyMartialState(data) || isMartialSuppressed(data)) {
            return current;
        }
        if (tick < data.getLong(KEY_NEXT_ALLY_ASSIST_TICK)) {
            return current;
        }
        data.putLong(KEY_NEXT_ALLY_ASSIST_TICK, tick + NpcMartialProfile.npcAllyAssistRecheckTicks(
                combatGrade(npc), isEliteNpc(npc)));

        boolean hasCurrent = isValidPriorityTarget(level, npc, current);
        double currentScore = hasCurrent ? priorityTargetScore(npc, current) : Double.NEGATIVE_INFINITY;
        LivingEntity best = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        AABB box = npc.getBoundingBox().inflate(24.0D);
        for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, box,
                ally -> isValidAssistAlly(level, npc, ally, tick))) {
            LivingEntity allyTarget = currentTarget(ally);
            if (allyTarget == null || allyTarget == current || !isValidPriorityTarget(level, npc, allyTarget)) {
                continue;
            }
            double baseScore = priorityTargetScore(npc, allyTarget);
            double assistScore = NpcMartialProfile.allyAssistTargetScore(
                    baseScore,
                    npc.distanceToSqr(ally),
                    ally.getMaxHealth() > 0.0F && ally.getHealth() / ally.getMaxHealth() <= 0.35D,
                    isThreateningTarget(ally, allyTarget));
            if (assistScore > bestScore) {
                best = allyTarget;
                bestScore = assistScore;
            }
        }

        if (best == null
                || !NpcMartialProfile.shouldSwitchToAllyAssistTarget(
                        hasCurrent, currentScore, bestScore, data.getDouble("cnt_target"))) {
            return current;
        }

        mob.setTarget(best);
        data.putString("TARGET_UUID", best.getStringUUID());
        data.putDouble("cnt_target", Math.max(data.getDouble("cnt_target"), 8.0D));
        faceTarget(npc, best);
        return best;
    }

    private static boolean isValidAssistAlly(ServerLevel level, LivingEntity npc, LivingEntity ally, long tick) {
        return level != null
                && npc != null
                && ally != null
                && ally != npc
                && ally.isAlive()
                && !ally.isRemoved()
                && ally.level() == npc.level()
                && ally instanceof Mob
                && !(ally instanceof Player)
                && isEligibleNpc(ally)
                && !isForcedHostilityActive(ally.getPersistentData(), tick)
                && !isDefenseDummyActive(ally.getPersistentData(), tick)
                && !LogicAttackProcedure.execute(level, npc, ally);
    }

    private static boolean tickDefenseDummy(ServerLevel level, LivingEntity npc, CompoundTag data, long tick) {
        if (!data.contains(KEY_DEFENSE_DUMMY_UNTIL)) {
            return false;
        }
        if (!isDefenseDummyActive(data, tick)) {
            data.remove(KEY_DEFENSE_DUMMY_UNTIL);
            return false;
        }
        if (npc instanceof Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        npc.setLastHurtByMob(null);
        data.putDouble("cnt_target", 0.0D);
        data.putDouble("skill", 0.0D);
        data.putBoolean("PRESS_Z", false);
        npc.setShiftKeyDown(false);

        LivingEntity threat = nearestDefenseDummyThreat(level, npc, 18.0D);
        if (reactToIncomingProjectile(level, npc, data, tick, threat)) {
            return true;
        }

        if (threat == null) {
            return true;
        }
        double distance = npc.distanceTo(threat);
        faceTarget(npc, threat);
        if (isDangerousTarget(level, npc, threat, distance)) {
            if (tryNpcDodge(level, npc, threat, data, tick, distance)) {
                return true;
            }
            tryNpcGuard(level, npc, threat, data, tick);
        }
        return true;
    }

    private static boolean isDefenseDummyActive(CompoundTag data, long tick) {
        return data != null && data.getLong(KEY_DEFENSE_DUMMY_UNTIL) > tick;
    }

    private static void appendNpcInspection(ServerLevel level, LivingEntity npc, List<String> lines, int index) {
        CompoundTag data = npc.getPersistentData();
        LivingEntity target = currentTarget(npc);
        String base = "#" + index + " " + entityId(npc)
                + " hp=" + pct(npc.getMaxHealth() > 0.0F ? npc.getHealth() / npc.getMaxHealth() : 1.0D)
                + " grade=" + combatGrade(npc)
                + " elite=" + isEliteNpc(npc)
                + " skill=" + fmt(data.getDouble("skill"))
                + " cntTarget=" + fmt(data.getDouble("cnt_target"));
        if (target == null) {
            lines.add(base + " target=none");
            return;
        }

        double distance = npc.distanceTo(target);
        AiContext ctx = buildContext(level, npc, target, data, level.getGameTime(), distance);
        List<AiDecision> ranked = NpcUtilityBrain.evaluate(ctx);
        NpcTechniqueCatalog.Profile profile = ctx.techniqueProfile();
        lines.add(base
                + " target=" + entityId(target)
                + " dist=" + fmt(distance)
                + " los=" + ctx.lineOfSight()
                + " threat=" + ctx.incomingThreat()
                + " ct=" + profile.key()
                + " commit=" + (ctx.committedAction() == null ? "none" : ctx.committedAction()));
        int limit = Math.min(5, ranked.size());
        for (int i = 0; i < limit; i++) {
            AiDecision decision = ranked.get(i);
            lines.add("  " + (i + 1) + ". " + decision.action()
                    + " score=" + fmt(decision.score())
                    + " " + decision.reason());
        }
    }

    private static LivingEntity nearestDefenseDummyThreat(ServerLevel level, LivingEntity npc, double radius) {
        LivingEntity best = null;
        double bestDist = radius * radius;
        for (var player : level.players()) {
            if (player == null || player == npc || !player.isAlive() || player.isSpectator()) {
                continue;
            }
            double dist = player.distanceToSqr(npc);
            if (dist <= bestDist) {
                bestDist = dist;
                best = player;
            }
        }
        return best;
    }

    private static List<LivingEntity> eligibleNpcsInRadius(ServerLevel level, Vec3 center, double radius) {
        ArrayList<LivingEntity> out = new ArrayList<>();
        double radiusSqr = radius * radius;
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof LivingEntity npc) || npc instanceof Player || !(npc instanceof Mob)) {
                continue;
            }
            if (!isEligibleNpc(npc) || npc.distanceToSqr(center) > radiusSqr) {
                continue;
            }
            out.add(npc);
        }
        return out;
    }

    private static String fmt(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.001D) {
            return Integer.toString((int)Math.rint(value));
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String pct(double value) {
        double clamped = Math.max(0.0D, Math.min(1.0D, value));
        return Integer.toString((int)Math.round(clamped * 100.0D)) + "%";
    }

    private static void applyForcedHostility(ServerLevel level, LivingEntity npc, CompoundTag data, long tick) {
        if (!isForcedHostilityActive(data, tick)) {
            if (data.contains(KEY_FORCED_HOSTILE_UNTIL)) {
                clearForcedHostility(npc, data);
            }
            return;
        }
        if (!(npc instanceof Mob mob)) {
            clearForcedHostility(npc, data);
            return;
        }
        Vec3 center = new Vec3(data.getDouble(KEY_FORCED_HOSTILE_X), data.getDouble(KEY_FORCED_HOSTILE_Y),
                data.getDouble(KEY_FORCED_HOSTILE_Z));
        double radius = Math.max(1.0D, data.getDouble(KEY_FORCED_HOSTILE_RADIUS));
        if (npc.distanceToSqr(center) > radius * radius * 1.44D) {
            clearForcedHostility(npc, data);
            return;
        }
        LivingEntity current = mob.getTarget();
        if (isValidForcedTarget(npc, current, center, radius, tick)) {
            data.putDouble("cnt_target", Math.max(data.getDouble("cnt_target"), 12.0D));
            rememberForcedHostileTarget(npc, data, current);
            faceTarget(npc, current);
            return;
        }
        LivingEntity target = nearestForcedTarget(level, npc, center, radius, tick);
        mob.setTarget(target);
        if (target != null) {
            data.putDouble("cnt_target", Math.max(data.getDouble("cnt_target"), 12.0D));
            npc.setLastHurtByMob(target);
            rememberForcedHostileTarget(npc, data, target);
            faceTarget(npc, target);
            if (npc.distanceTo(target) > CLOSE_RANGE) {
                mob.getNavigation().moveTo(target, 1.22D);
            }
        } else {
            clearOwnedForcedHostileTargetMemory(data);
        }
    }

    private static LivingEntity nearestForcedTarget(ServerLevel level, LivingEntity npc, Vec3 center, double radius,
            long tick) {
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity other : eligibleNpcsInRadius(level, center, radius)) {
            if (!isValidForcedTarget(npc, other, center, radius, tick)) {
                continue;
            }
            double dist = npc.distanceToSqr(other);
            if (dist < bestDist) {
                bestDist = dist;
                best = other;
            }
        }
        return best;
    }

    private static boolean isValidForcedTarget(LivingEntity npc, LivingEntity target, Vec3 center, double radius,
            long tick) {
        if (npc == null || target == null || target == npc || !target.isAlive() || target.isRemoved()
                || target.level() != npc.level() || target instanceof Player) {
            return false;
        }
        if (!isEligibleNpc(target) || !isForcedHostilityActive(target.getPersistentData(), tick)) {
            return false;
        }
        return target.distanceToSqr(center) <= radius * radius * 1.44D;
    }

    private static boolean isForcedHostilityActive(CompoundTag data, long tick) {
        return data != null && data.getLong(KEY_FORCED_HOSTILE_UNTIL) > tick;
    }

    private static Entity forcedHostileOwner(LevelAccessor world, Entity entity) {
        if (world == null || entity == null) {
            return entity;
        }
        LivingEntity resolved = DomainAddonUtils.resolveOwnerEntity(world, entity);
        if (resolved != null) {
            return resolved;
        }
        String ownerUuid = firstOwnerUuid(entity.getPersistentData());
        if (ownerUuid == null || ownerUuid.isEmpty()) {
            return entity;
        }
        Entity found = GetEntityFromUUIDProcedure.execute(world, ownerUuid);
        return found instanceof LivingEntity ? found : entity;
    }

    private static void clearForcedHostility(LivingEntity npc, CompoundTag data) {
        data.remove(KEY_FORCED_HOSTILE_UNTIL);
        data.remove(KEY_FORCED_HOSTILE_X);
        data.remove(KEY_FORCED_HOSTILE_Y);
        data.remove(KEY_FORCED_HOSTILE_Z);
        data.remove(KEY_FORCED_HOSTILE_RADIUS);
        String forcedTargetUuid = clearOwnedForcedHostileTargetMemory(data);
        if (npc instanceof Mob mob) {
            LivingEntity target = mob.getTarget();
            if (target != null && (target.getStringUUID().equals(forcedTargetUuid)
                    || isForcedHostilityActive(target.getPersistentData(), npc.level().getGameTime()))) {
                mob.setTarget(null);
            }
        }
    }

    private static void rememberForcedHostileTarget(LivingEntity npc, CompoundTag data, LivingEntity target) {
        if (npc == null || data == null || target == null) {
            return;
        }
        String uuid = target.getStringUUID();
        data.putString(KEY_FORCED_HOSTILE_TARGET_UUID, uuid);
        data.putString("TARGET_UUID", uuid);
    }

    private static String clearOwnedForcedHostileTargetMemory(CompoundTag data) {
        if (data == null) {
            return "";
        }
        String forcedTargetUuid = data.getString(KEY_FORCED_HOSTILE_TARGET_UUID);
        data.remove(KEY_FORCED_HOSTILE_TARGET_UUID);
        if (NpcMartialProfile.shouldClearOwnedForcedTargetUuid(data.getString("TARGET_UUID"), forcedTargetUuid)) {
            data.putString("TARGET_UUID", "");
        }
        return forcedTargetUuid;
    }

    private static void ensureMartialProfile(LivingEntity npc) {
        boolean profileFloors = AddonGameRules.enabled(npc, AddonGameRules.NPC_MARTIAL_PROFILE_FLOORS_ENABLED);
        boolean eliteMaxMartial = AddonGameRules.enabled(npc, AddonGameRules.NPC_ELITE_MAX_MARTIAL_ENABLED);
        CompoundTag data = npc.getPersistentData();
        boolean eliteBoss = isEliteBossNpc(npc);
        boolean elite = isEliteNpc(npc);
        int grade = combatGrade(npc);
        for (MartialSkills.Skill skill : MartialSkills.Skill.values()) {
            int floor = NpcMartialProfile.levelForSkill(skill, profileFloors, eliteMaxMartial,
                    eliteBoss, elite, grade);
            setSkillFloor(data, skill, floor);
        }
    }

    private static void setSkillFloor(CompoundTag data, MartialSkills.Skill skill, int value) {
        if (skill == null || value <= 0) {
            return;
        }
        String key = skill.nbtKey();
        if (data.getInt(key) < value) {
            data.putInt(key, value);
        }
    }

    private static int martialProfileLevel(LivingEntity npc) {
        return NpcMartialProfile.levelFor(
                AddonGameRules.enabled(npc, AddonGameRules.NPC_MARTIAL_PROFILE_FLOORS_ENABLED),
                AddonGameRules.enabled(npc, AddonGameRules.NPC_ELITE_MAX_MARTIAL_ENABLED),
                isEliteBossNpc(npc), isEliteNpc(npc), combatGrade(npc));
    }

    private static int combatGrade(LivingEntity entity) {
        int grade = 0;
        MobEffectInstance strength = entity.getEffect(MobEffects.DAMAGE_BOOST);
        if (strength != null) {
            grade = Math.max(grade, strength.getAmplifier() + 1);
        }
        double maxHealth = entity.getAttributeValue(Attributes.MAX_HEALTH);
        if (maxHealth >= 650.0D) {
            grade = Math.max(grade, 4);
        } else if (maxHealth >= 350.0D) {
            grade = Math.max(grade, 3);
        } else if (maxHealth >= 180.0D) {
            grade = Math.max(grade, 2);
        } else if (maxHealth >= 90.0D) {
            grade = Math.max(grade, 1);
        }
        return Math.max(0, grade);
    }

    private static boolean isEliteNpc(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        if (entity.getAttributeValue(Attributes.MAX_HEALTH) >= 300.0D) {
            return true;
        }
        String id = entityId(entity);
        return id.contains("gojo")
                || id.contains("sukuna")
                || id.contains("kenjaku")
                || id.contains("geto")
                || id.contains("okkotsu")
                || id.contains("yuta")
                || id.contains("yuki")
                || id.contains("hakari")
                || id.contains("kashimo")
                || id.contains("toji")
                || id.contains("maki")
                || id.contains("mahito")
                || id.contains("jogo")
                || id.contains("hanami")
                || id.contains("dagon")
                || id.contains("choso")
                || id.contains("higuruma")
                || id.contains("ryu")
                || id.contains("ishigori")
                || id.contains("uro")
                || id.contains("naoya")
                || id.contains("curse_user_special_grade");
    }

    private static boolean isEliteBossNpc(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        String id = entityId(entity);
        return id.contains("sukuna")
                || id.contains("gojo")
                || id.contains("kenjaku")
                || id.contains("okkotsu")
                || id.contains("yuta")
                || id.contains("toji")
                || id.contains("maki");
    }

    private static void clearExpiredInputs(LivingEntity npc, CompoundTag data, long tick) {
        if (data.getLong(KEY_MARTIAL_SNEAK_UNTIL) > 0L && tick > data.getLong(KEY_MARTIAL_SNEAK_UNTIL)
                && !data.getBoolean(KEY_TECH_OWNS_SNEAK)) {
            data.remove(KEY_MARTIAL_SNEAK_UNTIL);
            npc.setShiftKeyDown(false);
        }
    }

    private static void faceTarget(LivingEntity npc, LivingEntity target) {
        if (npc instanceof Mob mob) {
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        }
    }

    private static void forceLookAtEntity(LivingEntity entity, Entity target) {
        if (entity == null || target == null) {
            return;
        }
        double y = target instanceof LivingEntity living
                ? living.getY() + living.getEyeHeight() * 0.55D
                : target.getY() + target.getBbHeight() * 0.55D;
        facePosition(entity, new Vec3(target.getX(), y, target.getZ()));
        if (entity instanceof Mob mob) {
            mob.getLookControl().setLookAt(target.getX(), y, target.getZ(), 60.0F, 60.0F);
        }
    }

    private static void facePosition(LivingEntity npc, Vec3 position) {
        if (npc == null || position == null) {
            return;
        }
        double dx = position.x - npc.getX();
        double dy = position.y - (npc.getY() + npc.getEyeHeight());
        double dz = position.z - npc.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float)(Math.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float)(-(Math.atan2(dy, horizontal) * (180.0D / Math.PI)));
        npc.setYRot(yaw);
        npc.setYHeadRot(yaw);
        npc.setXRot(pitch);
        if (npc instanceof Mob mob) {
            mob.getLookControl().setLookAt(position.x, position.y, position.z, 35.0F, 35.0F);
        }
    }

    private static boolean isDangerousTarget(ServerLevel level, LivingEntity npc, LivingEntity target, double distance) {
        if (target == null || target == npc || distance > 22.0D) {
            return false;
        }
        CompoundTag t = target.getPersistentData();
        boolean activeSkill = NpcMartialProfile.activeSkillDamageThreat(t, target.tickCount);
        boolean physicalSwing = NpcMartialProfile.physicalAttackThreat(t,
                ComboHandler.isRecentPhysicalAttack(target), target.tickCount);
        if (!activeSkill && !physicalSwing) {
            return false;
        }
        boolean validEnemy = (isDefenseDummyActive(npc.getPersistentData(), level.getGameTime()) && target instanceof Player)
                || LogicAttackProcedure.execute(level, npc, target)
                || isForcedHostilityActive(npc.getPersistentData(), level.getGameTime());
        if (!validEnemy) {
            return false;
        }
        return distance < 3.25D || isFacing(npc, target, 0.22D);
    }

    private static boolean tryNpcGuard(ServerLevel level, LivingEntity npc, LivingEntity target, CompoundTag data, long tick) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_GUARD_ENABLED)) {
            return false;
        }
        if (!npcDefenseReady(data, tick) || isGuardOnCooldown(npc) || isGuarding(npc)
                || isBusyMartialState(data) || !isFacing(npc, target, 0.35D)) {
            return false;
        }
        if (NpcMartialProfile.shouldSuppressAddonDefenseExecutorForTarget(target)) {
            return false;
        }
        int chance = npcDefenseReactionChance(level, npc, AddonGameRules.NPC_GUARD_CHANCE_PERCENT, 58, 6);
        if (chance <= 0 || npc.getRandom().nextInt(100) >= chance) {
            return false;
        }
        faceTarget(npc, target);
        ComboHandler.primeNpcMartialResources(npc, 4);
        return startNpcGuard(level, npc, data, tick);
    }

    private static boolean isGuarding(LivingEntity npc) {
        return npc.hasEffect((MobEffect) JujutsucraftModMobEffects.GUARD.get())
                || npc.getPersistentData().getBoolean("guard");
    }

    private static boolean isGuardOnCooldown(LivingEntity npc) {
        return npc.hasEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_GUARD.get());
    }

    private static boolean tryNpcDodge(ServerLevel level, LivingEntity npc, LivingEntity target, CompoundTag data,
            long tick, double distanceToTarget) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_DODGE_ENABLED)
                || !AddonGameRules.enabled(level, AddonGameRules.MARTIAL_DODGE_ENABLED)) {
            return false;
        }
        if (distanceToTarget > 16.0D || !npcDefenseReady(data, tick)
                || isBusyMartialState(data)) {
            return false;
        }
        if (NpcMartialProfile.shouldSuppressAddonDefenseExecutorForTarget(target)) {
            return false;
        }
        if (distanceToTarget > 3.5D && !isFacing(npc, target, 0.4D)) {
            return false;
        }
        if (LimbCapabilityProvider.get(npc).map(limbs -> limbs.countSeveredLegs() >= 2).orElse(false)) {
            return false;
        }
        int chance = npcDefenseReactionChance(level, npc, AddonGameRules.NPC_DODGE_CHANCE_PERCENT, 42, 4);
        if (chance <= 0 || npc.getRandom().nextInt(100) >= chance) {
            return false;
        }

        int iframeTicks = npcDodgeIframeTicks(level, npc);
        int cooldownTicks = npcDefenseCooldownTicks(level, npc);
        double baseDistance = AddonGameRules.martialDodgeDistance(npc);
        double distance = MartialSkills.effectiveDodgeDistance(npc, baseDistance, Math.max(baseDistance, 1.5D));

        Vec3 away = npc.position().subtract(target.position());
        if (away.lengthSqr() < 1.0E-6D) {
            away = npc.getLookAngle().scale(-1.0D);
        }
        away = new Vec3(away.x, 0.0D, away.z);
        if (away.lengthSqr() < 1.0E-6D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        away = away.normalize();
        Vec3 lateral = new Vec3(-away.z, 0.0D, away.x);
        if (npc.getRandom().nextBoolean()) {
            lateral = lateral.scale(-1.0D);
        }
        Vec3 direction = away.scale(0.72D).add(lateral.scale(0.42D)).normalize();
        Vec3 current = npc.getDeltaMovement();
        Vec3 push = direction.scale(distance);
        npc.setDeltaMovement(push.x, Math.max(current.y * 0.25D, 0.05D), push.z);
        npc.hasImpulse = true;
        npc.hurtMarked = true;
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }

        setNpcDefenseCooldown(data, tick + cooldownTicks);
        setNpcDodgeIframe(data, npc, iframeTicks);
        ComboHandler.primeNpcMartialResources(npc, 2);
        npc.invulnerableTime = Math.max(npc.invulnerableTime, iframeTicks);
        AddonGlowManager.applyIframeGlow(npc, iframeTicks);
        playNpcDodgeFeedback(level, npc, direction);
        return true;
    }

    private static boolean reactToIncomingProjectile(ServerLevel level, LivingEntity npc, CompoundTag data, long tick,
            LivingEntity target) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_PROJECTILE_REACTION_ENABLED)
                || data.getBoolean(KEY_TECH_ACTIVE)
                || isBusyMartialState(data)
                || isMartialSuppressed(data)) {
            return false;
        }
        if (tick < data.getLong(KEY_NEXT_PROJECTILE_SCAN_TICK)) {
            return false;
        }
        if (NpcMartialProfile.shouldSuppressProjectileDefenseForTarget(target)) {
            return false;
        }
        data.putLong(KEY_NEXT_PROJECTILE_SCAN_TICK, tick + npcProjectileScanCadenceTicks(npc));

        ProjectileThreat threat = findIncomingProjectileThreat(level, npc, target);
        if (threat == null) {
            return false;
        }
        int chance = npcDefenseReactionChance(level, npc, AddonGameRules.NPC_PROJECTILE_REACTION_CHANCE_PERCENT,
                65, threat.ticksToImpact() <= 4.0D ? 16 : 6);
        if (chance <= 0 || npc.getRandom().nextInt(100) >= chance) {
            return false;
        }

        Entity projectile = threat.entity();
        LivingEntity owner = projectileOwnerLiving(level, projectile);
        if (!isDefenseDummyActive(data, tick)
                && owner != null && owner != npc && npc instanceof Mob mob && mob.getTarget() == null
                && LogicAttackProcedure.execute(level, npc, owner)) {
            mob.setTarget(owner);
            data.putDouble("cnt_target", Math.max(data.getDouble("cnt_target"), 12.0D));
        }

        boolean guardReady = AddonGameRules.enabled(level, AddonGameRules.NPC_GUARD_ENABLED)
                && npcDefenseReady(data, tick) && !isGuardOnCooldown(npc) && !isGuarding(npc);
        boolean eliteParry = NpcMartialProfile.eliteProjectileParryProfile(isEliteNpc(npc),
                MartialSkills.getLevel(npc, MartialSkills.Skill.GUARD_REFINEMENT));
        int guardPreferenceChance = NpcMartialProfile.projectileGuardPreferenceChance(eliteParry,
                threat.ticksToImpact());
        boolean preferGuard = guardReady && guardPreferenceChance > 0
                && npc.getRandom().nextInt(100) < guardPreferenceChance;
        if (preferGuard) {
            facePosition(npc, projectile.position());
            ComboHandler.primeNpcMartialResources(npc, 4);
            if (startNpcGuard(level, npc, data, tick)) {
                return true;
            }
        }

        if (tryNpcProjectileDodge(level, npc, data, tick, threat)) {
            return true;
        }

        if (guardReady && npc.getRandom().nextInt(100) < (isEliteNpc(npc) ? 46 : 24)) {
            facePosition(npc, projectile.position());
            ComboHandler.primeNpcMartialResources(npc, 4);
            return startNpcGuard(level, npc, data, tick);
        }
        return false;
    }

    private static boolean tryNpcProjectileDodge(ServerLevel level, LivingEntity npc, CompoundTag data, long tick,
            ProjectileThreat threat) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_DODGE_ENABLED)
                || !AddonGameRules.enabled(level, AddonGameRules.MARTIAL_DODGE_ENABLED)
                || !npcDefenseReady(data, tick)) {
            return false;
        }
        if (LimbCapabilityProvider.get(npc).map(limbs -> limbs.countSeveredLegs() >= 2).orElse(false)) {
            return false;
        }
        Vec3 projectileVelocity = flat(projectileVelocity(threat.entity()));
        Vec3 away = flat(npc.position().subtract(threat.entity().position()));
        if (away.lengthSqr() < 1.0E-6D) {
            away = flat(threat.approach().scale(-1.0D));
        }
        if (away.lengthSqr() < 1.0E-6D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        away = away.normalize();
        Vec3 lateral = projectileVelocity.lengthSqr() > 1.0E-6D
                ? new Vec3(-projectileVelocity.z, 0.0D, projectileVelocity.x).normalize()
                : new Vec3(-away.z, 0.0D, away.x);
        if (npc.getRandom().nextBoolean()) {
            lateral = lateral.scale(-1.0D);
        }

        int iframeTicks = npcDodgeIframeTicks(level, npc);
        int cooldownTicks = npcDefenseCooldownTicks(level, npc);
        double baseDistance = AddonGameRules.martialDodgeDistance(npc);
        double distance = MartialSkills.effectiveDodgeDistance(npc, baseDistance, Math.max(baseDistance, 1.65D));
        Vec3 direction = lateral.scale(0.78D).add(away.scale(0.32D)).normalize();
        Vec3 current = npc.getDeltaMovement();
        Vec3 push = direction.scale(distance);
        npc.setDeltaMovement(push.x, Math.max(current.y * 0.25D, 0.06D), push.z);
        npc.hasImpulse = true;
        npc.hurtMarked = true;
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }

        setNpcDefenseCooldown(data, tick + cooldownTicks);
        setNpcDodgeIframe(data, npc, iframeTicks);
        ComboHandler.primeNpcMartialResources(npc, 2);
        npc.invulnerableTime = Math.max(npc.invulnerableTime, iframeTicks);
        AddonGlowManager.applyIframeGlow(npc, iframeTicks);
        playNpcDodgeFeedback(level, npc, direction);
        return true;
    }

    private static ProjectileThreat findIncomingProjectileThreat(ServerLevel level, LivingEntity npc,
            LivingEntity target) {
        AABB box = npc.getBoundingBox().inflate(PROJECTILE_SCAN_RANGE);
        ProjectileThreat best = null;
        for (Entity entity : level.getEntities(npc, box,
                candidate -> isPotentialProjectileThreat(candidate, npc, target))) {
            ProjectileThreat threat = projectileThreat(npc, entity);
            if (threat == null) {
                continue;
            }
            if (best == null
                    || threat.ticksToImpact() < best.ticksToImpact()
                    || (Math.abs(threat.ticksToImpact() - best.ticksToImpact()) < 0.5D
                    && threat.distanceSqr() < best.distanceSqr())) {
                best = threat;
            }
        }
        return best;
    }

    private static boolean isPotentialProjectileThreat(Entity entity, LivingEntity npc, LivingEntity target) {
        if (entity == null || npc == null || entity == npc || entity.isRemoved() || !entity.isAlive()) {
            return false;
        }
        if (NpcMartialProfile.isUncommittedStartup(entity.getPersistentData(), entity.tickCount)) {
            return false;
        }
        if (NpcMartialProfile.shouldIgnoreScriptedProjectileForNpcDefense(
                entityTypeId(entity), entity.getPersistentData())) {
            return false;
        }
        boolean projectileLike = entity instanceof Projectile
                || entity instanceof BloodShardEntity
                || entity.getType().is(RANGED_AMMO)
                || isScriptedProjectileLike(entity);
        if (!projectileLike || isProjectileOwnedBy(entity, npc)) {
            return false;
        }
        LivingEntity owner = projectileOwnerLiving(npc.level(), entity);
        if (owner == null && shouldSuppressOwnerlessStartupProjectile(entity, target, projectileLike)) {
            return false;
        }
        if (shouldSuppressTargetStartupProjectileThreat(entity, target, owner)) {
            return false;
        }
        if (isOwnedHeldChargeStartupProjectile(entity, owner)) {
            return false;
        }
        long tick = npc.level().getGameTime();
        boolean defenseDummyPlayerThreat = isDefenseDummyActive(npc.getPersistentData(), tick) && owner instanceof Player;
        if (owner == null && !LogicAttackProcedure.execute(npc.level(), npc, entity)) {
            return false;
        }
        if (owner != null && owner != npc && !defenseDummyPlayerThreat
                && !isForcedHostilityActive(npc.getPersistentData(), tick)
                && !LogicAttackProcedure.execute(npc.level(), npc, owner)) {
            return false;
        }
        return true;
    }

    private static boolean shouldSuppressOwnerlessStartupProjectile(Entity projectile, LivingEntity target,
            boolean projectileLike) {
        if (projectile == null || target == null || projectile instanceof BloodShardEntity) {
            return false;
        }
        boolean scriptedJjcProjectile = projectile.getType().is(RANGED_AMMO)
                || isScriptedProjectileLike(projectile)
                || isProjectileEntityId(entityTypeId(projectile));
        return scriptedJjcProjectile
                && NpcMartialProfile.shouldSuppressOwnerlessProjectileDuringTargetStartup(
                target.getPersistentData(), target.tickCount, projectileLike, false);
    }

    private static boolean shouldSuppressTargetStartupProjectileThreat(Entity projectile, LivingEntity target,
            LivingEntity owner) {
        if (projectile == null || target == null || projectile instanceof BloodShardEntity) {
            return false;
        }
        boolean ownerIsTarget = owner == target;
        boolean metadataMatchesTarget = projectileOwnerMetadataMatches(projectile, target);
        if (!ownerIsTarget && !metadataMatchesTarget) {
            return false;
        }
        return NpcMartialProfile.shouldSuppressProjectileReactionForTargetStartup(
                target.getPersistentData(), target.tickCount, ownerIsTarget, metadataMatchesTarget);
    }

    private static boolean projectileOwnerMetadataMatches(Entity projectile, LivingEntity target) {
        if (projectile == null || target == null) {
            return false;
        }
        CompoundTag data = projectile.getPersistentData();
        if (target.getStringUUID().equals(firstOwnerUuid(data))) {
            return true;
        }
        double ownerNameRanged = data.getDouble("NameRanged_ranged");
        return ownerNameRanged != 0.0D
                && Double.compare(ownerNameRanged, target.getPersistentData().getDouble("NameRanged")) == 0;
    }

    private static boolean isScriptedProjectileLike(Entity entity) {
        if (entity == null) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        if (NpcMartialProfile.isUncommittedStartup(data, entity.tickCount)) {
            return false;
        }
        if (!data.contains("Damage") || data.getDouble("Damage") <= 0.0D) {
            return false;
        }
        String owner = data.getString("OWNER_UUID");
        String id = entityTypeId(entity);
        boolean knownProjectileId = isProjectileEntityId(id);
        boolean hasOwnerPower = owner != null && !owner.isEmpty()
                && (data.contains("x_power") || data.contains("y_power") || data.contains("z_power"));
        boolean hasSkillTelemetry = owner != null && !owner.isEmpty()
                && (data.contains("Range")
                || data.contains("effect")
                || data.contains("NameRanged_ranged")
                || data.contains("projectile_type")
                || data.contains("cnt6")
                || data.contains("x_pos")
                || data.contains("y_pos")
                || data.contains("z_pos"));
        return knownProjectileId || hasOwnerPower || hasSkillTelemetry;
    }

    private static ProjectileThreat projectileThreat(LivingEntity npc, Entity projectile) {
        Vec3 npcCenter = npc.position().add(0.0D, npc.getBbHeight() * 0.55D, 0.0D);
        Vec3 projectilePos = projectile.position();
        Vec3 toNpc = npcCenter.subtract(projectilePos);
        Vec3 velocity = projectileVelocity(projectile);
        double speedSqr = velocity.lengthSqr();
        if (speedSqr < 1.0E-5D) {
            return null;
        }
        double closing = velocity.dot(toNpc);
        if (closing <= 0.0D) {
            return null;
        }
        double ticksToClosest = closing / speedSqr;
        if (ticksToClosest < 0.0D || ticksToClosest > 18.0D) {
            return null;
        }
        double closestDistanceSqr = Math.max(0.0D, toNpc.lengthSqr() - (closing * closing / speedSqr));
        double width = Math.max(Math.max(1.25D, npc.getBbWidth() + projectile.getBbWidth() + 1.1D),
                Math.min(6.0D, scriptedThreatRadius(projectile) * 0.65D));
        if (closestDistanceSqr > width * width) {
            return null;
        }
        return new ProjectileThreat(projectile, ticksToClosest, projectile.distanceToSqr(npc), velocity.normalize());
    }

    private static double scriptedThreatRadius(Entity projectile) {
        if (projectile == null) {
            return 2.75D;
        }
        CompoundTag data = projectile.getPersistentData();
        double size = Math.max(projectile.getBbWidth(), projectile.getBbHeight());
        double radius = Math.max(2.75D, size + 1.4D);
        if (data.contains("Range")) {
            radius = Math.max(radius, Math.min(8.0D, data.getDouble("Range") * 0.35D));
        }
        String id = entityTypeId(projectile);
        if (id.contains("purple") || id.contains("meteor") || id.contains("uzumaki")
                || id.contains("impact_wave") || id.contains("thunder_impact")) {
            radius = Math.max(radius, 7.5D);
        } else if (id.contains("blue") || id.contains("red") || id.contains("slash")
                || id.contains("ball") || id.contains("flame_arrow")) {
            radius = Math.max(radius, 5.0D);
        }
        return Math.min(PROJECTILE_SCAN_RANGE, radius);
    }

    private static Vec3 projectileVelocity(Entity entity) {
        if (entity == null) {
            return Vec3.ZERO;
        }
        Vec3 current = entity.getDeltaMovement();
        if (current.lengthSqr() > 1.0E-6D) {
            return current;
        }
        CompoundTag data = entity.getPersistentData();
        Vec3 stored = new Vec3(data.getDouble("x_power"), data.getDouble("y_power"), data.getDouble("z_power"));
        return stored.lengthSqr() > 1.0E-6D ? stored : Vec3.ZERO;
    }

    private static boolean isProjectileOwnedBy(Entity projectile, LivingEntity npc) {
        if (projectile == null || npc == null) {
            return false;
        }
        if (projectile instanceof Projectile mcProjectile && mcProjectile.getOwner() == npc) {
            return true;
        }
        LivingEntity owner = projectileOwnerLiving(npc.level(), projectile);
        if (owner == npc) {
            return true;
        }
        return npc.getStringUUID().equals(firstOwnerUuid(projectile.getPersistentData()));
    }

    private static boolean isOwnedHeldChargeStartupProjectile(Entity projectile, LivingEntity owner) {
        if (projectile == null || owner == null) {
            return false;
        }
        boolean projectileLike = projectile instanceof Projectile
                || projectile instanceof BloodShardEntity
                || projectile.getType().is(RANGED_AMMO)
                || isScriptedProjectileLike(projectile);
        return NpcMartialProfile.shouldIgnoreProjectileFromHeldChargeOwner(
                projectile instanceof BloodShardEntity, projectileLike, owner.getPersistentData(), owner.tickCount);
    }

    private static LivingEntity projectileOwnerLiving(LevelAccessor world, Entity projectile) {
        if (projectile instanceof Projectile mcProjectile && mcProjectile.getOwner() instanceof LivingEntity living) {
            return living;
        }
        LivingEntity resolved = DomainAddonUtils.resolveOwnerEntity(world, projectile);
        if (resolved != null) {
            return resolved;
        }
        Entity owner = forcedHostileOwner(world, projectile);
        return owner != projectile && owner instanceof LivingEntity living ? living : null;
    }

    private static String firstOwnerUuid(CompoundTag data) {
        if (data == null) {
            return "";
        }
        String ownerUuid = data.getString("OWNER_UUID");
        if (ownerUuid != null && !ownerUuid.isEmpty()) {
            return ownerUuid;
        }
        ownerUuid = data.getString("OwnerUUID");
        if (ownerUuid != null && !ownerUuid.isEmpty()) {
            return ownerUuid;
        }
        ownerUuid = data.getString("owner_uuid");
        return ownerUuid == null ? "" : ownerUuid;
    }

    private static void playNpcDodgeFeedback(ServerLevel level, LivingEntity npc, Vec3 direction) {
        BlockPos pos = npc.blockPosition();
        level.playSound(null, pos, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.65F, 1.35F);
        level.sendParticles(ParticleTypes.CLOUD, npc.getX(), npc.getY() + 0.12D, npc.getZ(),
                7, 0.16D, 0.05D, 0.16D, 0.02D);
        String animation = Math.abs(direction.x) > Math.abs(direction.z)
                ? (direction.x >= 0.0D ? "dodge_r" : "dodge_l")
                : "dodge_b";
        ComboHandler.playNamedEntityAnimation(level, npc, animation, true);
        npc.getPersistentData().putLong(ComboConstants.KEY_ANIMATION_CLEAR_TICK,
                level.getGameTime() + AnimationTiming.stopDelayTicks(animation, 12));
    }

    private static void refreshOriginalAiTargetState(LivingEntity npc, LivingEntity target, CompoundTag data) {
        if (npc == null || target == null || data == null) {
            return;
        }
        if (isForcedHostilityActive(data, npc.level().getGameTime())) {
            data.putDouble("cnt_target", Math.max(data.getDouble("cnt_target"), 12.0D));
            if (npc instanceof Mob mob && mob.getTarget() != target) {
                mob.setTarget(target);
            }
        }
    }

    private static void maintainCombatFootwork(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (!(npc instanceof Mob mob) || target == null || !target.isAlive()) {
            return;
        }
        if (data.getBoolean(KEY_TECH_ACTIVE) || data.getDouble("skill") != 0.0D
                || isGuarding(npc) || isBusyMartialState(data) || isMartialSuppressed(data)) {
            return;
        }
        if (tick < data.getLong(KEY_NEXT_FOOTWORK_TICK)) {
            return;
        }
        data.putLong(KEY_NEXT_FOOTWORK_TICK, tick + 3L);

        Vec3 away = flat(npc.position().subtract(target.position()));
        if (away.lengthSqr() < 1.0E-5D) {
            away = flat(npc.getLookAngle().scale(-1.0D));
        }
        if (away.lengthSqr() < 1.0E-5D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        away = away.normalize();
        Vec3 lateral = new Vec3(-away.z, 0.0D, away.x);
        int strafeSign = data.getInt(KEY_STRAFE_SIGN);
        if (strafeSign == 0 || npc.getRandom().nextInt(18) == 0) {
            strafeSign = npc.getRandom().nextBoolean() ? 1 : -1;
            data.putInt(KEY_STRAFE_SIGN, strafeSign);
        }
        lateral = lateral.scale(strafeSign);

        updateStuckCounter(npc, data, distance);
        int stuckTicks = data.getInt(KEY_STUCK_TICKS);
        double speed = footworkSpeed(npc);
        boolean rangedFootwork = prefersRangedFootwork(npc);
        double preferredRange = rangedFootwork ? preferredRangedFootworkRange(npc, target, data, distance) : 0.0D;

        if (distance < 1.45D) {
            mob.getNavigation().stop();
            Vec3 current = npc.getDeltaMovement();
            Vec3 push = away.scale(0.34D).add(lateral.scale(0.18D));
            npc.setDeltaMovement(push.x, Math.max(current.y, 0.03D), push.z);
            npc.hasImpulse = true;
            npc.hurtMarked = true;
            return;
        }

        if (tryStuckRecoveryImpulse(npc, data, away, lateral, stuckTicks, distance)) {
            return;
        }

        if (rangedFootwork && distance > 2.2D && distance <= SKILL_MAX_RANGE + 8.0D) {
            boolean lineOfSight = npc.hasLineOfSight(target);
            boolean pressured = isActiveThreatForNpcDefense(target) && distance < 9.0D;
            double minRange = preferredRange - (pressured ? 0.5D : 1.4D);
            double maxRange = preferredRange + (pressured ? 4.4D : 3.0D);
            if (!lineOfSight || stuckTicks > 8) {
                mob.getNavigation().moveTo(target, speed + 0.08D);
                return;
            }
            if (distance < minRange || distance > maxRange) {
                Vec3 desired = target.position()
                        .add(away.scale(preferredRange))
                        .add(lateral.scale(stuckTicks > 4 ? 2.4D : 1.35D));
                mob.getNavigation().moveTo(desired.x, target.getY(), desired.z, speed + 0.05D);
                return;
            }
            Vec3 desired = npc.position()
                    .add(lateral.scale(pressured ? 2.2D : 1.55D))
                    .add(away.scale(pressured ? 0.85D : 0.25D));
            mob.getNavigation().moveTo(desired.x, target.getY(), desired.z, speed);
            return;
        }

        if (distance <= CLOSE_RANGE) {
            Vec3 desired = target.position()
                    .add(away.scale(IDEAL_MELEE_RANGE))
                    .add(lateral.scale(stuckTicks > 4 ? 2.0D : 1.15D));
            mob.getNavigation().moveTo(desired.x, target.getY(), desired.z, speed);
            return;
        }

        if (distance < SKILL_MIN_RANGE || stuckTicks > 6) {
            Vec3 desired = target.position()
                    .add(away.scale(Math.min(distance - 0.65D, 3.4D)))
                    .add(lateral.scale(stuckTicks > 6 ? 3.0D : 1.7D));
            mob.getNavigation().moveTo(desired.x, target.getY(), desired.z, speed + 0.05D);
            return;
        }

        mob.getNavigation().moveTo(target, speed + 0.08D);
    }

    private static boolean tryStuckRecoveryImpulse(LivingEntity npc, CompoundTag data, Vec3 away, Vec3 lateral,
            int stuckTicks, double distance) {
        if (!NpcMartialProfile.shouldUseStuckRecoveryImpulse(stuckTicks, distance, npc.onGround())) {
            return false;
        }
        double horizontal = NpcMartialProfile.stuckRecoveryHorizontalImpulse(stuckTicks, isEliteNpc(npc));
        if (horizontal <= 0.0D) {
            return false;
        }
        Vec3 forwardBias = distance > SKILL_MIN_RANGE ? away.scale(-0.35D) : away.scale(0.35D);
        Vec3 direction = lateral.scale(0.7D).add(forwardBias);
        if (direction.lengthSqr() < 1.0E-5D) {
            return false;
        }
        direction = direction.normalize().scale(horizontal);
        Vec3 current = npc.getDeltaMovement();
        npc.setDeltaMovement(direction.x, Math.max(current.y, 0.18D), direction.z);
        npc.hasImpulse = true;
        npc.hurtMarked = true;
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        data.putInt(KEY_STUCK_TICKS, Math.max(5, stuckTicks - 6));
        return true;
    }

    private static boolean prefersRangedFootwork(LivingEntity npc) {
        if (npc == null) {
            return false;
        }
        return isBloodManipulationNpc(npc)
                || isGojoNpc(npc)
                || NpcTechniqueCatalog.forEntityId(entityId(npc)).present();
    }

    private static double preferredRangedFootworkRange(LivingEntity npc, LivingEntity target,
            CompoundTag data, double distance) {
        double preferred;
        NpcTechniqueCatalog.Profile profile = NpcTechniqueCatalog.forEntityId(entityId(npc));
        if (isGojoNpc(npc)) {
            preferred = 10.5D;
        } else if (isBloodManipulationNpc(npc)) {
            preferred = 13.5D;
        } else if (profile.present()) {
            preferred = profile.idealRange();
        } else {
            preferred = Math.max(SKILL_MIN_RANGE, Math.min(14.0D, distance));
        }

        boolean selfLowHp = npc.getMaxHealth() > 0.0F
                && npc.getHealth() / npc.getMaxHealth() <= 0.35D;
        boolean targetLowHp = target != null && target.getMaxHealth() > 0.0F
                && target.getHealth() / target.getMaxHealth() <= 0.30D;
        boolean targetThreatening = isActiveThreatForNpcDefense(target);
        int stuckTicks = data != null ? data.getInt(KEY_STUCK_TICKS) : 0;

        if (selfLowHp || targetThreatening) {
            preferred += 2.5D;
        }
        if (targetLowHp) {
            preferred -= 1.5D;
        }
        if (stuckTicks > 6) {
            preferred -= 2.0D;
        }
        if (isEliteNpc(npc) || combatGrade(npc) >= 3) {
            preferred += 0.75D;
        }
        return Math.max(SKILL_MIN_RANGE + 0.75D, Math.min(24.0D, preferred));
    }

    private static void updateStuckCounter(LivingEntity npc, CompoundTag data, double distance) {
        double lastX = data.getDouble(KEY_LAST_POS_X);
        double lastZ = data.getDouble(KEY_LAST_POS_Z);
        double movedSqr = (npc.getX() - lastX) * (npc.getX() - lastX)
                + (npc.getZ() - lastZ) * (npc.getZ() - lastZ);
        data.putDouble(KEY_LAST_POS_X, npc.getX());
        data.putDouble(KEY_LAST_POS_Z, npc.getZ());
        if (distance > 2.2D && movedSqr < 0.0025D) {
            data.putInt(KEY_STUCK_TICKS, Math.min(40, data.getInt(KEY_STUCK_TICKS) + 1));
        } else {
            data.putInt(KEY_STUCK_TICKS, Math.max(0, data.getInt(KEY_STUCK_TICKS) - 2));
        }
    }

    private static double footworkSpeed(LivingEntity npc) {
        double base = npc.getAttributeValue(Attributes.MOVEMENT_SPEED);
        return Math.max(1.05D, Math.min(1.55D, 1.12D + base * 0.8D));
    }

    private static int npcDecisionChance(ServerLevel level, LivingEntity npc,
            net.minecraft.world.level.GameRules.Key<net.minecraft.world.level.GameRules.IntegerValue> rule,
            int fallback, int bonus) {
        int configured = AddonGameRules.clampedInt(level, rule, fallback, 0, 100);
        return NpcMartialProfile.decisionChance(configured, combatGrade(npc), isEliteNpc(npc), bonus,
                NPC_DECISION_CAP_PERCENT);
    }

    private static int npcDefenseReactionChance(ServerLevel level, LivingEntity npc,
            net.minecraft.world.level.GameRules.Key<net.minecraft.world.level.GameRules.IntegerValue> rule,
            int fallback, int bonus) {
        int configured = AddonGameRules.clampedInt(level, rule, fallback, 0, 100);
        return NpcMartialProfile.defenseReactionChance(configured, combatGrade(npc), isEliteNpc(npc),
                isEliteBossNpc(npc), bonus, NPC_DEFENSE_CAP_PERCENT);
    }

    private static int npcFastDefenseCadenceTicks(LivingEntity npc) {
        if (isEliteNpc(npc)) {
            return 3;
        }
        int grade = Math.max(0, combatGrade(npc));
        return grade >= 3 ? 3 : (grade >= 1 ? 4 : 5);
    }

    private static int npcProjectileScanCadenceTicks(LivingEntity npc) {
        if (isEliteNpc(npc)) {
            return 1;
        }
        int grade = Math.max(0, combatGrade(npc));
        return grade >= 3 ? 2 : (grade >= 1 ? 3 : 4);
    }

    private static int npcDodgeIframeTicks(ServerLevel level, LivingEntity npc) {
        int reflexLevel = MartialSkills.getLevel(npc, MartialSkills.Skill.DODGE_REFLEX);
        int configured = AddonGameRules.positiveInt(level, AddonGameRules.MARTIAL_DODGE_IFRAME_TICKS,
                ComboConstants.DODGE_IFRAME_TICKS);
        return NpcMartialProfile.dodgeIframeTicks(reflexLevel, combatGrade(npc), isEliteNpc(npc), configured);
    }

    private static boolean npcDefenseReady(CompoundTag data, long tick) {
        return data == null || tick >= npcDefenseCooldownUntil(data);
    }

    private static long npcDefenseCooldownUntil(CompoundTag data) {
        if (data == null) {
            return 0L;
        }
        return Math.max(Math.max(data.getLong(KEY_NPC_DEFENSE_COOLDOWN_UNTIL),
                        data.getLong(KEY_NPC_DODGE_COOLDOWN_UNTIL)),
                Math.max(data.getLong(ComboConstants.KEY_DODGE_COOLDOWN_UNTIL),
                        data.getLong(KEY_GUARD_NEXT_TICK)));
    }

    private static void setNpcDefenseCooldown(CompoundTag data, long untilTick) {
        if (data == null) {
            return;
        }
        data.putLong(KEY_NPC_DEFENSE_COOLDOWN_UNTIL, untilTick);
        data.putLong(KEY_NPC_DODGE_COOLDOWN_UNTIL, untilTick);
        data.putLong(ComboConstants.KEY_DODGE_COOLDOWN_UNTIL, untilTick);
        data.putLong(KEY_GUARD_NEXT_TICK, untilTick);
    }

    private static boolean startNpcGuard(ServerLevel level, LivingEntity npc, CompoundTag data, long tick) {
        if (level == null || npc == null) {
            return false;
        }
        StartGuardProcedure.execute(level, npc);
        if (!isGuarding(npc)) {
            return false;
        }
        setNpcDefenseCooldown(data, tick + npcDefenseCooldownTicks(level, npc));
        return true;
    }

    private static void setNpcDodgeIframe(CompoundTag data, LivingEntity npc, int iframeTicks) {
        if (data == null || npc == null) {
            return;
        }
        int safeTicks = Math.max(0, Math.min(iframeTicks, NPC_DODGE_IFRAME_SANITY_TICKS));
        if (safeTicks <= 0) {
            data.remove(ComboConstants.KEY_DODGE_IFRAME_UNTIL);
            return;
        }
        data.putLong(ComboConstants.KEY_DODGE_IFRAME_UNTIL, npc.tickCount + safeTicks);
    }

    public static void sanitizeNpcDodgeIframe(LivingEntity npc) {
        if (npc == null || npc instanceof Player) {
            return;
        }
        CompoundTag data = npc.getPersistentData();
        if (data == null) {
            return;
        }
        long iframeUntil = data.getLong(ComboConstants.KEY_DODGE_IFRAME_UNTIL);
        if (MartialSkills.getLevel(npc, MartialSkills.Skill.DODGE_REFLEX) <= 0 && iframeUntil > npc.tickCount) {
            data.remove(ComboConstants.KEY_DODGE_IFRAME_UNTIL);
            return;
        }
        if (iframeUntil > npc.tickCount + NPC_DODGE_IFRAME_SANITY_TICKS) {
            data.remove(ComboConstants.KEY_DODGE_IFRAME_UNTIL);
        }
    }

    private static int npcDefenseCooldownTicks(ServerLevel level, LivingEntity npc) {
        int configured = AddonGameRules.positiveInt(level, AddonGameRules.NPC_DODGE_COOLDOWN_TICKS, 24);
        return NpcMartialProfile.defenseCooldownTicks(configured, combatGrade(npc), isEliteNpc(npc),
                isEliteBossNpc(npc), MartialSkills.getLevel(npc, MartialSkills.Skill.DODGE_REFLEX),
                MartialSkills.getLevel(npc, MartialSkills.Skill.DODGE_CONDITIONING));
    }

    private static Vec3 flat(Vec3 vector) {
        if (vector == null) {
            return Vec3.ZERO;
        }
        return new Vec3(vector.x, 0.0D, vector.z);
    }

    private static boolean isFacing(LivingEntity defender, LivingEntity attacker, double threshold) {
        if (defender == null || attacker == null) {
            return false;
        }
        Vec3 toDefender = flat(defender.position().subtract(attacker.position()));
        Vec3 look = flat(attacker.getLookAngle());
        if (toDefender.lengthSqr() < 1.0E-5D || look.lengthSqr() < 1.0E-5D) {
            return true;
        }
        return look.normalize().dot(toDefender.normalize()) >= threshold;
    }

    private static boolean isBusyMartialState(CompoundTag data) {
        if (data == null) {
            return false;
        }
        ComboState state = ComboHandler.getState(data);
        return state != ComboState.IDLE && state != ComboState.LIGHT_CHAIN && state != ComboState.RECOVERY;
    }

    private static boolean isMartialSuppressed(CompoundTag data) {
        return data != null
                && (data.getBoolean("jjkbrp_grabbed")
                || data.getBoolean("jjkbrp_beatdown_locked")
                || data.getDouble("skill") <= -900.0D);
    }

    private static void prepareMartialIntent(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_GRAB_BEATDOWN_ENABLED)
                || !AddonGameRules.enabled(level, AddonGameRules.GRAB_ENABLED)
                || distance > CLOSE_RANGE || data.getDouble("skill") != 0.0D) {
            return;
        }
        if (AddonGameRules.enabled(level, AddonGameRules.NPC_DIRECT_MARTIAL_OPENERS_ENABLED)
                && tick >= data.getLong(KEY_NEXT_MARTIAL_TICK)
                && !isBusyMartialState(data)
                && !isMartialSuppressed(data)) {
            int beatdownChance = AddonGameRules.enabled(level, AddonGameRules.BEATDOWN_ENABLED)
                    && MartialSkills.beatdownChainUnlocked(npc)
                    ? npcBeatdownChance(level, npc, target, data, distance, false)
                    : 0;
            boolean preferBeatdown = beatdownChance > 0 && npc.getRandom().nextInt(100) < beatdownChance;
            int grabChance = preferBeatdown || !MartialSkills.grabUnlocked(npc) ? 0
                    : npcGrabChance(level, npc, data, distance);
            boolean attemptGrab = !preferBeatdown && grabChance > 0 && npc.getRandom().nextInt(100) < grabChance;
            if (preferBeatdown || attemptGrab) {
                data.putLong(KEY_NEXT_MARTIAL_TICK, tick + (preferBeatdown
                        ? npcBeatdownRecheckTicks(npc)
                        : npcGrabRecheckTicks(npc)));
                faceTarget(npc, target);
                if (ComboHandler.tryNpcMartialOpener(level, npc, target, preferBeatdown)) {
                    return;
                }
            } else {
                data.putLong(KEY_NEXT_MARTIAL_TICK, tick + npcGrabRecheckTicks(npc));
            }
        }
        if (tick < data.getLong(KEY_NEXT_MARTIAL_TICK)) {
            return;
        }
        int hitCount = data.getInt(ComboConstants.KEY_HIT_COUNT);
        if (hitCount < ComboConstants.GRAB_REQUIRED_HITS) {
            return;
        }
        int fullThreshold = AddonGameRules.martialBeatdownFullThreshold(level);
        boolean beatdownRoute = hitCount >= fullThreshold;
        int chance = beatdownRoute
                ? (AddonGameRules.enabled(level, AddonGameRules.BEATDOWN_ENABLED)
                && MartialSkills.beatdownChainUnlocked(npc)
                ? npcBeatdownChance(level, npc, target, data, distance, true) : 0)
                : (MartialSkills.grabUnlocked(npc) ? npcGrabChance(level, npc, data, distance) : 0);
        if (chance <= 0 || npc.getRandom().nextInt(100) >= chance) {
            data.putLong(KEY_NEXT_MARTIAL_TICK, tick + npcGrabRecheckTicks(npc));
            return;
        }
        faceTarget(npc, target);
        npc.setShiftKeyDown(true);
        data.putLong(KEY_MARTIAL_SNEAK_UNTIL, tick + 12L);
        data.putLong(KEY_NEXT_MARTIAL_TICK, tick + (beatdownRoute
                ? npcBeatdownRecheckTicks(npc)
                : npcGrabRecheckTicks(npc)));
    }

    private static int npcGrabChance(ServerLevel level, LivingEntity npc, CompoundTag data, double distance) {
        int configured = AddonGameRules.clampedInt(level, AddonGameRules.NPC_GRAB_CHANCE_PERCENT, 35, 0, 100);
        if (configured <= 0 || !MartialSkills.grabUnlocked(npc)) {
            return 0;
        }
        double combatTicks = Math.max(0.0D, data.getDouble("cnt_target"));
        double maxHealth = Math.max(1.0D, npc.getMaxHealth());
        double missingHealth = Math.max(0.0D, Math.min(1.0D, 1.0D - npc.getHealth() / maxHealth));
        if (combatTicks < 90.0D) {
            return 0;
        }

        int chance = 0;
        if (combatTicks >= 110.0D) {
            chance += 1;
        }
        if (combatTicks >= 240.0D) {
            chance += 2;
        }
        if (combatTicks >= 420.0D) {
            chance += 2;
        }
        if (combatTicks >= 700.0D) {
            chance += 3;
        }
        chance += Math.min(4, (int)Math.floor(missingHealth * 7.0D));
        chance += Math.min(3, combatGrade(npc));
        if (isEliteNpc(npc)) {
            chance += 1;
        }
        if (distance < 2.2D && combatTicks >= 180.0D) {
            chance += 2;
        }

        int cap = 2;
        if (combatTicks >= 240.0D) {
            cap += 3;
        }
        if (combatTicks >= 420.0D) {
            cap += 3;
        }
        if (combatTicks >= 700.0D) {
            cap += 4;
        }
        if (isEliteNpc(npc)) {
            cap += 2;
        }
        if (missingHealth >= 0.4D) {
            cap += 3;
        }
        return Math.max(0, Math.min(configured, Math.min(cap, chance)));
    }

    private static int npcBeatdownChance(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, double distance, boolean comboConfirmed) {
        int configured = AddonGameRules.clampedInt(level, AddonGameRules.NPC_BEATDOWN_CHANCE_PERCENT, 45, 0, 100);
        if (configured <= 0 || target == null || !target.isAlive() || !MartialSkills.beatdownChainUnlocked(npc)) {
            return 0;
        }
        double combatTicks = Math.max(0.0D, data.getDouble("cnt_target"));
        double maxHealth = Math.max(1.0D, npc.getMaxHealth());
        double missingHealth = Math.max(0.0D, Math.min(1.0D, 1.0D - npc.getHealth() / maxHealth));
        double targetHp = target.getMaxHealth() > 0.0F ? target.getHealth() / target.getMaxHealth() : 1.0D;
        boolean targetLowHp = targetHp <= 0.30D;
        if (combatTicks < (comboConfirmed ? 120.0D : 180.0D)) {
            return 0;
        }

        int chance = 0;
        if (combatTicks >= 220.0D) {
            chance += 1;
        }
        if (combatTicks >= 420.0D) {
            chance += 2;
        }
        if (combatTicks >= 720.0D) {
            chance += 4;
        }
        if (combatTicks >= 1100.0D) {
            chance += 3;
        }
        chance += Math.min(6, (int)Math.floor(missingHealth * 10.0D));
        if (targetLowHp) {
            chance += comboConfirmed ? 6 : 4;
        }
        chance += Math.min(4, combatGrade(npc));
        if (isEliteNpc(npc)) {
            chance += 2;
        }
        if (comboConfirmed) {
            chance += 3;
        }
        if (distance < 2.15D && combatTicks >= 300.0D) {
            chance += 2;
        }

        int cap = comboConfirmed ? 5 : 2;
        if (combatTicks >= 420.0D) {
            cap += comboConfirmed ? 4 : 2;
        }
        if (combatTicks >= 720.0D) {
            cap += comboConfirmed ? 5 : 3;
        }
        if (isEliteNpc(npc)) {
            cap += comboConfirmed ? 3 : 2;
        }
        if (targetLowHp) {
            cap += comboConfirmed ? 4 : 3;
        }
        if (missingHealth >= 0.45D) {
            cap += 3;
        }
        return Math.max(0, Math.min(configured, Math.min(cap, chance)));
    }

    private static int npcGrabRecheckTicks(LivingEntity npc) {
        // Grab is a setup tool: keep it well spaced (~9-13s) so it reads as a deliberate opening,
        // not a metronome. Elites recover a little faster.
        int extra = isEliteNpc(npc) ? 60 : 110;
        return NPC_GRAB_RECHECK_MIN_TICKS + extra + npc.getRandom().nextInt(80);
    }

    private static int npcLightChainRecheckTicks(LivingEntity npc) {
        // Basic melee should keep pressure visible, but still leave real gaps for player reactions
        // and for the utility brain to choose guard/dodge/techniques on subsequent decisions.
        int base = isEliteNpc(npc) ? 11 : 15;
        return base + npc.getRandom().nextInt(5);
    }

    private static int npcBeatdownRecheckTicks(LivingEntity npc) {
        // Beatdown is the flashy finisher: rare on purpose (~13-19s between attempts) so it stays a
        // highlight rather than the default close-range action.
        int extra = isEliteNpc(npc) ? 120 : 180;
        return NPC_BEATDOWN_RECHECK_MIN_TICKS + extra + npc.getRandom().nextInt(90);
    }

    private static void cancelTechniqueForMartial(LivingEntity npc, CompoundTag data) {
        if (npc == null || data == null) {
            return;
        }
        if (data.getBoolean(KEY_TECH_ACTIVE)) {
            clearTechniqueAdapter(npc, data);
        }
        data.putDouble("skill", 0.0D);
        data.putBoolean("PRESS_Z", false);
        data.remove(KEY_TECH_ACTIVE);
        data.remove(KEY_TECH_KIND);
        data.remove(KEY_TECH_SKILL);
        data.remove(KEY_TECH_RELEASE_TICK);
        data.remove(KEY_TECH_END_TICK);
        data.remove(KEY_TECH_CROUCH);
        data.remove(KEY_TECH_CROUCH_UNTIL);
        data.remove(KEY_TECH_OWNS_SNEAK);
        data.remove(KEY_TECH_OWNS_CURSED_EFFECT);
        data.remove(KEY_TECH_MIN_CNT6);
        data.remove(KEY_TECH_FIRED);
        npc.removeEffect((MobEffect) JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        npc.setShiftKeyDown(false);
    }

    private static void tickHeldTechnique(ServerLevel level, LivingEntity npc, CompoundTag data,
            LivingEntity target, long tick) {
        if (!data.getBoolean(KEY_TECH_ACTIVE)) {
            return;
        }
        long releaseTick = data.getLong(KEY_TECH_RELEASE_TICK);
        long endTick = data.getLong(KEY_TECH_END_TICK);
        long crouchUntil = data.getLong(KEY_TECH_CROUCH_UNTIL);
        int skill = data.getInt(KEY_TECH_SKILL);
        boolean stillHolding = tick < releaseTick;
        boolean fired = data.getBoolean(KEY_TECH_FIRED);
        double liveSkill = data.getDouble("skill");
        double minCnt6 = data.getDouble(KEY_TECH_MIN_CNT6);
        double effectiveCnt6 = Math.max(minCnt6, data.getDouble("cnt6"));
        boolean preservePostSpawnControl = NpcMartialProfile.preserveGojoPostSpawnControl(
                data.getInt(KEY_TECH_KIND) == KIND_GOJO, skill, data.getBoolean(KEY_TECH_CROUCH),
                effectiveCnt6);
        if (NpcMartialProfile.heldTechniqueEndedBeforeRelease(skill, liveSkill, stillHolding,
                preservePostSpawnControl)) {
            clearTechniqueAdapter(npc, data);
            return;
        }
        boolean postReleaseCrouchControlActive = NpcMartialProfile.keepPostReleaseCrouchControl(
                preservePostSpawnControl, data.getBoolean(KEY_TECH_OWNS_SNEAK),
                data.getBoolean(KEY_TECH_CROUCH), tick, crouchUntil);
        if (skill != 0 && liveSkill == 0.0D) {
            fired = true;
            data.putBoolean(KEY_TECH_FIRED, true);
        } else if (skill != 0 && !fired && liveSkill != 0.0D) {
            data.putBoolean(KEY_TECH_FIRED, false);
        }
        if (minCnt6 > 0.0D && tick < endTick && data.getDouble("cnt6") < minCnt6) {
            data.putDouble("cnt6", minCnt6);
        }
        boolean holdingInput = stillHolding && !fired;
        data.putBoolean("PRESS_Z", holdingInput);
        boolean crouchActive = false;
        if (data.getBoolean(KEY_TECH_OWNS_SNEAK)) {
            crouchActive = data.getBoolean(KEY_TECH_CROUCH)
                    && tick < Math.max(releaseTick, crouchUntil);
            npc.setShiftKeyDown(crouchActive);
        }
        if (target != null && target.isAlive()) {
            faceTarget(npc, target);
        }
        holdTechniqueMovement(level, npc, data, skill, crouchActive, holdingInput, tick);
        if (NpcMartialProfile.heldTechniqueShouldClearAfterTick(data.getDouble("skill"), stillHolding, tick,
                endTick, postReleaseCrouchControlActive)) {
            clearTechniqueAdapter(npc, data);
        }
    }

    private static void holdTechniqueMovement(ServerLevel level, LivingEntity npc, CompoundTag data,
            int skill, boolean crouchActive, boolean stillHolding, long tick) {
        if (npc == null || data == null || !data.getBoolean(KEY_TECH_ACTIVE)) {
            return;
        }
        boolean fullChargeBlueAim = skill == SKILL_GOJO_BLUE
                && data.getInt(KEY_TECH_KIND) == KIND_GOJO
                && data.getDouble(KEY_TECH_MIN_CNT6) >= 5.0D
                && crouchActive;
        boolean shouldLock = crouchActive || fullChargeBlueAim || stillHolding;
        if (!shouldLock) {
            return;
        }
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setAggressive(false);
        }
        npc.setSprinting(false);
        Vec3 current = npc.getDeltaMovement();
        npc.setDeltaMovement(0.0D, Math.min(0.0D, current.y), 0.0D);
        npc.hurtMarked = true;
        if (!npc.level().isClientSide()) {
            npc.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 4, 9, false, false));
        }
        data.putLong(KEY_NEXT_FOOTWORK_TICK, tick + 4L);
    }

    private static boolean tryPiercingBloodAdapter(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_PIERCING_BLOOD_ADAPTER_ENABLED)
                || !isBloodManipulationNpc(npc) || distance < SKILL_MIN_RANGE || distance > SKILL_MAX_RANGE
                || tick < data.getLong(KEY_NEXT_PB_TICK) || data.getDouble("skill") != 0.0D) {
            return false;
        }
        if (!LogicStartProcedure.execute(npc)) {
            return false;
        }
        if (!passPiercingBloodDecisionGate(level, npc, target, data, tick, distance)) {
            return false;
        }
        int crouchChance = npcPiercingBloodCrouchChance(level, npc, target, data, distance);
        boolean crouch = npc.getRandom().nextInt(100) < crouchChance;
        int holdTicks = npcPiercingBloodHoldTicks(level, npc, target, data, crouch, distance);
        faceTarget(npc, target);
        startHeldTechnique(npc, data, KIND_PIERCING_BLOOD, SKILL_PIERCING_BLOOD, holdTicks, crouch, tick);
        data.putLong(KEY_NEXT_PB_TICK, tick + Math.max(MIN_TECH_COOLDOWN_TICKS, holdTicks + 70L));
        return true;
    }

    private static int npcPiercingBloodHoldTicks(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, boolean crouch, double distance) {
        int configured = AddonGameRules.positiveInt(level, AddonGameRules.NPC_PIERCING_BLOOD_HOLD_TICKS, 70);
        boolean reworkEnabled = AddonGameRules.enabled(level, AddonGameRules.PIERCING_BLOOD_REWORK_ENABLED);
        int maxCharge = AddonGameRules.positiveInt(level, AddonGameRules.PIERCING_BLOOD_MAX_CHARGE_TICKS, 80);
        boolean lineOfSight = target != null && npc != null && npc.hasLineOfSight(target);
        boolean targetLowHp = target != null && target.getMaxHealth() > 0.0F
                && target.getHealth() / target.getMaxHealth() <= 0.30D;
        boolean selfLowHp = npc != null && npc.getMaxHealth() > 0.0F
                && npc.getHealth() / npc.getMaxHealth() <= 0.35D;
        boolean targetAttacking = isActiveThreatForNpcDefense(target);
        return NpcMartialProfile.piercingBloodHoldTicks(configured, crouch, reworkEnabled, maxCharge,
                distance, lineOfSight, targetLowHp, selfLowHp, targetAttacking, combatGrade(npc),
                isEliteNpc(npc), data != null ? data.getInt(KEY_STUCK_TICKS) : 0);
    }

    private static boolean passPiercingBloodDecisionGate(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        int chance = npcPiercingBloodDecisionChance(npc, target, data, distance);
        if (chance > 0 && npc.getRandom().nextInt(100) < chance) {
            return true;
        }
        if (data != null) {
            data.putLong(KEY_NEXT_PB_TICK, tick + (isEliteNpc(npc) ? 14L : 22L));
        }
        return false;
    }

    private static int npcPiercingBloodDecisionChance(LivingEntity npc, LivingEntity target,
            CompoundTag data, double distance) {
        int baseChance = distance > 12.0D ? 38 : 20;
        boolean lineOfSight = target != null && npc != null && npc.hasLineOfSight(target);
        boolean targetLowHp = target != null && target.getMaxHealth() > 0.0F
                && target.getHealth() / target.getMaxHealth() <= 0.30D;
        boolean selfLowHp = npc != null && npc.getMaxHealth() > 0.0F
                && npc.getHealth() / npc.getMaxHealth() <= 0.35D;
        boolean targetAttacking = isActiveThreatForNpcDefense(target);
        return NpcMartialProfile.piercingBloodDecisionChance(baseChance, distance, lineOfSight,
                targetLowHp, selfLowHp, targetAttacking, combatGrade(npc), isEliteNpc(npc),
                data != null ? data.getInt(KEY_STUCK_TICKS) : 0);
    }

    private static int npcPiercingBloodCrouchChance(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, double distance) {
        int configured = AddonGameRules.clampedInt(level,
                AddonGameRules.NPC_PIERCING_BLOOD_CROUCH_CHANCE_PERCENT, 55, 0, 100);
        boolean lineOfSight = target != null && npc != null && npc.hasLineOfSight(target);
        boolean targetLowHp = target != null && target.getMaxHealth() > 0.0F
                && target.getHealth() / target.getMaxHealth() <= 0.30D;
        boolean selfLowHp = npc != null && npc.getMaxHealth() > 0.0F
                && npc.getHealth() / npc.getMaxHealth() <= 0.35D;
        boolean targetAttacking = isActiveThreatForNpcDefense(target);
        return NpcMartialProfile.piercingBloodCrouchChance(configured, distance, lineOfSight,
                targetLowHp, selfLowHp, targetAttacking, combatGrade(npc), isEliteNpc(npc),
                data != null ? data.getInt(KEY_STUCK_TICKS) : 0);
    }

    private static boolean isActiveThreatForNpcDefense(LivingEntity target) {
        if (target == null) {
            return false;
        }
        CompoundTag targetData = target.getPersistentData();
        return NpcMartialProfile.physicalAttackThreat(targetData,
                ComboHandler.isRecentPhysicalAttack(target), target.tickCount)
                || NpcMartialProfile.activeSkillDamageThreat(targetData, target.tickCount);
    }

    private static boolean tryGojoAdapter(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_ADAPTER_ENABLED)
                || !isGojoNpc(npc) || tick < data.getLong(KEY_NEXT_GOJO_TICK)
                || data.getDouble("skill") != 0.0D || !LogicStartProcedure.execute(npc)) {
            return false;
        }
        if (tryGojoTacticalTeleport(level, npc, target, data, tick, distance)) {
            return true;
        }
        int chance = AddonGameRules.clampedInt(level, AddonGameRules.NPC_GOJO_DECISION_CHANCE_PERCENT, 25, 0, 100);
        if (chance <= 0 || npc.getRandom().nextInt(100) >= chance) {
            return false;
        }
        int holdTicks = AddonGameRules.positiveInt(level, AddonGameRules.NPC_GOJO_HOLD_TICKS, 55);
        int skill;
        boolean crouch = false;
        if (distance < 5.0D && npc.getRandom().nextInt(100) < 45) {
            skill = SKILL_GOJO_BLUE_PUNCH;
            holdTicks = Math.min(holdTicks, 12);
        } else if (shouldUseGojoDomain(npc, target) && npc.getRandom().nextInt(100) < 20) {
            skill = SKILL_GOJO_DOMAIN;
            holdTicks = Math.min(holdTicks, 12);
        } else {
            int roll = npc.getRandom().nextInt(100);
            if (roll < 42) {
                skill = SKILL_GOJO_RED;
                crouch = npc.getRandom().nextInt(100) < 28;
            } else if (roll < 82) {
                skill = SKILL_GOJO_BLUE;
                crouch = npc.getRandom().nextInt(100) < 45;
            } else {
                skill = SKILL_GOJO_PURPLE;
                holdTicks = Math.max(holdTicks, 70);
            }
        }
        startHeldTechnique(npc, data, KIND_GOJO, skill, holdTicks, crouch, tick, 0.0D,
                NpcMartialProfile.gojoPostReleaseCrouchTicks(skill, crouch));
        data.putLong(KEY_NEXT_GOJO_TICK, tick + Math.max(MIN_TECH_COOLDOWN_TICKS, holdTicks + 80L));
        return true;
    }

    private static boolean tryGojoTacticalTeleport(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (!AddonGameRules.gojoTeleport(npc)
                || !AddonGameRules.enabled(level, AddonGameRules.NPC_GOJO_TACTICAL_TELEPORT_ENABLED)
                || target == null || !target.isAlive()
                || tick < data.getLong(KEY_NEXT_GOJO_TELEPORT_TICK)) {
            return false;
        }
        int stuckTicks = data.getInt(KEY_STUCK_TICKS);
        boolean spacingBad = distance < 2.35D || distance > 17.0D;
        boolean stuck = stuckTicks > 5;
        boolean rangedSetup = distance >= SKILL_MIN_RANGE && distance <= SKILL_MAX_RANGE
                && npc.getRandom().nextInt(100) < 18;
        if (!spacingBad && !stuck && !rangedSetup) {
            return false;
        }
        int chance = npcDecisionChance(level, npc, AddonGameRules.NPC_GOJO_TELEPORT_CHANCE_PERCENT, 55,
                stuck ? 20 : (spacingBad ? 12 : 0));
        if (chance <= 0 || npc.getRandom().nextInt(100) >= chance) {
            data.putLong(KEY_NEXT_GOJO_TELEPORT_TICK, tick + 16L);
            return false;
        }

        Vec3 destination = findGojoNpcTeleportTarget(level, npc, target, distance);
        if (destination == null) {
            data.putLong(KEY_NEXT_GOJO_TELEPORT_TICK, tick + 18L);
            return false;
        }
        Vec3 source = npc.position().add(0.0D, npc.getBbHeight() * 0.5D, 0.0D);
        Vec3 arrival = destination.add(0.0D, npc.getBbHeight() * 0.5D, 0.0D);
        spawnGojoNpcTeleportBurst(level, source, false);
        npc.teleportTo(destination.x, destination.y, destination.z);
        npc.setDeltaMovement(Vec3.ZERO);
        npc.hurtMarked = true;
        if (npc instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        faceTarget(npc, target);
        spawnGojoNpcTeleportBurst(level, arrival, true);
        int cooldown = AddonGameRules.positiveInt(level, AddonGameRules.GOJO_TELEPORT_COOLDOWN_TICKS, 60);
        data.putLong(KEY_NEXT_GOJO_TELEPORT_TICK, tick + Math.max(24, cooldown));
        data.putLong(KEY_NEXT_GOJO_TICK, Math.max(data.getLong(KEY_NEXT_GOJO_TICK), tick + 10L));
        return true;
    }

    private static Vec3 findGojoNpcTeleportTarget(ServerLevel level, LivingEntity npc, LivingEntity target,
            double currentDistance) {
        double range = Math.max(1.0D, AddonGameRules.intValue(level, AddonGameRules.GOJO_TELEPORT_RANGE_BLOCKS, 18));
        Vec3 targetLook = flat(target.getLookAngle());
        if (targetLook.lengthSqr() < 1.0E-6D) {
            targetLook = flat(target.position().subtract(npc.position()));
        }
        if (targetLook.lengthSqr() < 1.0E-6D) {
            targetLook = new Vec3(1.0D, 0.0D, 0.0D);
        }
        targetLook = targetLook.normalize();
        Vec3 behind = targetLook.scale(-1.0D);
        Vec3 lateral = new Vec3(-targetLook.z, 0.0D, targetLook.x);
        double desiredRadius = currentDistance < 3.0D ? 5.4D : 7.2D;
        for (int i = 0; i < 18; i++) {
            double turn = (i == 0 ? 0.0D : ((i % 2 == 0 ? 1.0D : -1.0D) * (0.35D + 0.22D * i)));
            Vec3 direction = behind.scale(Math.cos(turn)).add(lateral.scale(Math.sin(turn)));
            if (direction.lengthSqr() < 1.0E-6D) {
                continue;
            }
            direction = direction.normalize();
            double radius = desiredRadius + (i / 6) * 1.35D;
            Vec3 raw = target.position().add(direction.scale(radius));
            if (raw.distanceTo(npc.position()) > range + 1.0D) {
                continue;
            }
            Vec3 safe = findSafeStandNear(level, npc, raw);
            if (safe != null && safe.distanceTo(target.position()) >= 2.8D) {
                return safe;
            }
        }
        return null;
    }

    private static Vec3 findSafeStandNear(ServerLevel level, LivingEntity entity, Vec3 desired) {
        if (level == null || entity == null || desired == null) {
            return null;
        }
        BlockPos base = BlockPos.containing(desired.x, desired.y, desired.z);
        for (int yOff = 2; yOff >= -4; yOff--) {
            for (int radius = 0; radius <= 2; radius++) {
                for (int xOff = -radius; xOff <= radius; xOff++) {
                    for (int zOff = -radius; zOff <= radius; zOff++) {
                        if (Math.max(Math.abs(xOff), Math.abs(zOff)) != radius) {
                            continue;
                        }
                        BlockPos feet = base.offset(xOff, yOff, zOff);
                        if (isSafeStandPos(level, entity, feet)) {
                            return new Vec3(feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D);
                        }
                    }
                }
            }
        }
        return null;
    }

    private static boolean isSafeStandPos(ServerLevel level, LivingEntity entity, BlockPos feet) {
        BlockPos head = feet.above();
        BlockPos below = feet.below();
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                || !level.getBlockState(head).getCollisionShape(level, head).isEmpty()) {
            return false;
        }
        if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()
                && level.getFluidState(below).isEmpty()) {
            return false;
        }
        AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(
                feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D);
        return level.noCollision(entity, box);
    }

    private static void spawnGojoNpcTeleportBurst(ServerLevel level, Vec3 pos, boolean arrival) {
        if (level == null || pos == null) {
            return;
        }
        level.playSound(null, BlockPos.containing(pos), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE,
                arrival ? 1.15F : 0.85F, arrival ? 1.35F : 1.65F);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y, pos.z,
                arrival ? 42 : 28, 0.58D, 0.72D, 0.58D, 0.1D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y, pos.z,
                arrival ? 30 : 18, 0.42D, 0.55D, 0.42D, 0.14D);
        if (arrival) {
            level.sendParticles(ParticleTypes.FLASH, pos.x, pos.y, pos.z, 1,
                    0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private static boolean shouldUseGojoDomain(LivingEntity npc, LivingEntity target) {
        if (target == null) {
            return false;
        }
        return DomainAddonUtils.hasActiveDomainExpansion(target)
                || npc.getPersistentData().getDouble("cnt_target") > 520.0D;
    }

    private static void startHeldTechnique(LivingEntity npc, CompoundTag data, int kind, int skill,
            int holdTicks, boolean crouch, long tick) {
        startHeldTechnique(npc, data, kind, skill, holdTicks, crouch, tick, 0.0D, 0);
    }

    private static void startHeldTechnique(LivingEntity npc, CompoundTag data, int kind, int skill,
            int holdTicks, boolean crouch, long tick, double initialCnt6, int postReleaseCrouchTicks) {
        ResetCounterProcedure.execute(npc);
        int safeHoldTicks = Math.max(1, holdTicks);
        data.putBoolean(KEY_TECH_ACTIVE, true);
        data.putInt(KEY_TECH_KIND, kind);
        data.putInt(KEY_TECH_SKILL, skill);
        data.putLong(KEY_TECH_RELEASE_TICK, tick + safeHoldTicks);
        data.putLong(KEY_TECH_END_TICK, tick + Math.max(20, safeHoldTicks + 90));
        data.putBoolean(KEY_TECH_CROUCH, crouch);
        data.putLong(KEY_TECH_CROUCH_UNTIL, tick + safeHoldTicks + Math.max(0, postReleaseCrouchTicks));
        data.putBoolean(KEY_TECH_OWNS_SNEAK, crouch);
        data.putDouble("skill", skill);
        data.putBoolean("PRESS_Z", true);
        data.putBoolean(KEY_TECH_FIRED, false);
        data.putDouble("cnt1", 0.0D);
        data.putDouble("cnt2", 0.0D);
        data.putDouble("cnt3", 0.0D);
        data.putDouble("cnt6", Math.max(0.0D, initialCnt6));
        data.putDouble(KEY_TECH_MIN_CNT6, Math.max(0.0D, initialCnt6));
        npc.setShiftKeyDown(crouch);
        if (!npc.level().isClientSide()) {
            npc.addEffect(new MobEffectInstance((MobEffect) JujutsucraftModMobEffects.CURSED_TECHNIQUE.get(),
                    Integer.MAX_VALUE, 0, false, false));
            data.putBoolean(KEY_TECH_OWNS_CURSED_EFFECT, true);
        }
    }

    private static void clearTechniqueAdapter(LivingEntity npc, CompoundTag data) {
        int kind = data.getInt(KEY_TECH_KIND);
        boolean ownsCursedEffect = data.getBoolean(KEY_TECH_OWNS_CURSED_EFFECT);
        data.remove(KEY_TECH_ACTIVE);
        data.remove(KEY_TECH_KIND);
        data.remove(KEY_TECH_SKILL);
        data.remove(KEY_TECH_RELEASE_TICK);
        data.remove(KEY_TECH_END_TICK);
        data.remove(KEY_TECH_CROUCH);
        data.remove(KEY_TECH_CROUCH_UNTIL);
        data.remove(KEY_TECH_OWNS_SNEAK);
        data.remove(KEY_TECH_OWNS_CURSED_EFFECT);
        data.remove(KEY_TECH_MIN_CNT6);
        data.remove(KEY_TECH_FIRED);
        if (kind == KIND_GOJO || kind == KIND_PIERCING_BLOOD || kind == KIND_YUTA) {
            data.putDouble("skill", 0.0D);
            data.putBoolean("PRESS_Z", false);
        }
        if (ownsCursedEffect) {
            npc.removeEffect((MobEffect) JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        }
        npc.setShiftKeyDown(false);
    }

    /**
     * Generic base-mod technique lever for the small set of original AI procedures that explicitly
     * read {@code UseCursedTechnique}. Other CT NPCs keep their base AI timing or use a dedicated
     * addon adapter; returning success for unsupported AI would make the utility brain commit to a
     * cast that never actually happens.
     */
    private static boolean triggerGenericTechnique(ServerLevel level, LivingEntity npc, LivingEntity target,
            CompoundTag data, long tick, double distance) {
        if (!AddonGameRules.enabled(level, AddonGameRules.NPC_GENERIC_TECHNIQUE_ADAPTER_ENABLED)
                || !supportsGenericTechniqueLever(npc)
                || data.getDouble("skill") != 0.0D || data.getBoolean(KEY_TECH_ACTIVE)
                || isBusyMartialState(data) || isMartialSuppressed(data)
                || !LogicStartProcedure.execute(npc)) {
            return false;
        }
        faceTarget(npc, target);
        // Nudge the base AI to cast on its next decision instead of rolling random, and clear the
        // short combat cooldown that would otherwise gate the base roll. cnt_x is pushed past the
        // base threshold so the very next base tick enters its technique-selection block.
        data.putBoolean("UseCursedTechnique", true);
        data.putDouble("cnt_x", Math.max(data.getDouble("cnt_x"), 11.0D));
        npc.removeEffect((MobEffect) JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get());
        // Re-check cadence: don't spam the lever. Scales a little tighter for elites.
        NpcTechniqueCatalog.Profile profile = NpcTechniqueCatalog.forEntityId(entityId(npc));
        int recheck = profile.recheckTicks(isEliteNpc(npc)) + npc.getRandom().nextInt(24);
        data.putLong(KEY_NEXT_GENERIC_TECH_TICK, tick + recheck);
        return true;
    }

    private static boolean supportsGenericTechniqueLever(LivingEntity npc) {
        if (npc == null) {
            return false;
        }
        String id = entityId(npc);
        // Exclude obvious non-CT melee mobs / animals / summons that still pass the humanoid gate.
        if (id.contains("rabbit") || id.contains("toad") || id.contains("divine_dog")
                || id.contains("nue") || id.contains("great_serpent") || id.contains("elephant")
                || id.contains("shikigami") || id.contains("rika") || id.contains("panda")) {
            return false;
        }
        return NpcTechniqueCatalog.supportsBaseTechniqueLever(id);
    }

    private static boolean isBloodManipulationNpc(LivingEntity npc) {
        String id = entityId(npc);
        return id.contains("choso") || id.contains("itadori") || id.contains("yuji")
                || id.contains("noritoshi") || id.contains("kamo");
    }

    private static boolean isGojoNpc(LivingEntity npc) {
        return entityId(npc).contains("gojo");
    }

    private static boolean isYutaNpc(LivingEntity npc) {
        return npc instanceof OkkotsuYutaEntity
                || npc instanceof OkkotsuYutaCullingGameEntity
                || entityId(npc).contains("okkotsu")
                || entityId(npc).contains("yuta");
    }

    private static String entityId(LivingEntity entity) {
        return entityTypeId(entity);
    }

    private static String entityTypeId(Entity entity) {
        ResourceLocation id = entity == null ? null : ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return id == null ? "" : id.toString().toLowerCase(Locale.ROOT);
    }

    private static boolean isProjectileEntityId(String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        return id.contains("projectile")
                || id.contains("bullet")
                || id.contains("flame_arrow")
                || id.contains("body_repel")
                || id.contains("pure_love_cannon")
                || id.endsWith(":red")
                || id.endsWith(":blue")
                || id.endsWith(":purple")
                || id.contains("ball")
                || id.contains("cannon")
                || id.contains("slash")
                || id.contains("arrow")
                || id.contains("meteor")
                || id.contains("rock_fragment")
                || id.contains("liquid_metal")
                || id.contains("wooden_spear")
                || id.contains("ice_spear")
                || id.contains("eye_ranta")
                || id.contains("skull")
                || id.contains("impact_wave")
                || id.contains("thunder_impact")
                || id.contains("uzumaki")
                || id.contains("crystal")
                || id.contains("guillotine")
                || id.contains("scissors");
    }

    private record ProjectileThreat(Entity entity, double ticksToImpact, double distanceSqr, Vec3 approach) {
    }
}
