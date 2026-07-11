package net.mcreator.jujutsucraft.addon;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.mcreator.jujutsucraft.addon.combat.ComboConstants;
import net.mcreator.jujutsucraft.addon.combat.BeatdownClashSystem;
import net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Runtime gamerule registry and safe access helpers for addon behavior.
 *
 * <p>Mixins are loaded before a world exists, so gamerules cannot decide whether a mixin is
 * applied. They decide whether the injected behavior runs, and whether numeric addon constants are
 * scaled at runtime.</p>
 */
public final class AddonGameRules {
    public enum RuleKind {
        BOOLEAN,
        INTEGER
    }

    public record RuleSnapshot(String id, String fieldName, String tabId, String tabName, int tabOrder, String label, String description, RuleKind kind, String value, String defaultValue) {
    }

    private record RuleHandle(String id, String fieldName, String tabId, String tabName, int tabOrder, String label, String description, GameRules.Key<?> key) {
    }

    private static volatile List<RuleHandle> cachedRuleHandles;
    private static volatile Map<String, RuleHandle> cachedRuleHandleById;
    private static volatile Map<String, String> clientSyncedValues = Collections.emptyMap();
    private static final int MARTIAL_SUKUNA_CLUSTER_MAX_HITS_CAP = 8;
    private static final String MIGRATION_DATA_ID = "jjkbrp_addon_gamerule_migrations";
    private static final int GAMERULE_MIGRATION_VERSION = 7;

    private AddonGameRules() {
    }

    public static final GameRules.Key<GameRules.BooleanValue> ADDON_ENABLED = bool("jjkbrpAddonEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> GOJO_ENABLED = bool("jjkbrpGojoEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> GOJO_RED_ENABLED = bool("jjkbrpGojoRedEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> GOJO_BLUE_ENABLED = bool("jjkbrpGojoBlueEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> GOJO_PURPLE_FUSION_ENABLED = bool("jjkbrpGojoPurpleFusionEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> INFINITY_CRUSHER_ENABLED = bool("jjkbrpInfinityCrusherEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> GOJO_TELEPORT_ENABLED = bool("jjkbrpGojoTeleportEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> GOJO_RANK_DAMAGE_SCALING_ENABLED = bool("jjkbrpGojoRankDamageScalingEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_ENABLED = bool("jjkbrpBlackFlashEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_TIMING_ENABLED = bool("jjkbrpBlackFlashTimingEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_FLOW_ENABLED = bool("jjkbrpBlackFlashFlowEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_MASTERY_ENABLED = bool("jjkbrpBlackFlashMasteryEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_BLESSING_ENABLED = bool("jjkbrpBlackFlashBlessingEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_IMPACT_FRAMES_ENABLED = bool("jjkbrpBlackFlashImpactFramesEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_IMPACT_SOUNDS_ENABLED = bool("jjkbrpBlackFlashImpactSoundsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_REQUIRE_CURSED_ENERGY_ENABLED = bool("jjkbrpBlackFlashRequireCursedEnergyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_HEAVENLY_RESTRICTION_BLOCK_ENABLED = bool("jjkbrpBlackFlashHeavenlyRestrictionBlockEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_ENABLED = bool("jjkbrpDomainMasteryEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_FORMS_ENABLED = bool("jjkbrpDomainFormsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_COST_RULES_ENABLED = bool("jjkbrpDomainCostRulesEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_RADIUS_RULES_ENABLED = bool("jjkbrpDomainRadiusRulesEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_DURATION_RULES_ENABLED = bool("jjkbrpDomainDurationRulesEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_PROPERTY_EFFECTS_ENABLED = bool("jjkbrpDomainPropertyEffectsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_CE_DRAIN_PROPERTY_ENABLED = bool("jjkbrpDomainMasteryCeDrainPropertyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_BF_CHANCE_PROPERTY_ENABLED = bool("jjkbrpDomainMasteryBfChancePropertyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_RCT_HEAL_PROPERTY_ENABLED = bool("jjkbrpDomainMasteryRctHealPropertyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_BLIND_PROPERTY_ENABLED = bool("jjkbrpDomainMasteryBlindPropertyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_SLOW_PROPERTY_ENABLED = bool("jjkbrpDomainMasterySlowPropertyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_DURATION_PROPERTY_ENABLED = bool("jjkbrpDomainMasteryDurationPropertyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_RADIUS_PROPERTY_ENABLED = bool("jjkbrpDomainMasteryRadiusPropertyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_BARRIER_POWER_PROPERTY_ENABLED = bool("jjkbrpDomainMasteryBarrierPowerPropertyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_BARRIER_REFINEMENT_PROPERTY_ENABLED = bool("jjkbrpDomainMasteryBarrierRefinementPropertyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_MASTERY_CLEAVE_COVENANT_ENABLED = bool("jjkbrpDomainMasteryCleaveCovenantEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_BARRIER_FIXES_ENABLED = bool("jjkbrpDomainBarrierFixesEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_OPEN_VFX_ENABLED = bool("jjkbrpDomainOpenVfxEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_LEASH_HUD_ENABLED = bool("jjkbrpDomainLeashHudEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_CLASH_ENABLED = bool("jjkbrpDomainClashEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_CLASH_XP_ENABLED = bool("jjkbrpDomainClashXpEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOMAIN_CLASH_HUD_ENABLED = bool("jjkbrpDomainClashHudEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> SUKUNA_INCOMPLETE_SUREHIT_ENABLED = bool("jjkbrpSukunaIncompleteSurehitEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> SUKUNA_FUGA_REWARD_ENABLED = bool("jjkbrpSukunaFugaRewardEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> SUKUNA_FUGA_COOLDOWN_BYPASS_ENABLED = bool("jjkbrpSukunaFugaCooldownBypassEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> SUKUNA_STALE_STATE_FIX_ENABLED = bool("jjkbrpSukunaStaleStateFixEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> SUKUNA_CLEAVE_COVENANT_SHRINE_GATE_ENABLED = bool("jjkbrpSukunaCleaveCovenantShrineGateEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> LIMB_SYSTEM_ENABLED = bool("jjkbrpLimbSystemEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_SEVERING_ENABLED = bool("jjkbrpLimbSeveringEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_NPC_SEVERING_ENABLED = bool("jjkbrpLimbNpcSeveringEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_DEBUFFS_ENABLED = bool("jjkbrpLimbDebuffsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_NPC_ITEM_DROPS_ENABLED = bool("jjkbrpLimbNpcItemDropsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_REGENERATION_ENABLED = bool("jjkbrpLimbRegenerationEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_HEAL_REGROW_ENABLED = bool("jjkbrpLimbHealRegrowEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_EXTERNAL_RCT_REGROW_ENABLED = bool("jjkbrpLimbExternalRctRegrowEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_HR_SELF_REGROW_BLOCK_ENABLED = bool("jjkbrpLimbHrSelfRegrowBlockEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_CURSE_RCT_REGROW_BLOCK_ENABLED = bool("jjkbrpLimbCurseRctRegrowBlockEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_DROPS_ENABLED = bool("jjkbrpLimbDropsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NEAR_DEATH_ENABLED = bool("jjkbrpNearDeathEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NEAR_DEATH_VITAL_SEVER_ENABLED = bool("jjkbrpNearDeathVitalSeverEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> RCT_LEVEL3_ENABLED = bool("jjkbrpRctLevel3Enabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> RCT_AWAKENING_CUTSCENE_ENABLED = bool("jjkbrpRctAwakeningCutsceneEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> YUTA_COPY_SYSTEM_ENABLED = bool("jjkbrpYutaCopySystemEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> YUTA_LIMB_COPY_ENABLED = bool("jjkbrpYutaLimbCopyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> YUTA_MOB_COPY_ENABLED = bool("jjkbrpYutaMobCopyEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> YUTA_FAKE_PLAYER_ENABLED = bool("jjkbrpYutaFakePlayerEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> YUTA_DOMAIN_SWORD_ENABLED = bool("jjkbrpYutaDomainSwordEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> YUTA_SUREHIT_CHANGE_COST_ENABLED = bool("jjkbrpYutaSurehitChangeCostEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> YUTA_SUREHIT_SHRINE_VFX_ENABLED = bool("jjkbrpYutaSurehitShrineVfxEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> RIKA_OWNER_GUARD_ENABLED = bool("jjkbrpRikaOwnerGuardEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> RIKA_CURSED_TOOL_STORAGE_ENABLED = bool("jjkbrpRikaCursedToolStorageEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> COMBO_SYSTEM_ENABLED = bool("jjkbrpComboSystemEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> GRAB_ENABLED = bool("jjkbrpGrabEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BEATDOWN_ENABLED = bool("jjkbrpBeatdownEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> COMBAT_TRAINING_ENABLED = bool("jjkbrpCombatTrainingEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> COMBO_HUD_ENABLED = bool("jjkbrpComboHudEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_DEBUG_ENABLED = bool("jjkbrpMartialDebugEnabled", false);

    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_PERFECT_BLOCK_ENABLED = bool("jjkbrpMartialPerfectBlockEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_PARRY_ENABLED = bool("jjkbrpMartialParryEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_AUTO_COUNTER_ENABLED = bool("jjkbrpMartialAutoCounterEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_PROJECTILE_DEFLECT_ENABLED = bool("jjkbrpMartialProjectileDeflectEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_BLOCK_REDUCTION_ENABLED = bool("jjkbrpMartialBlockReductionEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_RCT_BEATDOWN_INTERRUPT_ENABLED = bool("jjkbrpMartialRctBeatdownInterruptEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_DODGE_ESCAPE_ENABLED = bool("jjkbrpMartialDodgeEscapeEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_DODGE_ENABLED = bool("jjkbrpMartialDodgeEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_BEATDOWN_CLASH_ENABLED = bool("jjkbrpMartialBeatdownClashEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> MARTIAL_DEFENSE_XP_ENABLED = bool("jjkbrpMartialDefenseXpEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> NPC_COMBAT_BRAIN_ENABLED = bool("jjkbrpNpcCombatBrainEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_UTILITY_BRAIN_ENABLED = bool("jjkbrpNpcUtilityBrainEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_GENERIC_TECHNIQUE_ADAPTER_ENABLED = bool("jjkbrpNpcGenericTechniqueAdapterEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_MARTIAL_PROFILE_FLOORS_ENABLED = bool("jjkbrpNpcMartialProfileFloorsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_MARTIAL_COMBO_ENABLED = bool("jjkbrpNpcMartialComboEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_GRAB_BEATDOWN_ENABLED = bool("jjkbrpNpcGrabBeatdownEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_DIRECT_MARTIAL_OPENERS_ENABLED = bool("jjkbrpNpcDirectMartialOpenersEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_GUARD_ENABLED = bool("jjkbrpNpcGuardEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_DODGE_ENABLED = bool("jjkbrpNpcDodgeEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_PROJECTILE_REACTION_ENABLED = bool("jjkbrpNpcProjectileReactionEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_FORCED_HOSTILE_DAMAGE_BYPASS_ENABLED = bool("jjkbrpNpcForcedHostileDamageBypassEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_ELITE_MAX_MARTIAL_ENABLED = bool("jjkbrpNpcEliteMaxMartialEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_PIERCING_BLOOD_ADAPTER_ENABLED = bool("jjkbrpNpcPiercingBloodAdapterEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_GOJO_ADAPTER_ENABLED = bool("jjkbrpNpcGojoAdapterEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_GOJO_ADVANCED_TECHNIQUES_ENABLED = bool("jjkbrpNpcGojoAdvancedTechniquesEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_GOJO_TACTICAL_TELEPORT_ENABLED = bool("jjkbrpNpcGojoTacticalTeleportEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_YUTA_ANTI_DEFENSE_TOOL_ENABLED = bool("jjkbrpNpcYutaAntiDefenseToolEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_DOMAIN_CLASH_SPECTATOR_HUD_ENABLED = bool("jjkbrpNpcDomainClashSpectatorHudEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> QUEST_SYSTEM_ENABLED = bool("jjkbrpQuestSystemEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> TODO_BONDING_DEBUG_ENABLED = bool("jjkbrpTodoBondingDebugEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> COLORED_GLOW_ENABLED = bool("jjkbrpColoredGlowEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_COLORED_GLOW_ENABLED = bool("jjkbrpBlackFlashColoredGlowEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> IFRAME_COLORED_GLOW_ENABLED = bool("jjkbrpIframeColoredGlowEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> TODO_TARGET_COLORED_GLOW_ENABLED = bool("jjkbrpTodoTargetColoredGlowEnabled", true);

    public static final GameRules.Key<GameRules.BooleanValue> HUD_OVERLAYS_ENABLED = bool("jjkbrpHudOverlaysEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> SKILL_WHEEL_ENABLED = bool("jjkbrpSkillWheelEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> SKILL_WHEEL_SOUNDS_ENABLED = bool("jjkbrpSkillWheelSoundsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> SKILL_WHEEL_VISUAL_EFFECTS_ENABLED = bool("jjkbrpSkillWheelVisualEffectsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> TECHNIQUE_CHANT_BUBBLES_ENABLED = bool("jjkbrpTechniqueChantBubblesEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> TECHNIQUE_VOICELINES_ENABLED = bool("jjkbrpTechniqueVoicelinesEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> COOLDOWN_HUD_ENABLED = bool("jjkbrpCooldownHudEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_HUD_ENABLED = bool("jjkbrpBlackFlashHudEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NEAR_DEATH_HUD_ENABLED = bool("jjkbrpNearDeathHudEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_RENDERING_ENABLED = bool("jjkbrpLimbRenderingEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> LIMB_GEO_RENDERING_ENABLED = bool("jjkbrpLimbGeoRenderingEnabled", true);

    public static final GameRules.Key<GameRules.IntegerValue> SKILL_WHEEL_SOUND_VOLUME_PERCENT = integer("jjkbrpSkillWheelSoundVolumePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> SKILL_WHEEL_PARTICLE_COUNT_PERCENT = integer("jjkbrpSkillWheelParticleCountPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> SKILL_WHEEL_ANIMATION_SPEED_PERCENT = integer("jjkbrpSkillWheelAnimationSpeedPercent", 100);

    public static final GameRules.Key<GameRules.IntegerValue> GOJO_RED_DAMAGE_PERCENT = integer("jjkbrpGojoRedDamagePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_RED_RADIUS_PERCENT = integer("jjkbrpGojoRedRadiusPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_RED_KNOCKBACK_PERCENT = integer("jjkbrpGojoRedKnockbackPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_RED_SPEED_PERCENT = integer("jjkbrpGojoRedSpeedPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_RED_RANGE_PERCENT = integer("jjkbrpGojoRedRangePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_BLUE_DAMAGE_PERCENT = integer("jjkbrpGojoBlueDamagePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_BLUE_PULL_RADIUS_PERCENT = integer("jjkbrpGojoBluePullRadiusPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_BLUE_PULL_STRENGTH_PERCENT = integer("jjkbrpGojoBluePullStrengthPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_BLUE_AIM_DURATION_TICKS = integer("jjkbrpGojoBlueAimDurationTicks", 90);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_BLUE_LINGER_DURATION_TICKS = integer("jjkbrpGojoBlueLingerDurationTicks", 200);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_BLUE_BLOCK_BREAK_INTERVAL_TICKS = integer("jjkbrpGojoBlueBlockBreakIntervalTicks", 8);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_PURPLE_CE_THRESHOLD = integer("jjkbrpGojoPurpleCeThreshold", 2000);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_PURPLE_CE_COST = integer("jjkbrpGojoPurpleCeCost", 2000);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_PURPLE_HP_THRESHOLD_PERCENT = integer("jjkbrpGojoPurpleHpThresholdPercent", 30);
    public static final GameRules.Key<GameRules.IntegerValue> INFINITY_CRUSHER_RADIUS_PERCENT = integer("jjkbrpInfinityCrusherRadiusPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> INFINITY_CRUSHER_DAMAGE_PERCENT = integer("jjkbrpInfinityCrusherDamagePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> INFINITY_CRUSHER_CE_DRAIN_PERCENT = integer("jjkbrpInfinityCrusherCeDrainPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> INFINITY_CRUSHER_LOCK_THRESHOLD_TICKS = integer("jjkbrpInfinityCrusherLockThresholdTicks", 15);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_TELEPORT_CE_COST = integer("jjkbrpGojoTeleportCeCost", 60);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_TELEPORT_COOLDOWN_TICKS = integer("jjkbrpGojoTeleportCooldownTicks", 60);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_TELEPORT_RANGE_BLOCKS = integer("jjkbrpGojoTeleportRangeBlocks", 18);
    public static final GameRules.Key<GameRules.IntegerValue> GOJO_TELEPORT_DELAY_TICKS = integer("jjkbrpGojoTeleportDelayTicks", 5);

    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_TIMING_RED_SIZE_BASIS = integer("jjkbrpBlackFlashTimingRedSizeBasis", 450);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_YUJI_RED_SIZE_BASIS = integer("jjkbrpBlackFlashYujiRedSizeBasis", 750);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_TIMING_PERIOD_TICKS = integer("jjkbrpBlackFlashTimingPeriodTicks", 18);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_YUJI_PERIOD_TICKS = integer("jjkbrpBlackFlashYujiPeriodTicks", 13);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_GUARANTEE_TIMEOUT_TICKS = integer("jjkbrpBlackFlashGuaranteeTimeoutTicks", 60);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_FLOW_MAX = integer("jjkbrpBlackFlashFlowMax", 8);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_FLOW_COOLDOWN_TICKS = integer("jjkbrpBlackFlashFlowCooldownTicks", 1200);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_PROC_CHANCE_PERCENT = integer("jjkbrpBlackFlashProcChancePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_NORMAL_CAP_CENTIPERCENT = integer("jjkbrpBlackFlashNormalCapCentiPercent", 250);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_YUJI_CAP_CENTIPERCENT = integer("jjkbrpBlackFlashYujiCapCentiPercent", 500);
    public static final GameRules.Key<GameRules.BooleanValue> BLACK_FLASH_DEEP_CONCENTRATION_OVERCAP_ENABLED = bool("jjkbrpBlackFlashDeepConcentrationOvercapEnabled", true);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_DEEP_CONCENTRATION_NORMAL_CAP_CENTIPERCENT = integer("jjkbrpBlackFlashDeepConcentrationNormalCapCentiPercent", 1000);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_DEEP_CONCENTRATION_YUJI_CAP_CENTIPERCENT = integer("jjkbrpBlackFlashDeepConcentrationYujiCapCentiPercent", 1500);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_MASTERY_THRESHOLD_PERCENT = integer("jjkbrpBlackFlashMasteryThresholdPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_IMPACT_ALPHA_PERCENT = integer("jjkbrpBlackFlashImpactAlphaPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_IMPACT_SOUND_VOLUME_PERCENT = integer("jjkbrpBlackFlashImpactSoundVolumePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_IMPACT_SPEED_PERCENT = integer("jjkbrpBlackFlashImpactSpeedPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_IMPACT_BLUR_PERCENT = integer("jjkbrpBlackFlashImpactBlurPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> BLACK_FLASH_IMPACT_OVERSCAN_PIXELS = integer("jjkbrpBlackFlashImpactOverscanPixels", 10);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BLACK_FLASH_COMBO_MULTIPLIER_PERCENT = integer("jjkbrpMartialBlackFlashComboMultiplierPercent", 200);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_CROSS_SKILL_COMBO_BONUS = integer("jjkbrpMartialCrossSkillComboBonus", 2);

    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_INCOMPLETE_COST_PERCENT = integer("jjkbrpDomainIncompleteCostPercent", 55);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_CLOSED_COST_PERCENT = integer("jjkbrpDomainClosedCostPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_OPEN_COST_PERCENT = integer("jjkbrpDomainOpenCostPercent", 160);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_RADIUS_PERCENT = integer("jjkbrpDomainRadiusPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_DURATION_PERCENT = integer("jjkbrpDomainDurationPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_OPEN_RANGE_PERCENT = integer("jjkbrpDomainOpenRangePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_OPEN_SUREHIT_PERCENT = integer("jjkbrpDomainOpenSurehitPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_PROPERTY_EFFECT_PERCENT = integer("jjkbrpDomainPropertyEffectPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_INCOMPLETE_COOLDOWN_CAP_TICKS = integer("jjkbrpDomainIncompleteCooldownCapTicks", 200);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_RANGE_CANCEL_PERCENT = integer("jjkbrpDomainRangeCancelPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_LEASH_GRACE_TICKS = integer("jjkbrpDomainLeashGraceTicks", 60);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_CLASH_DURATION_TICKS = integer("jjkbrpDomainClashDurationTicks", 0);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_CLASH_SAMPLE_INTERVAL_TICKS = integer("jjkbrpDomainClashSampleIntervalTicks", 10);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_CLASH_TIE_THRESHOLD_PERCENT = integer("jjkbrpDomainClashTieThresholdPercent", 400);
    public static final GameRules.Key<GameRules.IntegerValue> DOMAIN_CLASH_XP_PERCENT = integer("jjkbrpDomainClashXpPercent", 100);

    public static final GameRules.Key<GameRules.IntegerValue> SUKUNA_FUGA_DUST_REWARD_PERCENT = integer("jjkbrpSukunaFugaDustRewardPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> SUKUNA_INCOMPLETE_SUREHIT_RANGE_PERCENT = integer("jjkbrpSukunaIncompleteSurehitRangePercent", 100);

    public static final GameRules.Key<GameRules.IntegerValue> LIMB_SEVER_CHANCE_PERCENT = integer("jjkbrpLimbSeverChancePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_SEVER_SPECIAL_MULTIPLIER_PERCENT = integer("jjkbrpLimbSeverSpecialMultiplierPercent", 300);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_HR_PLAYER_SEVER_CHANCE_PERCENT = integer("jjkbrpLimbHrPlayerSeverChancePercent", 12);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_HR_NPC_SEVER_CHANCE_PERCENT = integer("jjkbrpLimbHrNpcSeverChancePercent", 4);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_CLOTHES_RECOVERY_SECONDS = integer("jjkbrpLimbClothesRecoverySeconds", 15);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_SEVER_COOLDOWN_TICKS = integer("jjkbrpLimbSeverCooldownTicks", 40);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_BLOOD_DRIP_TICKS = integer("jjkbrpLimbBloodDripTicks", 200);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_REGEN_RATE_PERCENT = integer("jjkbrpLimbRegenRatePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_NPC_REGEN_RATE_PERCENT = integer("jjkbrpLimbNpcRegenRatePercent", 200);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_HEAL_REGEN_PERCENT = integer("jjkbrpLimbHealRegenPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_EXTERNAL_RCT_MARK_TICKS = integer("jjkbrpLimbExternalRctMarkTicks", 12);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_ZONE_REGEN_PERCENT = integer("jjkbrpLimbZoneRegenPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_ARM_DAMAGE_PENALTY_PERCENT = integer("jjkbrpLimbArmDamagePenaltyPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_LEG_SLOW_PENALTY_PERCENT = integer("jjkbrpLimbLegSlowPenaltyPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> NEAR_DEATH_WINDOW_TICKS = integer("jjkbrpNearDeathWindowTicks", 20);
    public static final GameRules.Key<GameRules.IntegerValue> NEAR_DEATH_COOLDOWN_TICKS = integer("jjkbrpNearDeathCooldownTicks", 18000);
    public static final GameRules.Key<GameRules.IntegerValue> NEAR_DEATH_HEAL_THRESHOLD_HALF_HEARTS = integer("jjkbrpNearDeathHealThresholdHalfHearts", 8);
    public static final GameRules.Key<GameRules.IntegerValue> RCT_LEVEL3_CLOSE_CALLS_REQUIRED = integer("jjkbrpRctLevel3CloseCallsRequired", 20);
    public static final GameRules.Key<GameRules.IntegerValue> RCT_LEVEL3_CLOSE_CALL_COOLDOWN_TICKS = integer("jjkbrpRctLevel3CloseCallCooldownTicks", 200);

    public static final GameRules.Key<GameRules.IntegerValue> YUTA_MOB_COPY_USES = integer("jjkbrpYutaMobCopyUses", 5);
    public static final GameRules.Key<GameRules.IntegerValue> YUTA_COPY_COOLDOWN_PERCENT = integer("jjkbrpYutaCopyCooldownPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> YUTA_COPY_COST_PERCENT = integer("jjkbrpYutaCopyCostPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> YUTA_HAND_DROP_CHANCE_PERCENT = integer("jjkbrpYutaHandDropChancePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> YUTA_MOB_COPY_DAMAGE_SHARE_PERCENT = integer("jjkbrpYutaMobCopyDamageSharePercent", 20);
    public static final GameRules.Key<GameRules.IntegerValue> YUTA_COPY_SUCCESS_CHANCE_PERCENT = integer("jjkbrpYutaCopySuccessChancePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> YUTA_SUREHIT_CHANGE_COST_PERCENT = integer("jjkbrpYutaSurehitChangeCostPercent", 100);

    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_CONFIRM_GRACE_TICKS = integer("jjkbrpMartialConfirmGraceTicks", 4);
    public static final GameRules.Key<GameRules.IntegerValue> BEATDOWN_ANIM_FADE_TICKS = integer("jjkbrpBeatdownAnimationFadeTicks", 3);

    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_COMBO_DECAY_WINDOW_TICKS = integer("jjkbrpMartialComboDecayWindowTicks", 15);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_GRAB_HOLD_MAX_TICKS = integer("jjkbrpMartialGrabHoldMaxTicks", 60);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_GRAPPLER_HOLD_BONUS_TICKS = integer("jjkbrpMartialGrapplerHoldBonusTicks", 20);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_MANUAL_BASE_HITS = integer("jjkbrpMartialBeatdownManualBaseHits", 2);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_MANUAL_HITS_PER_LEVEL = integer("jjkbrpMartialBeatdownManualHitsPerLevel", 2);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_AUTO_BASE_HITS = integer("jjkbrpMartialBeatdownAutoBaseHits", 2);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_AUTO_HITS_PER_LEVEL = integer("jjkbrpMartialBeatdownAutoHitsPerLevel", 2);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_HIT_INTERVAL_TICKS = integer("jjkbrpMartialBeatdownHitIntervalTicks", 4);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_SUKUNA_BEATDOWN_HIT_INTERVAL_TICKS = integer("jjkbrpMartialSukunaBeatdownHitIntervalTicks", 2);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_LOCK_TICKS = integer("jjkbrpMartialBeatdownLockTicks", 12);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_HEAVY_FINISHER_WINDUP_TICKS = integer("jjkbrpMartialHeavyFinisherWindupTicks", 8);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_FINISHER_TICKS = integer("jjkbrpMartialBeatdownFinisherTicks", ComboConstants.BEATDOWN_FINISHER_TICKS);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_LONG_FINISHER_TICKS = integer("jjkbrpMartialBeatdownLongFinisherTicks", ComboConstants.BEATDOWN_LONG_FINISHER_TICKS);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_RECOVERY_TICKS = integer("jjkbrpMartialRecoveryTicks", 30);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_HEAVY_FINISHER_DAMAGE_PERCENT = integer("jjkbrpMartialHeavyFinisherDamagePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_PUNCH_DAMAGE_PERCENT = integer("jjkbrpMartialBeatdownPunchDamagePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_FINISHER_DAMAGE_PERCENT = integer("jjkbrpMartialBeatdownFinisherDamagePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_FINISHER_KNOCKBACK_PERCENT = integer("jjkbrpMartialBeatdownFinisherKnockbackPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_GRAB_KNOCKBACK_PUNCH_DAMAGE_PERCENT = integer("jjkbrpMartialGrabKnockbackPunchDamagePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_GRAB_KNOCKBACK_PUNCH_KNOCKBACK_PERCENT = integer("jjkbrpMartialGrabKnockbackPunchKnockbackPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_BLACK_FLASH_DAMAGE_PERCENT = integer("jjkbrpMartialBeatdownBlackFlashDamagePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_BLACK_FLASH_NORMAL_HIT_CHANCE_PERCENT = integer("jjkbrpMartialBeatdownBlackFlashNormalHitChancePercent", 30);

    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_SUKUNA_CLUSTER_MIN_HITS = integer("jjkbrpMartialSukunaClusterMinHits", 2);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_SUKUNA_CLUSTER_MAX_HITS = integer("jjkbrpMartialSukunaClusterMaxHits", 3);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BEATDOWN_FULL_THRESHOLD = integer("jjkbrpMartialBeatdownFullThreshold", 16);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_PERFECT_BLOCK_WINDOW_TICKS = integer("jjkbrpMartialPerfectBlockWindowTicks", 5);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_PARRY_WINDOW_TICKS = integer("jjkbrpMartialParryWindowTicks", 3);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BLOCK_DAMAGE_REMAINING_PERCENT = integer("jjkbrpMartialBlockDamageRemainingPercent", 50);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_OVERPOWER_PROJECTILE_DAMAGE_REMAINING_PERCENT = integer("jjkbrpMartialOverpowerProjectileDamageRemainingPercent", 50);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DEFLECT_POWER_THRESHOLD = integer("jjkbrpMartialDeflectPowerThreshold", 30);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DEFLECT_RELEASE_DELAY_TICKS = integer("jjkbrpMartialDeflectReleaseDelayTicks", 21);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_COUNTER_VFX_PERCENT = integer("jjkbrpMartialCounterVfxPercent", 10);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_NPC_BEATDOWN_CLASH_CHANCE_PERCENT = integer("jjkbrpMartialNpcBeatdownClashChancePercent", 35);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DODGE_ESCAPE_COMBO_COST = integer("jjkbrpMartialDodgeEscapeComboCost", 12);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DODGE_COMBO_COST = integer("jjkbrpMartialDodgeComboCost", 1);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DODGE_COOLDOWN_TICKS = integer("jjkbrpMartialDodgeCooldownTicks", 20);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DODGE_IFRAME_TICKS = integer("jjkbrpMartialDodgeIframeTicks", 10);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DODGE_DISTANCE = integer("jjkbrpMartialDodgeDistance", 90);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DODGE_PING_MARGIN_TICKS = integer("jjkbrpMartialDodgePingMarginTicks", 4);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_CLASH_WINDOW_TICKS = integer("jjkbrpMartialClashWindowTicks", 40);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_CLASH_COMBO_THRESHOLD = integer("jjkbrpMartialClashComboThreshold", 12);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_CLASH_COMBO_COST = integer("jjkbrpMartialClashComboCost", 12);

    // Backward-compatible field names retained for existing callers. New combat-feel code should use the names above.
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_CLUSTER_MIN_HITS = MARTIAL_SUKUNA_CLUSTER_MIN_HITS;
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_CLUSTER_MAX_HITS = MARTIAL_SUKUNA_CLUSTER_MAX_HITS;
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_BLOCK_REDUCTION_PERCENT = MARTIAL_BLOCK_DAMAGE_REMAINING_PERCENT;
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DODGE_STAMINA_COST = MARTIAL_DODGE_COMBO_COST;

    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_XP_RATE_PERCENT = integer("jjkbrpMartialXpRatePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_XP_CONVERSION_THRESHOLD = integer("jjkbrpMartialXpConversionThreshold", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_XP_LIGHT_HIT_PERCENT = integer("jjkbrpMartialXpLightHitPercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_ANTI_FARM_COOLDOWN_TICKS = integer("jjkbrpMartialAntiFarmCooldownTicks", 200);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DEFENSE_XP_JUST_GUARD = integer("jjkbrpMartialDefenseXpJustGuard", 3);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DEFENSE_XP_PARRY = integer("jjkbrpMartialDefenseXpParry", 4);
    public static final GameRules.Key<GameRules.IntegerValue> MARTIAL_DEFENSE_XP_PERFECT_DODGE = integer("jjkbrpMartialDefenseXpPerfectDodge", 3);

    public static final GameRules.Key<GameRules.IntegerValue> NPC_COMBAT_BRAIN_INTERVAL_TICKS = integer("jjkbrpNpcCombatBrainIntervalTicks", 4);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_GRAB_CHANCE_PERCENT = integer("jjkbrpNpcGrabChancePercent", 35);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_BEATDOWN_CHANCE_PERCENT = integer("jjkbrpNpcBeatdownChancePercent", 45);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_GUARD_CHANCE_PERCENT = integer("jjkbrpNpcGuardChancePercent", 58);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_DODGE_CHANCE_PERCENT = integer("jjkbrpNpcDodgeChancePercent", 42);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_DODGE_COOLDOWN_TICKS = integer("jjkbrpNpcDodgeCooldownTicks", 24);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_PROJECTILE_REACTION_CHANCE_PERCENT = integer("jjkbrpNpcProjectileReactionChancePercent", 65);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_GOJO_TELEPORT_CHANCE_PERCENT = integer("jjkbrpNpcGojoTeleportChancePercent", 55);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_PIERCING_BLOOD_HOLD_TICKS = integer("jjkbrpNpcPiercingBloodHoldTicks", 70);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_PIERCING_BLOOD_CROUCH_CHANCE_PERCENT = integer("jjkbrpNpcPiercingBloodCrouchChancePercent", 55);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_GOJO_DECISION_CHANCE_PERCENT = integer("jjkbrpNpcGojoDecisionChancePercent", 25);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_GOJO_HOLD_TICKS = integer("jjkbrpNpcGojoHoldTicks", 55);
    public static final GameRules.Key<GameRules.IntegerValue> NPC_YUTA_ANTI_DEFENSE_DAMAGE_TAKEN_PERCENT = integer("jjkbrpNpcYutaAntiDefenseDamageTakenPercent", 35);

    public static final GameRules.Key<GameRules.IntegerValue> TODO_BONDING_MAX = integer("jjkbrpTodoBondingMax", 100);
    public static final GameRules.Key<GameRules.IntegerValue> TODO_BONDING_COMMAND_RADIUS_BLOCKS = integer("jjkbrpTodoBondingCommandRadiusBlocks", 5);
    public static final GameRules.Key<GameRules.IntegerValue> TODO_BONDING_ASSIST_RADIUS_BLOCKS = integer("jjkbrpTodoBondingAssistRadiusBlocks", 64);
    public static final GameRules.Key<GameRules.IntegerValue> TODO_BONDING_TARGET_MEMORY_TICKS = integer("jjkbrpTodoBondingTargetMemoryTicks", 120);
    public static final GameRules.Key<GameRules.IntegerValue> TODO_BONDING_APPROACH_SPEED_PERCENT = integer("jjkbrpTodoBondingApproachSpeedPercent", 180);
    public static final GameRules.Key<GameRules.IntegerValue> TODO_BONDING_BLACK_FLASH_SWAP_RANGE_BLOCKS = integer("jjkbrpTodoBondingBlackFlashSwapRangeBlocks", 6);
    public static final GameRules.Key<GameRules.IntegerValue> TODO_BONDING_CLAP_VOLUME_PERCENT = integer("jjkbrpTodoBondingClapVolumePercent", 300);

    // ===== Piercing Blood rework tunables =====
    public static final GameRules.Key<GameRules.BooleanValue> PIERCING_BLOOD_REWORK_ENABLED = bool("jjkbrpPiercingBloodReworkEnabled", true);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_BEAM_LENGTH_BLOCKS = integer("jjkbrpPiercingBloodBeamLengthBlocks", 60);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_MAX_DURATION_TICKS = integer("jjkbrpPiercingBloodMaxDurationTicks", 100);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_DAMAGE_FLOOR_PERCENT = integer("jjkbrpPiercingBloodDamageFloorPercent", 25);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_CATCH_UP_PERCENT = integer("jjkbrpPiercingBloodCatchUpPercent", 40);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_MAX_CHARGE_TICKS = integer("jjkbrpPiercingBloodMaxChargeTicks", 80);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_MAX_SHARD_COUNT = integer("jjkbrpPiercingBloodMaxShardCount", 10);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_SHARDS_PER_TARGET_CAP = integer("jjkbrpPiercingBloodShardsPerTargetCap", 2);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_RADIUS_MIN_BLOCKS = integer("jjkbrpPiercingBloodRadiusMinBlocks", 5);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_RADIUS_MAX_BLOCKS = integer("jjkbrpPiercingBloodRadiusMaxBlocks", 20);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_SHARD_LIFETIME_TICKS = integer("jjkbrpPiercingBloodShardLifetimeTicks", 210);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_PARTICLE_BUDGET = integer("jjkbrpPiercingBloodParticleBudget", 64);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_NORMAL_HOLD_MAX_CE_PER_SECOND = integer("jjkbrpPiercingBloodNormalHoldMaxCePerSecond", 40);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_CROUCH_CHARGE_MAX_CE_PER_SECOND = integer("jjkbrpPiercingBloodCrouchChargeMaxCePerSecond", 50);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_CONVERGENCE_COST_REDUCTION_PERCENT = integer("jjkbrpPiercingBloodConvergenceCostReductionPercent", 50);
    public static final GameRules.Key<GameRules.BooleanValue> PIERCING_BLOOD_SHARD_NPC_COUNTER_ENABLED = bool("jjkbrpPiercingBloodShardNpcCounterEnabled", true);
    public static final GameRules.Key<GameRules.IntegerValue> PIERCING_BLOOD_SHARD_NPC_COUNTER_CHANCE_PERCENT = integer("jjkbrpPiercingBloodShardNpcCounterChancePercent", 12);

    public static void init() {
        // Forces static rule registration during mod construction.
        net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules.init();
    }

    public static int migrateLegacyDefaults(MinecraftServer server) {
        if (server == null) {
            return 0;
        }
        ServerLevel level = server.overworld();
        if (level == null) {
            return 0;
        }
        GameruleMigrationData data = level.getDataStorage().computeIfAbsent(
                GameruleMigrationData::load, GameruleMigrationData::new, MIGRATION_DATA_ID);
        if (data.version >= GAMERULE_MIGRATION_VERSION) {
            return 0;
        }

        GameRules rules = level.getGameRules();
        int changed = 0;
        changed += migrateIntegerDefault(server, rules, PIERCING_BLOOD_MAX_DURATION_TICKS, 160, 100);
        changed += migrateIntegerDefault(server, rules, PIERCING_BLOOD_MAX_CHARGE_TICKS, 50, 80);
        changed += migrateIntegerDefault(server, rules, PIERCING_BLOOD_MAX_SHARD_COUNT, 5, 10);
        changed += migrateIntegerDefault(server, rules, PIERCING_BLOOD_SHARD_LIFETIME_TICKS, 120, 210);
        changed += migrateIntegerDefault(server, rules, PIERCING_BLOOD_SHARD_LIFETIME_TICKS, 240, 210);
        changed += migrateIntegerDefault(server, rules, NPC_GUARD_CHANCE_PERCENT, 45, 58);
        changed += migrateIntegerDefault(server, rules, NPC_DODGE_CHANCE_PERCENT, 30, 42);
        changed += migrateIntegerDefault(server, rules, NPC_DODGE_COOLDOWN_TICKS, 30, 24);
        changed += migrateTenShadowsCeDefaults(server, rules);
        changed += migrateIntegerDefault(server, rules, TenShadowsRules.ELEPHANT_CATCH_DAMAGE, 28, 24);
        changed += migrateIntegerDefault(server, rules, TenShadowsRules.ELEPHANT_DAMAGE, 28, 30);
        changed += migrateIntegerDefault(server, rules, TenShadowsRules.TOAD_TRAP_DURATION, 100, 0);
        changed += clampNegativeIntegerRules(server, rules);

        data.version = GAMERULE_MIGRATION_VERSION;
        data.setDirty();
        return changed;
    }

    private static int migrateTenShadowsCeDefaults(MinecraftServer server, GameRules rules) {
        int changed = 0;
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.DOG_CE, 40, 200);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.REVEAL_CE, 20, 50);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.FALL_CE, 15, 75);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.ELEPHANT_CATCH_CE, 30, 375);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.RABBIT_CE, 40, 65);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.RABBIT_DRAIN, 4, 20);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.ELEPHANT_CE, 30, 450);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.WATER_DRAIN, 40, 20);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.OROCHI_CE, 30, 150);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.OROCHI_DRAIN, 3, 20);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.TOAD_TRAP_CE, 40, 225);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.OX_CE, 30, 250);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.OX_RIDE_DRAIN, 4, 20);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.REVEAL_CE, 50, 100);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.FALL_CE, 75, 250);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.ELEPHANT_CATCH_CE, 375, 750);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.RABBIT_CE, 65, 125);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.RABBIT_DRAIN, 20, 50);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.ELEPHANT_CE, 450, 750);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.WATER_CE, 200, 750);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.WATER_DRAIN, 20, 100);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.OROCHI_CE, 150, 300);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.OROCHI_DRAIN, 20, 75);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.OX_CE, 250, 400);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.OX_RIDE_CE, 200, 400);
        changed += migrateIntegerDefault(server, rules,
                TenShadowsRules.OX_RIDE_DRAIN, 20, 100);
        return changed;
    }

    private static GameRules.Key<GameRules.BooleanValue> bool(String name, boolean defaultValue) {
        return GameRules.register(name, GameRules.Category.PLAYER, GameRules.BooleanValue.create(defaultValue));
    }

    private static GameRules.Key<GameRules.IntegerValue> integer(String name, int defaultValue) {
        return GameRules.register(name, GameRules.Category.PLAYER, GameRules.IntegerValue.create(defaultValue));
    }

    private static int migrateIntegerDefault(MinecraftServer server, GameRules rules,
                                             GameRules.Key<GameRules.IntegerValue> rule,
                                             int legacyDefault, int currentDefault) {
        if (server == null || rules == null || rule == null) {
            return 0;
        }
        try {
            GameRules.IntegerValue value = rules.getRule(rule);
            if (value.get() == legacyDefault) {
                value.set(currentDefault, server);
                return 1;
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private static int clampNegativeIntegerRules(MinecraftServer server, GameRules rules) {
        if (server == null || rules == null) {
            return 0;
        }
        int changed = 0;
        Set<String> seen = new HashSet<>();
        for (RuleHandle handle : ruleHandles()) {
            if (handle == null || handle.key() == null || !seen.add(handle.id())) {
                continue;
            }
            try {
                GameRules.Value<?> value = rules.getRule(rawKey(handle.key()));
                if (value instanceof GameRules.IntegerValue integerValue && integerValue.get() < 0) {
                    integerValue.set(0, server);
                    changed++;
                }
            } catch (Exception ignored) {
            }
        }
        return changed;
    }

    private static final class GameruleMigrationData extends SavedData {
        private int version;

        private static GameruleMigrationData load(CompoundTag tag) {
            GameruleMigrationData data = new GameruleMigrationData();
            data.version = tag == null ? 0 : tag.getInt("Version");
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putInt("Version", this.version);
            return tag;
        }
    }

    public static boolean addonEnabled(LevelAccessor world) {
        return rawBoolean(world, ADDON_ENABLED, true);
    }

    public static boolean addonEnabled(Entity entity) {
        return entity == null || addonEnabled(entity.level());
    }

    public static boolean enabled(LevelAccessor world, GameRules.Key<GameRules.BooleanValue> rule) {
        return rawBoolean(world, ADDON_ENABLED, true) && rawBoolean(world, rule, true);
    }

    public static boolean enabled(Entity entity, GameRules.Key<GameRules.BooleanValue> rule) {
        return entity == null || enabled(entity.level(), rule);
    }

    @SafeVarargs
    public static boolean enabled(LevelAccessor world, GameRules.Key<GameRules.BooleanValue> first, GameRules.Key<GameRules.BooleanValue>... rest) {
        if (!enabled(world, first)) {
            return false;
        }
        for (GameRules.Key<GameRules.BooleanValue> rule : rest) {
            if (!rawBoolean(world, rule, true)) {
                return false;
            }
        }
        return true;
    }

    @SafeVarargs
    public static boolean enabled(Entity entity, GameRules.Key<GameRules.BooleanValue> first, GameRules.Key<GameRules.BooleanValue>... rest) {
        return entity == null || enabled(entity.level(), first, rest);
    }

    public static boolean gojoRed(Entity entity) {
        return enabled(entity, GOJO_ENABLED, GOJO_RED_ENABLED);
    }

    public static boolean gojoBlue(Entity entity) {
        return enabled(entity, GOJO_ENABLED, GOJO_BLUE_ENABLED);
    }

    public static boolean gojoPurpleFusion(Entity entity) {
        return enabled(entity, GOJO_ENABLED, GOJO_PURPLE_FUSION_ENABLED);
    }

    public static boolean infinityCrusher(Entity entity) {
        return enabled(entity, GOJO_ENABLED, INFINITY_CRUSHER_ENABLED);
    }

    public static boolean gojoTeleport(Entity entity) {
        return enabled(entity, GOJO_ENABLED, GOJO_TELEPORT_ENABLED);
    }

    public static boolean blackFlash(Entity entity) {
        return enabled(entity, BLACK_FLASH_ENABLED);
    }

    public static boolean blackFlashTiming(Entity entity) {
        return enabled(entity, BLACK_FLASH_ENABLED, BLACK_FLASH_TIMING_ENABLED);
    }

    public static boolean blackFlashFlow(Entity entity) {
        return enabled(entity, BLACK_FLASH_ENABLED, BLACK_FLASH_FLOW_ENABLED);
    }

    public static boolean blackFlashRequiresCursedEnergy(Entity entity) {
        return enabled(entity, BLACK_FLASH_ENABLED, BLACK_FLASH_REQUIRE_CURSED_ENERGY_ENABLED);
    }

    public static boolean blackFlashBlocksHeavenlyRestriction(Entity entity) {
        return enabled(entity, BLACK_FLASH_ENABLED, BLACK_FLASH_HEAVENLY_RESTRICTION_BLOCK_ENABLED);
    }

    public static boolean domainMastery(Entity entity) {
        return enabled(entity, DOMAIN_MASTERY_ENABLED);
    }

    public static boolean domainForms(Entity entity) {
        return enabled(entity, DOMAIN_MASTERY_ENABLED, DOMAIN_FORMS_ENABLED);
    }

    public static boolean domainCostRules(Entity entity) {
        return enabled(entity, DOMAIN_MASTERY_ENABLED, DOMAIN_COST_RULES_ENABLED);
    }

    public static boolean domainRadiusRules(LevelAccessor world) {
        return enabled(world, DOMAIN_MASTERY_ENABLED, DOMAIN_RADIUS_RULES_ENABLED);
    }

    public static boolean domainDurationRules(Entity entity) {
        return enabled(entity, DOMAIN_MASTERY_ENABLED, DOMAIN_DURATION_RULES_ENABLED);
    }

    public static boolean domainPropertyEffects(Entity entity) {
        return enabled(entity, DOMAIN_MASTERY_ENABLED, DOMAIN_PROPERTY_EFFECTS_ENABLED);
    }

    public static boolean domainMasteryProperty(Entity entity, DomainMasteryProperties prop) {
        GameRules.Key<GameRules.BooleanValue> rule = domainMasteryPropertyRule(prop);
        return rule != null && enabled(entity, DOMAIN_MASTERY_ENABLED, rule);
    }

    public static boolean domainMasteryProperty(LevelAccessor world, DomainMasteryProperties prop) {
        GameRules.Key<GameRules.BooleanValue> rule = domainMasteryPropertyRule(prop);
        return rule != null && enabled(world, DOMAIN_MASTERY_ENABLED, rule);
    }

    public static boolean clientDomainMasteryProperty(LevelAccessor fallbackWorld, DomainMasteryProperties prop) {
        GameRules.Key<GameRules.BooleanValue> rule = domainMasteryPropertyRule(prop);
        return rule != null && clientEnabled(fallbackWorld, DOMAIN_MASTERY_ENABLED, rule);
    }

    public static boolean domainMasteryCleaveCovenant(Entity entity) {
        return enabled(entity, DOMAIN_MASTERY_ENABLED, DOMAIN_MASTERY_CLEAVE_COVENANT_ENABLED);
    }

    public static boolean clientDomainMasteryCleaveCovenant(LevelAccessor fallbackWorld) {
        return clientEnabled(fallbackWorld, DOMAIN_MASTERY_ENABLED, DOMAIN_MASTERY_CLEAVE_COVENANT_ENABLED);
    }

    public static GameRules.Key<GameRules.BooleanValue> domainMasteryPropertyRule(DomainMasteryProperties prop) {
        if (prop == null) {
            return null;
        }
        return switch (prop) {
            case VICTIM_CE_DRAIN -> DOMAIN_MASTERY_CE_DRAIN_PROPERTY_ENABLED;
            case BF_CHANCE_BOOST -> DOMAIN_MASTERY_BF_CHANCE_PROPERTY_ENABLED;
            case RCT_HEAL_BOOST -> DOMAIN_MASTERY_RCT_HEAL_PROPERTY_ENABLED;
            case BLIND_EFFECT -> DOMAIN_MASTERY_BLIND_PROPERTY_ENABLED;
            case SLOW_EFFECT -> DOMAIN_MASTERY_SLOW_PROPERTY_ENABLED;
            case DURATION_EXTEND -> DOMAIN_MASTERY_DURATION_PROPERTY_ENABLED;
            case RADIUS_BOOST -> DOMAIN_MASTERY_RADIUS_PROPERTY_ENABLED;
            case BARRIER_POWER -> DOMAIN_MASTERY_BARRIER_POWER_PROPERTY_ENABLED;
            case BARRIER_REFINEMENT -> DOMAIN_MASTERY_BARRIER_REFINEMENT_PROPERTY_ENABLED;
        };
    }

    public static boolean domainBarrierFixes(LevelAccessor world) {
        return enabled(world, DOMAIN_MASTERY_ENABLED, DOMAIN_BARRIER_FIXES_ENABLED);
    }

    public static boolean domainClash(LevelAccessor world) {
        return enabled(world, DOMAIN_MASTERY_ENABLED, DOMAIN_CLASH_ENABLED);
    }

    public static boolean domainClashXp(LevelAccessor world) {
        return enabled(world, DOMAIN_MASTERY_ENABLED, DOMAIN_CLASH_ENABLED, DOMAIN_CLASH_XP_ENABLED);
    }

    public static boolean domainClashHud(LevelAccessor world) {
        return enabled(world, DOMAIN_MASTERY_ENABLED, DOMAIN_CLASH_ENABLED, HUD_OVERLAYS_ENABLED, DOMAIN_CLASH_HUD_ENABLED);
    }

    public static boolean domainOpenVfx(LevelAccessor world) {
        return enabled(world, DOMAIN_MASTERY_ENABLED, DOMAIN_OPEN_VFX_ENABLED);
    }

    public static boolean domainLeashHud(LevelAccessor world) {
        return enabled(world, DOMAIN_MASTERY_ENABLED, HUD_OVERLAYS_ENABLED, DOMAIN_LEASH_HUD_ENABLED);
    }

    public static boolean sukunaIncompleteSurehit(Entity entity) {
        return enabled(entity, DOMAIN_MASTERY_ENABLED, SUKUNA_INCOMPLETE_SUREHIT_ENABLED);
    }

    public static boolean sukunaFugaReward(Entity entity) {
        return enabled(entity, SUKUNA_FUGA_REWARD_ENABLED);
    }

    public static boolean sukunaFugaCooldownBypass(Entity entity) {
        return enabled(entity, SUKUNA_FUGA_REWARD_ENABLED, SUKUNA_FUGA_COOLDOWN_BYPASS_ENABLED);
    }

    public static boolean sukunaCleaveCovenantShrineGate(Entity entity) {
        return enabled(entity, SUKUNA_CLEAVE_COVENANT_SHRINE_GATE_ENABLED);
    }

    public static boolean limbSystem(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED);
    }

    public static boolean limbSevering(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_SEVERING_ENABLED);
    }

    public static boolean limbNpcSevering(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_SEVERING_ENABLED, LIMB_NPC_SEVERING_ENABLED);
    }

    public static boolean limbDebuffs(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_DEBUFFS_ENABLED);
    }

    public static boolean limbNpcItemDrops(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_DEBUFFS_ENABLED, LIMB_NPC_ITEM_DROPS_ENABLED);
    }

    public static boolean limbRegeneration(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_REGENERATION_ENABLED);
    }

    public static boolean limbHealRegrow(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_REGENERATION_ENABLED, LIMB_HEAL_REGROW_ENABLED);
    }

    public static boolean limbExternalRctRegrow(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_REGENERATION_ENABLED, LIMB_EXTERNAL_RCT_REGROW_ENABLED);
    }

    public static boolean limbHrSelfRegrowBlock(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_REGENERATION_ENABLED, LIMB_HR_SELF_REGROW_BLOCK_ENABLED);
    }

    public static boolean limbCurseRctRegrowBlock(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_REGENERATION_ENABLED, LIMB_CURSE_RCT_REGROW_BLOCK_ENABLED);
    }

    public static boolean limbDrops(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, LIMB_DROPS_ENABLED);
    }

    public static boolean nearDeath(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, NEAR_DEATH_ENABLED);
    }

    public static boolean nearDeathVitalSever(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, NEAR_DEATH_ENABLED, NEAR_DEATH_VITAL_SEVER_ENABLED);
    }

    public static boolean rctLevel3(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, RCT_LEVEL3_ENABLED);
    }

    public static boolean rctAwakeningCutscene(Entity entity) {
        return enabled(entity, LIMB_SYSTEM_ENABLED, RCT_LEVEL3_ENABLED, RCT_AWAKENING_CUTSCENE_ENABLED);
    }

    public static boolean yutaCopy(Entity entity) {
        return enabled(entity, YUTA_COPY_SYSTEM_ENABLED);
    }

    public static boolean yutaLimbCopy(Entity entity) {
        return enabled(entity, YUTA_COPY_SYSTEM_ENABLED, YUTA_LIMB_COPY_ENABLED);
    }

    public static boolean yutaMobCopy(Entity entity) {
        return enabled(entity, YUTA_COPY_SYSTEM_ENABLED, YUTA_MOB_COPY_ENABLED);
    }

    public static boolean yutaDomainSword(Entity entity) {
        return enabled(entity, YUTA_COPY_SYSTEM_ENABLED, YUTA_DOMAIN_SWORD_ENABLED);
    }

    public static boolean yutaSureHitChangeCost(Entity entity) {
        return enabled(entity, YUTA_COPY_SYSTEM_ENABLED, YUTA_SUREHIT_CHANGE_COST_ENABLED);
    }

    public static boolean yutaSureHitShrineVfx(Entity entity) {
        return enabled(entity, YUTA_COPY_SYSTEM_ENABLED, YUTA_SUREHIT_SHRINE_VFX_ENABLED);
    }

    public static boolean yutaFakePlayer(LevelAccessor world) {
        return enabled(world, YUTA_COPY_SYSTEM_ENABLED, YUTA_FAKE_PLAYER_ENABLED);
    }

    public static boolean rikaOwnerGuard(LevelAccessor world) {
        return enabled(world, RIKA_OWNER_GUARD_ENABLED);
    }

    public static boolean rikaCursedToolStorage(Entity entity) {
        return enabled(entity, YUTA_COPY_SYSTEM_ENABLED, RIKA_CURSED_TOOL_STORAGE_ENABLED);
    }

    public static boolean blackFlashHud(LevelAccessor world) {
        return enabled(world, BLACK_FLASH_ENABLED, HUD_OVERLAYS_ENABLED, BLACK_FLASH_HUD_ENABLED);
    }

    public static boolean nearDeathHud(LevelAccessor world) {
        return enabled(world, LIMB_SYSTEM_ENABLED, NEAR_DEATH_ENABLED, HUD_OVERLAYS_ENABLED, NEAR_DEATH_HUD_ENABLED);
    }

    public static boolean comboHud(LevelAccessor world) {
        return enabled(world, COMBO_SYSTEM_ENABLED, HUD_OVERLAYS_ENABLED, COMBO_HUD_ENABLED);
    }

    public static boolean limbRendering(LevelAccessor world) {
        return enabled(world, LIMB_SYSTEM_ENABLED, LIMB_RENDERING_ENABLED);
    }

    public static boolean limbGeoRendering(LevelAccessor world) {
        return enabled(world, LIMB_SYSTEM_ENABLED, LIMB_RENDERING_ENABLED, LIMB_GEO_RENDERING_ENABLED);
    }

    public static boolean skillWheelSounds(LevelAccessor world) {
        return enabled(world, SKILL_WHEEL_ENABLED, SKILL_WHEEL_SOUNDS_ENABLED);
    }

    public static boolean skillWheelVisualEffects(LevelAccessor world) {
        return enabled(world, SKILL_WHEEL_ENABLED, SKILL_WHEEL_VISUAL_EFFECTS_ENABLED);
    }

    public static boolean techniqueChantBubbles(Entity entity) {
        return enabled(entity, HUD_OVERLAYS_ENABLED, TECHNIQUE_CHANT_BUBBLES_ENABLED);
    }

    public static boolean techniqueVoicelines(Entity entity) {
        return enabled(entity, TECHNIQUE_VOICELINES_ENABLED);
    }

    public static boolean todoBonding(Entity entity) {
        return enabled(entity, TODO_BONDING_DEBUG_ENABLED);
    }

    public static boolean coloredGlowBlackFlash(Entity entity) {
        return enabled(entity, COLORED_GLOW_ENABLED, BLACK_FLASH_COLORED_GLOW_ENABLED);
    }

    public static boolean coloredGlowIframe(Entity entity) {
        return enabled(entity, COLORED_GLOW_ENABLED, IFRAME_COLORED_GLOW_ENABLED);
    }

    public static boolean coloredGlowTodoTarget(Entity entity) {
        return enabled(entity, COLORED_GLOW_ENABLED, TODO_TARGET_COLORED_GLOW_ENABLED);
    }

    public static List<RuleSnapshot> snapshots(LevelAccessor world) {
        if (!(world instanceof Level level)) {
            return Collections.emptyList();
        }
        GameRules current = level.getGameRules();
        GameRules defaults = new GameRules();
        List<RuleSnapshot> out = new ArrayList<>();
        for (RuleHandle handle : ruleHandles()) {
            GameRules.Value<?> value = current.getRule(rawKey(handle.key()));
            GameRules.Value<?> defaultValue = defaults.getRule(rawKey(handle.key()));
            RuleKind kind = value instanceof GameRules.BooleanValue ? RuleKind.BOOLEAN : RuleKind.INTEGER;
            out.add(new RuleSnapshot(handle.id(), handle.fieldName(), handle.tabId(), handle.tabName(), handle.tabOrder(), handle.label(), handle.description(), kind, value.serialize(), defaultValue.serialize()));
        }
        return out;
    }

    public static boolean setRule(MinecraftServer server, LevelAccessor world, String id, String serializedValue) {
        if (server == null || !(world instanceof Level level) || id == null || serializedValue == null) {
            return false;
        }
        RuleHandle handle = ruleHandleById().get(id);
        if (handle == null) {
            return false;
        }
        GameRules.Value<?> value = level.getGameRules().getRule(rawKey(handle.key()));
        String trimmed = serializedValue.trim();
        try {
            if (value instanceof GameRules.BooleanValue booleanValue) {
                if (!"true".equalsIgnoreCase(trimmed) && !"false".equalsIgnoreCase(trimmed)) {
                    return false;
                }
                booleanValue.set(Boolean.parseBoolean(trimmed), server);
                return true;
            }
            if (value instanceof GameRules.IntegerValue integerValue) {
                integerValue.set(Math.max(0, Integer.parseInt(trimmed)), server);
                return true;
            }
        } catch (NumberFormatException ignored) {
            return false;
        }
        return false;
    }

    private static List<RuleHandle> ruleHandles() {
        List<RuleHandle> cached = cachedRuleHandles;
        if (cached != null) {
            return cached;
        }
        List<RuleHandle> built = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        List<Field> fields = new ArrayList<>();
        Collections.addAll(fields, AddonGameRules.class.getDeclaredFields());
        Collections.addAll(fields, net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules.class.getDeclaredFields());
        for (Field field : fields) {
            int modifiers = field.getModifiers();
            if (!Modifier.isStatic(modifiers) || !GameRules.Key.class.isAssignableFrom(field.getType())) {
                continue;
            }
            try {
                GameRules.Key<?> key = (GameRules.Key<?>)field.get(null);
                if (key == null || key.getId() == null || !key.getId().startsWith("jjkbrp")) {
                    continue;
                }
                if (!seenIds.add(key.getId())) {
                    continue;
                }
                TabInfo tab = tabFor(key.getId(), field.getName());
                String label = humanizeRuleName(key.getId());
                built.add(new RuleHandle(key.getId(), field.getName(), tab.id(), tab.name(), tab.order(), label, descriptionFor(label, key.getId()), key));
            } catch (IllegalAccessException ignored) {
            }
        }
        built.sort((a, b) -> {
            int tabCmp = Integer.compare(a.tabOrder(), b.tabOrder());
            return tabCmp != 0 ? tabCmp : a.label().compareToIgnoreCase(b.label());
        });
        Map<String, RuleHandle> byId = new LinkedHashMap<>();
        for (RuleHandle handle : built) {
            byId.put(handle.id(), handle);
        }
        cachedRuleHandleById = Collections.unmodifiableMap(byId);
        cachedRuleHandles = Collections.unmodifiableList(built);
        return cachedRuleHandles;
    }

    private static Map<String, RuleHandle> ruleHandleById() {
        Map<String, RuleHandle> cached = cachedRuleHandleById;
        if (cached == null) {
            ruleHandles();
            cached = cachedRuleHandleById;
        }
        return cached == null ? Collections.emptyMap() : cached;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static GameRules.Key rawKey(GameRules.Key<?> key) {
        return (GameRules.Key)key;
    }

    public record TabInfo(String id, String name, int order) {
    }


    public static TabInfo tabFor(String id, String fieldName) {
        String lower = (id + " " + fieldName).toLowerCase(Locale.ROOT);
        if (lower.contains("jjkbrpts")) return new TabInfo("ten_shadows", "Ten Shadows", 14);
        if (lower.contains("addon")) return new TabInfo("core", "Core", 0);
        if (lower.contains("npc")) return new TabInfo("npc_ai", "NPC AI", 2);
        if (id != null && id.startsWith("jjkbrpMartial")) return new TabInfo("martial", "Martial", 1);
        if (lower.contains("martial") || lower.contains("combo") || lower.contains("grab") || lower.contains("beatdown") || lower.contains("combattraining") || lower.contains("quest")) return new TabInfo("martial", "Martial", 1);
        if (lower.contains("hud") || lower.contains("skillwheel") || lower.contains("cooldownhud") || lower.contains("rendering") || lower.contains("glow") || lower.contains("chant") || lower.contains("voiceline") || lower.contains("bubble") || lower.contains("textbox")) return new TabInfo("interface", "Interface", 3);
        if (lower.contains("gojo") || lower.contains("infinity")) return new TabInfo("gojo", "Gojo", 4);
        if (lower.contains("blackflash")) return new TabInfo("black_flash", "Black Flash", 5);
        if (lower.contains("piercingblood")) return new TabInfo("piercing_blood", "Piercing Blood", 6);
        if (lower.contains("domainclash")) return new TabInfo("domain_clash", "Domain Clash", 7);
        if (lower.contains("domain")) return new TabInfo("domain", "Domain", 8);
        if (lower.contains("sukuna") || lower.contains("fuga")) return new TabInfo("sukuna", "Sukuna / Fuga", 9);
        if (lower.contains("limb")) return new TabInfo("limb", "Limb", 10);
        if (lower.contains("neardeath") || lower.contains("rct")) return new TabInfo("rct", "Near Death / RCT", 11);
        if (lower.contains("yuta") || lower.contains("rika")) return new TabInfo("yuta", "Yuta / Rika", 12);
        if (lower.contains("todo") || lower.contains("bonding")) return new TabInfo("todo", "Todo Bonding", 13);
        return new TabInfo("misc", "Misc", 99);
    }


    public static String humanizeRuleName(String id) {
        if ("jjkbrpTechniqueChantBubblesEnabled".equals(id)) {
            return "Technique Text Boxes";
        }
        if ("jjkbrpBlackFlashNormalCapCentiPercent".equals(id)) {
            return "Black Flash Normal Cap";
        }
        if ("jjkbrpBlackFlashYujiCapCentiPercent".equals(id)) {
            return "Black Flash Yuji Cap";
        }
        if ("jjkbrpBlackFlashDeepConcentrationNormalCapCentiPercent".equals(id)) {
            return "Black Flash Deep Concentration Normal Cap";
        }
        if ("jjkbrpBlackFlashDeepConcentrationYujiCapCentiPercent".equals(id)) {
            return "Black Flash Deep Concentration Yuji Cap";
        }
        String name = id == null ? "Rule" : id.replaceFirst("^jjkbrpTs", "").replaceFirst("^jjkbrp", "");
        String spaced = name.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ").replaceAll("(?<=[A-Z])(?=[A-Z][a-z])", " ").trim();
        if (spaced.isEmpty()) {
            return "Rule";
        }
        StringBuilder out = new StringBuilder();
        for (String part : spaced.split(" ")) {
            if (part.isEmpty()) {
                continue;
            }
            String lower = part.toLowerCase(Locale.ROOT);
            String word = switch (lower) {
                case "ce" -> "CE";
                case "xp" -> "XP";
                case "hud" -> "HUD";
                case "vfx" -> "VFX";
                case "rct" -> "RCT";
                case "bf" -> "BF";
                case "ai" -> "AI";
                case "hp" -> "HP";
                case "hr" -> "HR";
                case "npc" -> "NPC";
                default -> part.substring(0, 1).toUpperCase(Locale.ROOT) + part.substring(1);
            };
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(word);
        }
        return out.toString();
    }


    public static String descriptionFor(String label, String id) {
        if (id == null) {
            return "Runtime tuning rule for " + label + ".";
        }
        if (id.startsWith("jjkbrpTs")) {
            return net.mcreator.jujutsucraft.addon.tenshadows.TenShadowsRules.description(id, label);
        }
        return switch (id) {
            case "jjkbrpAddonEnabled" -> "Master switch for JoQu's JJC Addon runtime changes. False leaves base mod behavior wherever the addon can step aside.";
            case "jjkbrpGojoEnabled" -> "Enables every addon-side Gojo adjustment, including Red, Blue, Purple, Infinity Crusher, teleport, and scaling hooks.";
            case "jjkbrpGojoRedEnabled" -> "Allows addon tuning for Gojo Red projectile damage, radius, knockback, speed, and travel range.";
            case "jjkbrpGojoBlueEnabled" -> "Allows addon tuning for Gojo Blue damage, pull behavior, aiming time, lingering time, and block breaking.";
            case "jjkbrpGojoPurpleFusionEnabled" -> "Enables the addon's Hollow Purple fusion behavior and its CE, HP, and damage checks.";
            case "jjkbrpInfinityCrusherEnabled" -> "Enables the Infinity Crusher ability adjustments, including radius, damage, CE drain, and lock timing.";
            case "jjkbrpGojoTeleportEnabled" -> "Enables the addon teleport rule set for Gojo, including cost, cooldown, range, and startup delay.";
            case "jjkbrpGojoRankDamageScalingEnabled" -> "Allows Gojo ranged attack damage to scale through the addon's rank-aware damage rules.";
            case "jjkbrpBlackFlashEnabled" -> "Master switch for addon Black Flash behavior, timing windows, flow state, mastery, blessing, and related HUD.";
            case "jjkbrpBlackFlashTimingEnabled" -> "Enables the custom Black Flash timing window system for normal and Yuji timing checks.";
            case "jjkbrpBlackFlashFlowEnabled" -> "Enables the flow streak system that tracks repeated Black Flash success and its cooldown.";
            case "jjkbrpBlackFlashMasteryEnabled" -> "Enables mastery progression checks tied to Black Flash performance thresholds.";
            case "jjkbrpBlackFlashBlessingEnabled" -> "Enables the post-Black Flash blessing effects and related player rewards.";
            case "jjkbrpBlackFlashImpactFramesEnabled" -> "Shows the six-frame full-screen Black Flash impact animation when a Black Flash hit is confirmed.";
            case "jjkbrpBlackFlashImpactSoundsEnabled" -> "Plays the client-side Black Flash impact sound sequence synchronized to the impact frames.";
            case "jjkbrpBlackFlashRequireCursedEnergyEnabled" -> "Requires current CE to be above 0 and the base CE capacity gate to pass before Black Flash chance, timing, HUD, or forced confirmations can run.";
            case "jjkbrpBlackFlashHeavenlyRestrictionBlockEnabled" -> "Blocks Black Flash chance, timing, HUD, and confirmations for Heavenly Restriction users such as Toji/Maki/Physical Gifted.";
            case "jjkbrpDomainMasteryEnabled" -> "Master switch for addon domain mastery, forms, costs, radius, duration, clash, and barrier behavior.";
            case "jjkbrpDomainFormsEnabled" -> "Allows incomplete, closed, and open domain form handling to use the addon's form rules.";
            case "jjkbrpDomainCostRulesEnabled" -> "Enables CE cost multipliers for incomplete, closed, and open domain forms.";
            case "jjkbrpDomainRadiusRulesEnabled" -> "Toggles addon domain radius/range features: mastery-scaled barrier radius, active domain radius, domain attack hit range, open-domain interaction range, visual/decor scaling, Shrine/Womb startup timing, and Yuta domain sword cleanup radius. OFF keeps base radius/range behavior where the addon can step aside.";
            case "jjkbrpDomainDurationRulesEnabled" -> "Enables addon scaling for domain lifetime, incomplete-domain caps, and duration related behavior.";
            case "jjkbrpDomainPropertyEffectsEnabled" -> "Toggles addon domain property effects and their percent scaler: victim CE drain, blindness/slowness, caster Black Flash chance boost, RCT heal boost, and incomplete-domain Zone II/resistance buff. OFF disables these extra effects without disabling domains.";
            case "jjkbrpDomainMasteryCeDrainPropertyEnabled" -> "Enables the Domain Mastery CE Drain property. OFF marks the card disabled, keeps stored levels, blocks upgrades, and stops victim CE drain runtime effects.";
            case "jjkbrpDomainMasteryBfChancePropertyEnabled" -> "Enables the Domain Mastery Black Flash Chance property. OFF marks the card disabled, keeps stored levels, blocks upgrades, and stops domain Black Flash chance bonuses.";
            case "jjkbrpDomainMasteryRctHealPropertyEnabled" -> "Enables the Domain Mastery RCT Heal property. OFF marks the card disabled, keeps stored levels, blocks upgrades, and stops domain owner healing bonuses.";
            case "jjkbrpDomainMasteryBlindPropertyEnabled" -> "Enables the Domain Mastery Blind property. OFF marks the card disabled, keeps stored levels, blocks upgrades, and stops domain blindness effects.";
            case "jjkbrpDomainMasterySlowPropertyEnabled" -> "Enables the Domain Mastery Slow property. OFF marks the card disabled, keeps stored levels, blocks upgrades, and stops domain movement-slow effects.";
            case "jjkbrpDomainMasteryDurationPropertyEnabled" -> "Enables the Domain Mastery Duration property, including its Negative Modify path. OFF marks the card disabled, keeps stored levels, and makes duration scaling neutral.";
            case "jjkbrpDomainMasteryRadiusPropertyEnabled" -> "Enables the Domain Mastery Radius property, including its Negative Modify path. OFF marks the card disabled, keeps stored levels, and makes radius scaling neutral.";
            case "jjkbrpDomainMasteryBarrierPowerPropertyEnabled" -> "Enables the Domain Mastery Barrier Power property, including clash power scaling and Negative Modify. OFF marks the card disabled, keeps stored levels, and makes the property neutral.";
            case "jjkbrpDomainMasteryBarrierRefinementPropertyEnabled" -> "Enables the Domain Mastery Barrier Refinement property, including open-domain clash resistance and Negative Modify. OFF marks the card disabled, keeps stored levels, and makes the property neutral.";
            case "jjkbrpDomainMasteryCleaveCovenantEnabled" -> "Enables the special Cleave Covenant card in Domain Mastery. OFF blocks forging and disables the incomplete Shrine sure-hit covenant without deleting stored covenant data.";
            case "jjkbrpDomainBarrierFixesEnabled" -> "Enables addon guard logic for domain barrier creation, restore, cleanup, and expiration edge cases.";
            case "jjkbrpDomainOpenVfxEnabled" -> "Enables visual changes for open-domain casting and domain startup effects.";
            case "jjkbrpDomainLeashHudEnabled" -> "Shows the left-middle countdown HUD while a player is outside an incomplete or open domain but still inside the grace window.";
            case "jjkbrpDomainClashEnabled" -> "Enables the addon domain clash subsystem when two or more domains contest control.";
            case "jjkbrpDomainClashXpEnabled" -> "Allows mastery XP rewards to be granted from domain clash participation and resolution.";
            case "jjkbrpDomainClashHudEnabled" -> "Shows the domain clash HUD overlay with contest state, score, and timing information.";
            case "jjkbrpSukunaIncompleteSurehitEnabled" -> "Enables Sukuna incomplete-domain sure-hit adjustments and range scaling.";
            case "jjkbrpSukunaFugaRewardEnabled" -> "Enables the Sukuna Fuga reward logic, including dust reward scaling.";
            case "jjkbrpSukunaFugaCooldownBypassEnabled" -> "Allows the addon's Fuga reward path to bypass or relax the original cooldown gate.";
            case "jjkbrpSukunaStaleStateFixEnabled" -> "Enables cleanup for stale Sukuna/Fuga player state so old flags do not leak into later casts.";
            case "jjkbrpSukunaCleaveCovenantShrineGateEnabled" -> "Requires the active player to be a real Shrine user before Cleave Covenant can be shown, purchased, removed, or activated.";
            case "jjkbrpLimbSystemEnabled" -> "Master switch for limb loss, severing, debuffs, regeneration, drops, near-death, and limb rendering.";
            case "jjkbrpLimbSeveringEnabled" -> "Allows attacks to sever tracked limbs using the addon's chance and cooldown rules.";
            case "jjkbrpLimbNpcSeveringEnabled" -> "Allows only allowlisted JJC humanoid NPCs to lose tracked limbs from the same severing rules as players.";
            case "jjkbrpLimbDebuffsEnabled" -> "Applies gameplay penalties from missing arms or legs, including damage and movement modifiers.";
            case "jjkbrpLimbNpcItemDropsEnabled" -> "Forces non-player entities to drop held main-hand/offhand items when the matching arm is missing.";
            case "jjkbrpLimbRegenerationEnabled" -> "Allows RCT and recovery logic to regenerate missing limbs using the addon regen rates.";
            case "jjkbrpLimbHealRegrowEnabled" -> "Allows normal healing and direct HP recovery to start or continue limb regrowth for allowlisted NPCs. Players still need RCT/external RCT paths.";
            case "jjkbrpLimbExternalRctRegrowEnabled" -> "Allows output RCT from another entity to mark a player or allowlisted NPC for limb regrowth. Curse targets are still blocked when curse RCT blocking is enabled.";
            case "jjkbrpLimbHrSelfRegrowBlockEnabled" -> "Prevents Heavenly Restriction entities from regrowing limbs through their own healing or self RCT. External RCT can still regrow them if enabled.";
            case "jjkbrpLimbCurseRctRegrowBlockEnabled" -> "Prevents curse-like entities from regrowing limbs while affected by RCT, since base-mod RCT is offensive damage against curses.";
            case "jjkbrpLimbDropsEnabled" -> "Allows severed limb item/entity drops and related limb drop behavior.";
            case "jjkbrpNearDeathEnabled" -> "Enables near-death close-call detection, cooldown, heal threshold, and related RCT progression.";
            case "jjkbrpRctLevel3Enabled" -> "Enables RCT level 3 unlock/progression checks based on close calls.";
            case "jjkbrpRctAwakeningCutsceneEnabled" -> "Plays the cinematic RCT awakening cutscene when RCT level 3 unlocks. False grants the unlock without the presentation.";
            case "jjkbrpYutaCopySystemEnabled" -> "Master switch for Yuta copy mechanics, copied skills, mob copy, fake player support, and copy costs.";
            case "jjkbrpYutaLimbCopyEnabled" -> "Allows Yuta to gain copy progress from severed limb or hand related interactions.";
            case "jjkbrpYutaMobCopyEnabled" -> "Allows Yuta copy entries to be learned from mobs with limited uses and damage-share behavior.";
            case "jjkbrpYutaFakePlayerEnabled" -> "Enables the addon's fake-player support used by Yuta copy commands and automation safeguards.";
            case "jjkbrpYutaDomainSwordEnabled" -> "Enables Yuta domain sword copy behavior inside the addon's domain/copy systems.";
            case "jjkbrpYutaSurehitChangeCostEnabled" -> "Charges CE when Yuta changes the selected domain sure-hit while Authentic Mutual Love is already active.";
            case "jjkbrpYutaSurehitShrineVfxEnabled" -> "Enables the forced Shrine slash VFX fallback for Yuta's copied Shrine sure-hit inside Authentic Mutual Love.";
            case "jjkbrpRikaOwnerGuardEnabled" -> "Prevents Rika ownership edge cases by enforcing addon owner guard checks.";
            case "jjkbrpRikaCursedToolStorageEnabled" -> "Enables Rika's cursed-tool storage inventory, including storing, opening, cycling, retrieving, and the storage chest visuals.";
            case "jjkbrpComboSystemEnabled" -> "Enables the martial combo state machine for confirmed physical hits, finishers, and combo training rewards.";
            case "jjkbrpGrabEnabled" -> "Allows Grappler-trained players to use sneak plus physical attack at x8+: x8-x11 knockback punch, x12-x15 short beatdown tier.";
            case "jjkbrpBeatdownEnabled" -> "Allows grab beatdown chains, the x12 short beatdown tier, and the x16 full beatdown lock flurry.";
            case "jjkbrpCombatTrainingEnabled" -> "Enables martial XP, training points, and the Martial Training skill tree.";
            case "jjkbrpComboHudEnabled" -> "Shows the martial combo HUD with hit count, decay, grab, beatdown, and recovery state.";
            case "jjkbrpMartialDebugEnabled" -> "Enables extra martial hit-confirm diagnostics for testing physical attack and combo registration.";
            case "jjkbrpMartialConfirmGraceTicks" -> "Ticks after a physical punch where delayed hurt events may still confirm the martial combo hit.";
            case "jjkbrpMartialPerfectBlockEnabled" -> "Enables timing-based perfect block. A guard started just before a hit lands fully negates the damage.";
            case "jjkbrpMartialParryEnabled" -> "Enables the tighter parry window inside the perfect block, unlocking auto-counter and projectile deflect responses.";
            case "jjkbrpMartialAutoCounterEnabled" -> "Allows a successful parry against a physical melee attack to trigger an automatic Light_Chain counter.";
            case "jjkbrpMartialProjectileDeflectEnabled" -> "Allows a successful parry against a weak enough projectile to glance it sideways past the defender.";
            case "jjkbrpMartialBlockReductionEnabled" -> "Enables partial damage reduction for a normal held guard and for projectiles that exceed the deflect threshold.";
            case "jjkbrpMartialRctBeatdownInterruptEnabled" -> "Blocks or reduces RCT recovery while the player is locked in a beatdown.";
            case "jjkbrpMartialDodgeEscapeEnabled" -> "Allows an active dodge to break free of a beatdown lock when enough combo points are available.";
            case "jjkbrpMartialDodgeEnabled" -> "Master switch for the omnidirectional dodge: double-tap Shift plus a movement key with combo-point cost, cooldown, and i-frames.";
            case "jjkbrpMartialBeatdownClashEnabled" -> "Allows high-combo double-shift dodge-escape, plus eligible NPC contest rolls, to start a Beatdown_Clash session.";
            case "jjkbrpMartialSukunaClusterMinHits", "jjkbrpMartialClusterMinHits" -> "Minimum Sukuna slash hits held by one cluster before switching animations. Runtime clamp: 1 to the configured max cluster hits.";
            case "jjkbrpMartialSukunaClusterMaxHits", "jjkbrpMartialClusterMaxHits" -> "Maximum Sukuna slash hits held by one cluster before switching animations. Runtime clamp: 1 to 8, separate from the combo counter cap.";
            case "jjkbrpMartialBeatdownFullThreshold" -> "Combo hit threshold that routes sneak+attack into the full beatdown lock. Runtime clamp: x16 to the martial combo cap of 64, preserving x8-x11 knockback and x12-x15 short beatdown tiers.";
            case "jjkbrpMartialComboDecayWindowTicks" -> "Base ticks before a light-chain combo decays. Combo Mastery still adds its normal bonus on top.";
            case "jjkbrpMartialGrabHoldMaxTicks" -> "Base maximum grab-hold duration before the target is thrown or released.";
            case "jjkbrpMartialGrapplerHoldBonusTicks" -> "Extra grab-hold ticks added per Grappler level.";
            case "jjkbrpMartialBeatdownManualBaseHits" -> "Base manual beatdown punches allowed during a grab before Beatdown skill bonuses.";
            case "jjkbrpMartialBeatdownManualHitsPerLevel" -> "Extra manual beatdown punches added per Beatdown level.";
            case "jjkbrpMartialBeatdownAutoBaseHits" -> "Base hit count for the full automatic beatdown flurry before Beatdown skill bonuses.";
            case "jjkbrpMartialBeatdownAutoHitsPerLevel" -> "Extra automatic beatdown flurry hits added per Beatdown level.";
            case "jjkbrpMartialBeatdownHitIntervalTicks" -> "Ticks between normal beatdown or auto-counter damage hits. Lower values make beatdowns faster.";
            case "jjkbrpMartialSukunaBeatdownHitIntervalTicks" -> "Ticks between Sukuna-style slash beatdown hits. Lower values make slash beatdowns faster.";
            case "jjkbrpMartialBeatdownLockTicks" -> "Short combat/action lock refreshed on beatdown attackers and victims while a beatdown is active.";
            case "jjkbrpMartialHeavyFinisherWindupTicks" -> "Wind-up ticks before a normal combo heavy finisher lands.";
            case "jjkbrpMartialBeatdownFinisherTicks" -> "Wind-up ticks before a standard beatdown finisher lands.";
            case "jjkbrpMartialBeatdownLongFinisherTicks" -> "Wind-up ticks before a long beatdown finisher lands.";
            case "jjkbrpMartialRecoveryTicks" -> "Base recovery ticks after combo finishers and beatdown exits. Flow Control still reduces this value.";
            case "jjkbrpMartialHeavyFinisherDamagePercent" -> "Scales addon martial heavy-finisher damage.";
            case "jjkbrpMartialBeatdownPunchDamagePercent" -> "Scales each non-finisher beatdown punch damage after Beatdown skill ratio.";
            case "jjkbrpMartialBeatdownFinisherDamagePercent" -> "Scales beatdown finisher damage.";
            case "jjkbrpMartialBeatdownFinisherKnockbackPercent" -> "Scales beatdown finisher knockback.";
            case "jjkbrpMartialGrabKnockbackPunchDamagePercent" -> "Scales the x8-x11 grab knockback punch damage and clash knockback-punch damage.";
            case "jjkbrpMartialGrabKnockbackPunchKnockbackPercent" -> "Scales the x8-x11 grab knockback punch launch strength and clash knockback-punch launch strength.";
            case "jjkbrpMartialBeatdownBlackFlashDamagePercent" -> "Scales the Black Flash damage multiplier used by beatdown hits and beatdown finishers. 100 keeps the default 4x multiplier.";
            case "jjkbrpMartialBeatdownBlackFlashNormalHitChancePercent" -> "Percent of the current Black Flash chance used by non-finisher beatdown hits. Finishers use the full current chance.";
            case "jjkbrpMartialPerfectBlockWindowTicks" -> "Width of the perfect block timing window, measured from guard start. Default: 5 server ticks.";
            case "jjkbrpMartialParryWindowTicks" -> "Width of the stricter parry timing window inside the perfect block window. Default: 3 server ticks.";
            case "jjkbrpMartialBlockDamageRemainingPercent", "jjkbrpMartialBlockReductionPercent" -> "Percent of damage that remains on a normal held guard. Default: 50 percent.";
            case "jjkbrpMartialOverpowerProjectileDamageRemainingPercent" -> "Percent of damage that remains when a parried projectile exceeds the deflect threshold. Default: 50 percent.";
            case "jjkbrpMartialDeflectPowerThreshold" -> "Maximum projectile power that can be deflected on a parry. Default: 30; stronger projectiles are reduced instead.";
            case "jjkbrpMartialDeflectReleaseDelayTicks" -> "Legacy setting. Projectile deflect is now immediate and no longer holds projectiles before pushing them off-line.";
            case "jjkbrpMartialCounterVfxPercent" -> "Scales the white smoke burst used by counter beatdown hits. Default: 10 percent for minimal VFX.";
            case "jjkbrpMartialNpcBeatdownClashChancePercent" -> "Base percent chance for an eligible NPC beatdown victim to contest into Beatdown_Clash. Real NPCs are capped so normal x16 beatdowns still play; training dummies always contest.";
            case "jjkbrpMartialDodgeEscapeComboCost" -> "Combo points consumed when dodge-escape breaks a beatdown lock without entering Beatdown_Clash. Runtime floor: 12, cap: 64.";
            case "jjkbrpMartialDodgeComboCost" -> "Combo points consumed by each normal dodge. Runtime clamp: 0 to the martial combo cap of 64; this never spends Cursed Energy.";
            case "jjkbrpMartialDodgeStaminaCost" -> "Legacy alias for normal dodge combo-point cost. It maps to MARTIAL_DODGE_COMBO_COST and never spends stamina or Cursed Energy.";
            case "jjkbrpMartialDodgeCooldownTicks" -> "Cooldown between dodges. Default: 20 server ticks.";
            case "jjkbrpMartialDodgeIframeTicks" -> "Maximum dodge invulnerability window from Reflex training. Reflex 0 grants no i-frames. Default cap: 10 server ticks.";
            case "jjkbrpMartialDodgeDistance" -> "Dodge travel distance in hundredths of a block. Default: 90, meaning 0.90 blocks.";
            case "jjkbrpMartialDodgePingMarginTicks" -> "Ping compensation margin allowed when validating dodge input timestamps. Default: 4 server ticks.";
            case "jjkbrpMartialClashWindowTicks" -> "Beatdown_Clash mash window length. Default: 40 server ticks.";
            case "jjkbrpMartialClashComboThreshold" -> "Combo_Counter threshold that routes dodge-escape into Beatdown_Clash. Runtime clamp: 0 to the martial combo cap of 64.";
            case "jjkbrpMartialClashComboCost" -> "Combo points consumed when dodge-escape starts Beatdown_Clash. Runtime clamp: 0 to the martial combo cap of 64.";
            case "jjkbrpMartialDefenseXpEnabled" -> "Enables martial defense XP rewards for just-guard, parry, and perfect-dodge defensive actions.";
            case "jjkbrpQuestSystemEnabled" -> "Master switch for the martial quest system, including quest tracking, progress, and the Quest UI.";
            case "jjkbrpTodoBondingDebugEnabled" -> "Enables the temporary debug Todo bonding system: command-set bonding, target assist, and Todo Black Flash swap support.";
            case "jjkbrpTodoBondingMax" -> "Maximum Todo bonding value. Todo only assists at this max value until a real bonding quest system exists.";
            case "jjkbrpTodoBondingCommandRadiusBlocks" -> "Default radius used by the Todo bonding debug command when no radius is supplied.";
            case "jjkbrpTodoBondingAssistRadiusBlocks" -> "Maximum distance from the owner where a max-bond Todo can receive attack-assist and Black Flash setup orders.";
            case "jjkbrpTodoBondingTargetMemoryTicks" -> "Ticks that the player/Todo remember the last attacked target for Todo assist and Black Flash setup.";
            case "jjkbrpTodoBondingApproachSpeedPercent" -> "Percent speed used when bonded Todo rushes the player's current target before a timed Black Flash release.";
            case "jjkbrpTodoBondingBlackFlashSwapRangeBlocks" -> "Maximum Todo-to-target distance allowed for the Black Flash Boogie Woogie swap assist.";
            case "jjkbrpTodoBondingClapVolumePercent" -> "Volume percent for Todo's Black Flash assist clap. Higher values make the clap audible from farther away.";
            case "jjkbrpColoredGlowEnabled" -> "Master switch for addon-colored vanilla glow outlines driven by scoreboard team colors.";
            case "jjkbrpBlackFlashColoredGlowEnabled" -> "Shows dark red vanilla glow on both attacker and target when a Black Flash hit is confirmed.";
            case "jjkbrpIframeColoredGlowEnabled" -> "Shows white vanilla glow during dodge i-frames and perfect-dodge windows.";
            case "jjkbrpTodoTargetColoredGlowEnabled" -> "Shows green vanilla glow on the enemy that max-bond Todo is currently assisting against.";
            case "jjkbrpMartialXpRatePercent" -> "Scales all martial combat XP gains. 100 keeps the default addon rate.";
            case "jjkbrpMartialXpConversionThreshold" -> "Amount of martial combat XP required to convert into one training point.";
            case "jjkbrpMartialXpLightHitPercent" -> "Scales the martial XP awarded by light hits relative to the base hit value. 100 keeps the default.";
            case "jjkbrpMartialAntiFarmCooldownTicks" -> "Anti-farm cooldown, in server ticks, before repeated hits on the same target grant martial XP again.";
            case "jjkbrpMartialDefenseXpJustGuard" -> "Martial defense XP granted for a successful just-guard.";
            case "jjkbrpMartialDefenseXpParry" -> "Martial defense XP granted for a successful parry.";
            case "jjkbrpMartialDefenseXpPerfectDodge" -> "Martial defense XP granted for a successful perfect dodge.";
            case "jjkbrpNpcCombatBrainEnabled" -> "Master switch for addon NPC combat intelligence: martial ticking, grab/beatdown intent, guard, dodge, and technique adapters.";
            case "jjkbrpNpcUtilityBrainEnabled" -> "Uses one scored combat decision per NPC brain tick instead of independent random rolls, so NPCs commit to defense, melee, mobility, or technique pressure intentionally.";
            case "jjkbrpNpcGenericTechniqueAdapterEnabled" -> "Lets proven base-mod NPC AI procedures read the addon's utility-brain timing through the original UseCursedTechnique lever.";
            case "jjkbrpNpcMartialComboEnabled" -> "Allows JJC NPCs to run the same martial combo state machine as players when their physical hits connect.";
            case "jjkbrpNpcMartialProfileFloorsEnabled" -> "Lets the NPC brain assign grade-based martial skill floors. Disable this for raw/debug NBT tests such as forcing Guard Refinement Lv0 on an NPC.";
            case "jjkbrpNpcGrabBeatdownEnabled" -> "Allows eligible JJC NPCs to intentionally crouch during close physical combat so combo thresholds can route into grab and beatdown.";
            case "jjkbrpNpcDirectMartialOpenersEnabled" -> "Lets eligible NPCs start grab and beatdown directly from AI decisions instead of needing player-style combo thresholds first.";
            case "jjkbrpNpcGuardEnabled" -> "Allows the addon NPC brain to start base-mod guard against committed melee hits or incoming projectiles.";
            case "jjkbrpNpcDodgeEnabled" -> "Allows eligible JJC NPCs to perform active dodge movement with i-frames when an incoming hit is about to land.";
            case "jjkbrpNpcProjectileReactionEnabled" -> "Lets NPCs scan nearby projectile/ranged-ammo threats and choose a timed guard/parry or dodge before impact.";
            case "jjkbrpNpcForcedHostileDamageBypassEnabled" -> "Allows the debug forced-hostile command to bypass same-faction attack rejection so NPC-vs-NPC tests keep dealing damage.";
            case "jjkbrpNpcEliteMaxMartialEnabled" -> "Lets named elite/boss JJC NPCs receive higher martial profile floors by identity. Disable for grade-only NPC martial profiling.";
            case "jjkbrpNpcPiercingBloodAdapterEnabled" -> "Lets Choso/Yuji-family NPCs drive the addon's Piercing Blood hold/release input, including normal and crouch variants.";
            case "jjkbrpNpcGojoAdapterEnabled" -> "Lets Gojo NPCs bias skill selection toward addon-aware Red/Blue/Purple/Unlimited Void casts and hold/release timing.";
            case "jjkbrpNpcGojoAdvancedTechniquesEnabled" -> "Lets Gojo NPCs use addon advanced branches: full-charge crouch Red teleport, full-charge crouch Blue aim/control, and low-HP Infinity Purple fusion setup.";
            case "jjkbrpNpcGojoTacticalTeleportEnabled" -> "Allows Gojo NPCs to blink around combat targets when stuck, too close, or setting up ranged techniques.";
            case "jjkbrpNpcYutaAntiDefenseToolEnabled" -> "Lets NPC Yuta use upgraded Rika's cursed-tool storage visual, roll either Inverted Spear of Heaven or Black Rope, and keep that anti-defense tool permanently against Infinity-like technique defense.";
            case "jjkbrpNpcDomainClashSpectatorHudEnabled" -> "Shows the domain clash HUD to nearby players when both clashing domain casters are NPCs.";
            case "jjkbrpNpcCombatBrainIntervalTicks" -> "Server tick interval between normal NPC combat-brain decisions. Lower values react faster but do more work.";
            case "jjkbrpNpcGrabChancePercent" -> "Chance that an eligible NPC with x8-x15 martial combo will attempt a grab route on its next close physical hit.";
            case "jjkbrpNpcBeatdownChancePercent" -> "Upper chance ceiling for NPC beatdown routes. Actual beatdown chance starts very low, then ramps with combat time, missing HP, elite grade, and confirmed combo state.";
            case "jjkbrpNpcGuardChancePercent" -> "Chance that an eligible NPC starts guard against a committed close-range hit.";
            case "jjkbrpNpcDodgeChancePercent" -> "Chance that an eligible NPC converts an incoming hit into a dodge i-frame response when off cooldown.";
            case "jjkbrpNpcDodgeCooldownTicks" -> "Base shared cooldown between addon-driven NPC guard and dodge reactions, in server ticks. Weak NPCs react slower; elite/max-dodge NPCs approach player dodge cadence unless this value is set very high.";
            case "jjkbrpNpcProjectileReactionChancePercent" -> "Base chance that an eligible NPC reacts to a detected incoming projectile with guard/parry or dodge. Strong NPCs scale upward, capped at 95 percent.";
            case "jjkbrpNpcGojoTeleportChancePercent" -> "Base chance that Gojo NPC tactical AI uses a blink reposition when its combat spacing calls for it.";
            case "jjkbrpNpcPiercingBloodHoldTicks" -> "How long NPCs hold Piercing Blood before release. Crouch casts use this as their charge time.";
            case "jjkbrpNpcPiercingBloodCrouchChancePercent" -> "Chance that an NPC Piercing Blood cast latches the crouch homing-burst variant instead of the normal hold beam.";
            case "jjkbrpNpcGojoDecisionChancePercent" -> "Chance that the addon NPC brain overrides an idle Gojo NPC's next action with a Gojo technique adapter decision.";
            case "jjkbrpNpcGojoHoldTicks" -> "How long the addon Gojo NPC adapter holds chargeable Gojo techniques before releasing them.";
            case "jjkbrpNpcYutaAntiDefenseDamageTakenPercent" -> "Damage percent NPC Yuta takes after permanently switching to an anti-defense cursed tool. 35 means Yuta receives 35 percent of incoming hurt damage.";
            case "jjkbrpHudOverlaysEnabled" -> "Master switch for addon HUD overlays and world-space UI such as cooldown, Black Flash, near-death, domain clash, and technique text boxes.";
            case "jjkbrpSkillWheelEnabled" -> "Enables the radial skill wheel and choose-skill packet flow. False blocks opening and selection through the wheel.";
            case "jjkbrpSkillWheelSoundsEnabled" -> "Master switch for all skill wheel sounds: open, hover, page turn, choose type, and chime.";
            case "jjkbrpSkillWheelVisualEffectsEnabled" -> "Master switch for all skill wheel visuals: animation, backdrop, cooldown overlay, flash, and particles.";
            case "jjkbrpTechniqueChantBubblesEnabled" -> "Shows world-space manga text boxes beside players and NPCs for technique chants and activation names. Physical Attack moves are excluded.";
            case "jjkbrpTechniqueVoicelinesEnabled" -> "Plays synced JP technique voice lines for supported chants and activations so nearby players can hear them.";
            case "jjkbrpCooldownHudEnabled" -> "Shows the addon cooldown HUD overlay for tracked skill cooldowns.";
            case "jjkbrpBlackFlashHudEnabled" -> "Shows Black Flash timing, flow, and feedback HUD elements.";
            case "jjkbrpNearDeathHudEnabled" -> "Shows near-death and close-call HUD feedback when those systems are active.";
            case "jjkbrpLimbRenderingEnabled" -> "Enables client-side limb loss rendering and visual limb state sync.";
            case "jjkbrpLimbGeoRenderingEnabled" -> "Enables GeckoLib bone hiding for JJC NPC limb, armor, and held-item visuals.";
            case "jjkbrpSkillWheelSoundVolumePercent" -> "Scales every skill wheel sound. 100 is default volume; 0 mutes wheel sounds without disabling the UI.";
            case "jjkbrpSkillWheelParticleCountPercent" -> "Scales all choose-skill particle counts. 100 keeps 24 dust, 8 enchant, and 6 end-rod particles.";
            case "jjkbrpSkillWheelAnimationSpeedPercent" -> "Scales skill wheel opening and pulse animation speed. 100 is default; higher is faster.";
            case "jjkbrpGojoRedDamagePercent" -> "Scales Gojo Red damage. 100 keeps the base addon value.";
            case "jjkbrpGojoRedRadiusPercent" -> "Scales the Red explosion or hit radius used by the addon.";
            case "jjkbrpGojoRedKnockbackPercent" -> "Scales Red knockback strength on affected targets.";
            case "jjkbrpGojoRedSpeedPercent" -> "Scales Red projectile movement speed.";
            case "jjkbrpGojoRedRangePercent" -> "Scales Red projectile travel range before it expires.";
            case "jjkbrpGojoBlueDamagePercent" -> "Scales Gojo Blue damage from the addon's Blue logic.";
            case "jjkbrpGojoBluePullRadiusPercent" -> "Scales the radius in which Blue pulls entities.";
            case "jjkbrpGojoBluePullStrengthPercent" -> "Scales Blue attraction force applied to nearby entities.";
            case "jjkbrpGojoBlueAimDurationTicks" -> "Sets how long Blue can stay in the aiming/startup state, in server ticks.";
            case "jjkbrpGojoBlueLingerDurationTicks" -> "Sets how long Blue lingers after activation, in server ticks.";
            case "jjkbrpGojoBlueBlockBreakIntervalTicks" -> "Sets the tick interval between Blue block-break attempts. Lower breaks more often.";
            case "jjkbrpGojoPurpleCeThreshold" -> "Required CE threshold before Hollow Purple fusion is allowed.";
            case "jjkbrpGojoPurpleCeCost" -> "CE consumed when the addon's Hollow Purple fusion succeeds.";
            case "jjkbrpGojoPurpleHpThresholdPercent" -> "Minimum HP percent condition used by the addon's Hollow Purple fusion gate.";
            case "jjkbrpInfinityCrusherRadiusPercent" -> "Scales Infinity Crusher area of effect radius.";
            case "jjkbrpInfinityCrusherDamagePercent" -> "Scales Infinity Crusher damage.";
            case "jjkbrpInfinityCrusherCeDrainPercent" -> "Scales the CE drain caused by Infinity Crusher.";
            case "jjkbrpInfinityCrusherLockThresholdTicks" -> "Ticks a target must remain locked before Infinity Crusher reaches its lock threshold.";
            case "jjkbrpGojoTeleportCeCost" -> "CE cost paid when Gojo teleport is used.";
            case "jjkbrpGojoTeleportCooldownTicks" -> "Cooldown after Gojo teleport, in server ticks.";
            case "jjkbrpGojoTeleportRangeBlocks" -> "Maximum Gojo teleport distance in blocks.";
            case "jjkbrpGojoTeleportDelayTicks" -> "Startup delay before Gojo teleport resolves, in server ticks.";
            case "jjkbrpPiercingBloodReworkEnabled" -> "Enables addon Piercing Blood behavior: hold-steered normal beam and crouch impact burst with homing blood shards.";
            case "jjkbrpPiercingBloodBeamLengthBlocks" -> "Maximum travel distance for the normal beam and the crouch pre-burst shot, in blocks.";
            case "jjkbrpPiercingBloodMaxDurationTicks" -> "Maximum hold duration for normal Piercing Blood. Default: 100 ticks, or 5 seconds.";
            case "jjkbrpPiercingBloodDamageFloorPercent" -> "Minimum normal-beam damage percent after duration decay. 25 means the beam decays down to 25 percent of initial damage.";
            case "jjkbrpPiercingBloodCatchUpPercent" -> "How strongly the normal beam head steers toward the current aim direction each tick. Head speed is still capped to prevent teleporting.";
            case "jjkbrpPiercingBloodMaxChargeTicks" -> "Piercing Blood charge time for normal auto-fire and crouch maximum shard count. Default: 80 ticks, or 4 seconds.";
            case "jjkbrpPiercingBloodMaxShardCount" -> "Legacy display cap for crouch burst. The current rework grants no free crouch shards and caps Piercing Blood at 10 charged blood entities.";
            case "jjkbrpPiercingBloodShardsPerTargetCap" -> "Maximum number of crouch homing shards allowed to chase the same target at once.";
            case "jjkbrpPiercingBloodRadiusMinBlocks" -> "Minimum operating radius for crouch homing shard behavior.";
            case "jjkbrpPiercingBloodRadiusMaxBlocks" -> "Maximum operating radius for crouch homing shard behavior.";
            case "jjkbrpPiercingBloodShardLifetimeTicks" -> "Lifetime of each crouch homing blood shard. Default: 210 ticks, or 10.5 seconds.";
            case "jjkbrpPiercingBloodParticleBudget" -> "Maximum particles emitted by one Piercing Blood VFX call. Higher values make beam/trail/impact denser.";
            case "jjkbrpPiercingBloodNormalHoldMaxCePerSecond" -> "Extra CE drained per second at the end of a full normal Piercing Blood hold. The drain ramps up from 0 to this value.";
            case "jjkbrpPiercingBloodCrouchChargeMaxCePerSecond" -> "Extra CE drained per second at full crouch Piercing Blood charge. Holding after full charge keeps draining at this value.";
            case "jjkbrpPiercingBloodConvergenceCostReductionPercent" -> "Percent reduction applied to Piercing Blood's extra hold/charge CE drain when a matching Convergence BloodBall is consumed. 50 halves the added drain.";
            case "jjkbrpPiercingBloodShardNpcCounterEnabled" -> "Allows non-player mobs targeted by crouch homing blood shards to occasionally strike the shard entity and destroy it.";
            case "jjkbrpPiercingBloodShardNpcCounterChancePercent" -> "Per-check chance for a targeted non-player mob to counterattack a nearby crouch blood shard.";
            case "jjkbrpBlackFlashTimingRedSizeBasis" -> "Normal Black Flash red timing window size in basis points. 10000 means a full period.";
            case "jjkbrpBlackFlashYujiRedSizeBasis" -> "Yuji-specific Black Flash red timing window size in basis points.";
            case "jjkbrpBlackFlashTimingPeriodTicks" -> "Length of the normal Black Flash timing cycle, in server ticks.";
            case "jjkbrpBlackFlashYujiPeriodTicks" -> "Length of Yuji's Black Flash timing cycle, in server ticks.";
            case "jjkbrpBlackFlashGuaranteeTimeoutTicks" -> "How long the guaranteed Black Flash opportunity may wait before expiring, in ticks.";
            case "jjkbrpBlackFlashFlowMax" -> "Maximum Black Flash flow stack or streak value tracked by the addon.";
            case "jjkbrpBlackFlashFlowCooldownTicks" -> "Cooldown before Black Flash flow can be refreshed or reused, in server ticks.";
            case "jjkbrpBlackFlashProcChancePercent" -> "Scales the chance for eligible Black Flash processing. 100 keeps the addon default.";
            case "jjkbrpBlackFlashNormalCapCentiPercent" -> "Normal Black Flash chance cap in hundredths of a percent. 250 means 2.50 percent.";
            case "jjkbrpBlackFlashYujiCapCentiPercent" -> "Yuji Black Flash chance cap in hundredths of a percent. 500 means 5.00 percent.";
            case "jjkbrpBlackFlashDeepConcentrationOvercapEnabled" -> "Allows the Deep Concentration effect to use its own higher Black Flash chance caps instead of the normal/Yuji caps.";
            case "jjkbrpBlackFlashDeepConcentrationNormalCapCentiPercent" -> "Black Flash chance cap while Deep Concentration is active for non-Yuji users, in hundredths of a percent. 1000 means 10.00 percent.";
            case "jjkbrpBlackFlashDeepConcentrationYujiCapCentiPercent" -> "Black Flash chance cap while Deep Concentration is active for Yuji users, in hundredths of a percent. 1500 means 15.00 percent.";
            case "jjkbrpBlackFlashMasteryThresholdPercent" -> "Scales the threshold needed for Black Flash mastery progression.";
            case "jjkbrpBlackFlashImpactAlphaPercent" -> "Scales opacity of the Black Flash impact frames. 100 keeps the default; 0 hides the frame image without disabling text.";
            case "jjkbrpBlackFlashImpactSoundVolumePercent" -> "Scales the synchronized Black Flash impact-frame sound sequence. 100 keeps the default; 0 mutes it.";
            case "jjkbrpBlackFlashImpactSpeedPercent" -> "Scales impact-frame playback speed. 100 keeps the default; higher is faster, lower makes the frame sequence linger.";
            case "jjkbrpBlackFlashImpactBlurPercent" -> "Scales the soft ghost layer behind the Black Flash impact image. 100 keeps the default; 0 removes the blur-like edge softness.";
            case "jjkbrpBlackFlashImpactOverscanPixels" -> "Extra pixels added around the impact-frame image to avoid edge gaps across unusual aspect ratios. Default: 10.";
            case "jjkbrpDomainIncompleteCostPercent" -> "CE cost multiplier for incomplete domain casts. 55 means 55 percent of the base cost.";
            case "jjkbrpDomainClosedCostPercent" -> "CE cost multiplier for closed domain casts.";
            case "jjkbrpDomainOpenCostPercent" -> "CE cost multiplier for open domain casts.";
            case "jjkbrpDomainRadiusPercent" -> "Scales domain radius for addon-managed domain forms.";
            case "jjkbrpDomainDurationPercent" -> "Scales active domain duration for addon-managed domain behavior.";
            case "jjkbrpDomainOpenRangePercent" -> "Scales open-domain range and interaction distance.";
            case "jjkbrpDomainOpenSurehitPercent" -> "Scales open-domain sure-hit reach or strength used by the addon.";
            case "jjkbrpDomainPropertyEffectPercent" -> "Scales extra domain property effects applied by addon logic.";
            case "jjkbrpDomainIncompleteCooldownCapTicks" -> "Caps incomplete-domain cooldown at this many server ticks.";
            case "jjkbrpDomainRangeCancelPercent" -> "Scales the range check used when cancelling or cleaning domain behavior.";
            case "jjkbrpDomainLeashGraceTicks" -> "Ticks a player may stay outside an incomplete or open domain before it cancels. Default: 60 ticks, or 3 seconds.";
            case "jjkbrpDomainClashDurationTicks" -> "Overrides domain clash duration in ticks. 0 lets the addon choose its default duration.";
            case "jjkbrpDomainClashSampleIntervalTicks" -> "Ticks between domain clash strength samples. Lower updates contest state more often.";
            case "jjkbrpDomainClashTieThresholdPercent" -> "Percent threshold used to decide whether a domain clash is close enough to count as a tie.";
            case "jjkbrpDomainClashXpPercent" -> "Scales mastery XP granted by domain clash results.";
            case "jjkbrpSukunaFugaDustRewardPercent" -> "Scales the dust reward granted by the addon's Sukuna Fuga reward path.";
            case "jjkbrpSukunaIncompleteSurehitRangePercent" -> "Scales Sukuna incomplete-domain sure-hit range.";
            case "jjkbrpLimbSeverChancePercent" -> "Scales the chance that eligible hits sever a limb.";
            case "jjkbrpBeatdownAnimationFadeTicks" -> "Crossfade length (server ticks) blended between beatdown punch animations so the flurry transitions smoothly instead of snapping. 0 disables the fade.";
            case "jjkbrpNearDeathVitalSeverEnabled" -> "Hidden mechanic: when Near-Death triggers, also randomly sever (and start reversing) the head or torso for dramatic effect.";
            case "jjkbrpLimbSeverSpecialMultiplierPercent" -> "Extra sever-chance multiplier for special hits: weapons/blades, Sukuna Cleave & Dismantle, and domain sure-hits. 300 = 3x the normal chance.";
            case "jjkbrpLimbHrPlayerSeverChancePercent" -> "Multiplier applied to player limb sever chance when the victim has Heavenly Restriction. 12 means 12 percent of the normal rolled chance.";
            case "jjkbrpLimbHrNpcSeverChancePercent" -> "Multiplier applied to NPC limb sever chance when the victim has Heavenly Restriction. 4 means 4 percent of the normal rolled chance.";
            case "jjkbrpLimbClothesRecoverySeconds" -> "Seconds a freshly regrown limb stays bare before clothing/armor returns. 0 keeps it bare until the player respawns after death.";
            case "jjkbrpLimbSeverCooldownTicks" -> "Cooldown between limb sever attempts, in server ticks.";
            case "jjkbrpLimbBloodDripTicks" -> "Duration or interval budget for blood drip effects after limb damage, in ticks.";
            case "jjkbrpLimbRegenRatePercent" -> "Scales general limb regeneration speed.";
            case "jjkbrpLimbNpcRegenRatePercent" -> "Scales NPC limb regeneration speed relative to player speed. 200 means NPC limbs regrow twice as fast.";
            case "jjkbrpLimbHealRegenPercent" -> "Scales limb regrowth progress gained from normal healing or direct HP recovery.";
            case "jjkbrpLimbExternalRctMarkTicks" -> "Ticks that an external output-RCT pulse keeps a target marked as externally healed for limb regrowth. Default: 12 ticks.";
            case "jjkbrpLimbZoneRegenPercent" -> "Scales limb regeneration gained from zone or environment based recovery.";
            case "jjkbrpLimbArmDamagePenaltyPercent" -> "Scales damage penalty from missing or damaged arms.";
            case "jjkbrpLimbLegSlowPenaltyPercent" -> "Scales movement slow penalty from missing or damaged legs.";
            case "jjkbrpNearDeathWindowTicks" -> "Time window for detecting a near-death close call, in server ticks.";
            case "jjkbrpNearDeathCooldownTicks" -> "Cooldown before the same player can gain another near-death close call, in ticks.";
            case "jjkbrpNearDeathHealThresholdHalfHearts" -> "Heal threshold for near-death handling, measured in half-hearts.";
            case "jjkbrpRctLevel3CloseCallsRequired" -> "Number of close calls required before RCT level 3 progression unlocks.";
            case "jjkbrpRctLevel3CloseCallCooldownTicks" -> "Cooldown between close calls counted toward RCT level 3, in ticks.";
            case "jjkbrpYutaMobCopyUses" -> "Number of uses granted to a copied mob technique.";
            case "jjkbrpYutaCopyCooldownPercent" -> "Scales cooldowns applied to Yuta copied techniques.";
            case "jjkbrpYutaCopyCostPercent" -> "Scales CE costs for Yuta copied techniques.";
            case "jjkbrpYutaHandDropChancePercent" -> "Scales the chance for hand or limb drops used by Yuta copy progress.";
            case "jjkbrpYutaMobCopyDamageSharePercent" -> "Percent of damage sharing applied by Yuta mob copy behavior.";
            case "jjkbrpYutaCopySuccessChancePercent" -> "Scales the chance that an eligible Yuta copy attempt succeeds.";
            case "jjkbrpYutaSurehitChangeCostPercent" -> "Scales the copied skill CE cost charged when Yuta changes sure-hit during an active domain. 100 means full copied cost.";
            default -> genericDescriptionFor(label, id);
        };
    }

    private static String genericDescriptionFor(String label, String id) {
        String lower = id.toLowerCase(Locale.ROOT);
        if (lower.endsWith("enabled")) return "Enables or disables " + label + " at runtime.";
        if (lower.endsWith("percent")) return "Scales " + label + ". 100 keeps the default addon value.";
        if (lower.endsWith("ticks")) return "Adjusts " + label + " in server ticks.";
        if (lower.endsWith("basis")) return "Adjusts " + label + " in basis points.";
        if (lower.endsWith("blocks")) return "Adjusts " + label + " in blocks.";
        return "Runtime tuning rule for " + label + ".";
    }

    public static int intValue(LevelAccessor world, GameRules.Key<GameRules.IntegerValue> rule, int fallback) {
        if (world instanceof Level level) {
            try {
                return level.getGameRules().getInt(rule);
            } catch (Exception ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static void updateClientSyncedRules(List<RuleSnapshot> snapshots) {
        if (snapshots == null || snapshots.isEmpty()) {
            clientSyncedValues = Collections.emptyMap();
            return;
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (RuleSnapshot snapshot : snapshots) {
            if (snapshot != null && snapshot.id() != null && snapshot.value() != null) {
                values.put(snapshot.id(), snapshot.value());
            }
        }
        clientSyncedValues = Collections.unmodifiableMap(values);
    }

    public static boolean clientEnabled(LevelAccessor fallbackWorld, GameRules.Key<GameRules.BooleanValue> rule) {
        return clientBoolean(fallbackWorld, ADDON_ENABLED, true) && clientBoolean(fallbackWorld, rule, true);
    }

    @SafeVarargs
    public static boolean clientEnabled(LevelAccessor fallbackWorld, GameRules.Key<GameRules.BooleanValue> first, GameRules.Key<GameRules.BooleanValue>... rest) {
        if (!clientEnabled(fallbackWorld, first)) {
            return false;
        }
        for (GameRules.Key<GameRules.BooleanValue> rule : rest) {
            if (!clientBoolean(fallbackWorld, rule, true)) {
                return false;
            }
        }
        return true;
    }

    public static int clientIntValue(LevelAccessor fallbackWorld, GameRules.Key<GameRules.IntegerValue> rule, int fallback) {
        String cached = clientSyncedValues.get(rule.getId());
        if (cached != null) {
            try {
                return Integer.parseInt(cached.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return intValue(fallbackWorld, rule, fallback);
    }

    private static boolean clientBoolean(LevelAccessor fallbackWorld, GameRules.Key<GameRules.BooleanValue> rule, boolean fallback) {
        String cached = clientSyncedValues.get(rule.getId());
        if (cached != null) {
            return Boolean.parseBoolean(cached.trim());
        }
        return rawBoolean(fallbackWorld, rule, fallback);
    }

    public static int intValue(Entity entity, GameRules.Key<GameRules.IntegerValue> rule, int fallback) {
        return entity == null ? fallback : intValue(entity.level(), rule, fallback);
    }

    public static double percent(LevelAccessor world, GameRules.Key<GameRules.IntegerValue> rule, int fallbackPercent) {
        return Math.max(0, intValue(world, rule, fallbackPercent)) / 100.0D;
    }

    public static double percent(Entity entity, GameRules.Key<GameRules.IntegerValue> rule, int fallbackPercent) {
        return Math.max(0, intValue(entity, rule, fallbackPercent)) / 100.0D;
    }

    public static float percentFloat(Entity entity, GameRules.Key<GameRules.IntegerValue> rule, int fallbackPercent) {
        return (float)percent(entity, rule, fallbackPercent);
    }

    public static double basis(LevelAccessor world, GameRules.Key<GameRules.IntegerValue> rule, int fallbackBasis) {
        return Math.max(0, intValue(world, rule, fallbackBasis)) / 10000.0D;
    }

    public static double basis(Entity entity, GameRules.Key<GameRules.IntegerValue> rule, int fallbackBasis) {
        return entity == null ? fallbackBasis / 10000.0D : basis(entity.level(), rule, fallbackBasis);
    }

    public static int positiveInt(Entity entity, GameRules.Key<GameRules.IntegerValue> rule, int fallback) {
        return Math.max(1, intValue(entity, rule, fallback));
    }

    public static int positiveInt(LevelAccessor world, GameRules.Key<GameRules.IntegerValue> rule, int fallback) {
        return Math.max(1, intValue(world, rule, fallback));
    }

    public static int nonNegativeInt(Entity entity, GameRules.Key<GameRules.IntegerValue> rule, int fallback) {
        return Math.max(0, intValue(entity, rule, fallback));
    }

    public static int nonNegativeInt(LevelAccessor world, GameRules.Key<GameRules.IntegerValue> rule, int fallback) {
        return Math.max(0, intValue(world, rule, fallback));
    }

    public static int clampedInt(Entity entity, GameRules.Key<GameRules.IntegerValue> rule, int fallback, int min, int max) {
        return entity == null ? clamp(fallback, min, max) : clampedInt(entity.level(), rule, fallback, min, max);
    }

    public static int clampedInt(LevelAccessor world, GameRules.Key<GameRules.IntegerValue> rule, int fallback, int min, int max) {
        return clamp(intValue(world, rule, fallback), min, max);
    }

    public static double clampedPercent(LevelAccessor world, GameRules.Key<GameRules.IntegerValue> rule, int fallbackPercent) {
        return clampedInt(world, rule, fallbackPercent, 0, 100) / 100.0D;
    }

    public static double clampedPercent(Entity entity, GameRules.Key<GameRules.IntegerValue> rule, int fallbackPercent) {
        return clampedInt(entity, rule, fallbackPercent, 0, 100) / 100.0D;
    }

    public static double blackFlashNormalCapPercent(Entity entity) {
        return nonNegativeInt(entity, BLACK_FLASH_NORMAL_CAP_CENTIPERCENT, 250) / 100.0D;
    }

    public static double blackFlashYujiCapPercent(Entity entity) {
        return nonNegativeInt(entity, BLACK_FLASH_YUJI_CAP_CENTIPERCENT, 500) / 100.0D;
    }

    public static boolean blackFlashDeepConcentrationOvercap(Entity entity) {
        return enabled(entity, BLACK_FLASH_ENABLED, BLACK_FLASH_DEEP_CONCENTRATION_OVERCAP_ENABLED);
    }

    public static double blackFlashDeepConcentrationNormalCapPercent(Entity entity) {
        return Math.min(100.0D, nonNegativeInt(entity, BLACK_FLASH_DEEP_CONCENTRATION_NORMAL_CAP_CENTIPERCENT, 1000) / 100.0D);
    }

    public static double blackFlashDeepConcentrationYujiCapPercent(Entity entity) {
        return Math.min(100.0D, nonNegativeInt(entity, BLACK_FLASH_DEEP_CONCENTRATION_YUJI_CAP_CENTIPERCENT, 1500) / 100.0D);
    }

    public static double blackFlashCapPercent(Entity entity, boolean yuji, boolean deepConcentration) {
        if (deepConcentration && blackFlashDeepConcentrationOvercap(entity)) {
            return yuji ? blackFlashDeepConcentrationYujiCapPercent(entity) : blackFlashDeepConcentrationNormalCapPercent(entity);
        }
        return yuji ? blackFlashYujiCapPercent(entity) : blackFlashNormalCapPercent(entity);
    }

    private static int clamp(int value, int min, int max) {
        int low = Math.min(min, max);
        int high = Math.max(min, max);
        return Math.max(low, Math.min(high, value));
    }

    public static int martialSukunaClusterMinHits(Entity entity) {
        return entity == null ? 2 : martialSukunaClusterMinHits(entity.level());
    }

    public static int martialSukunaClusterMinHits(LevelAccessor world) {
        return clampedInt(world, MARTIAL_SUKUNA_CLUSTER_MIN_HITS, 2, 1, martialSukunaClusterMaxHits(world));
    }

    public static int martialSukunaClusterMaxHits(Entity entity) {
        return entity == null ? 3 : martialSukunaClusterMaxHits(entity.level());
    }

    public static int martialSukunaClusterMaxHits(LevelAccessor world) {
        return clampedInt(world, MARTIAL_SUKUNA_CLUSTER_MAX_HITS, 3, 1, MARTIAL_SUKUNA_CLUSTER_MAX_HITS_CAP);
    }

    public static int martialBeatdownFullThreshold(Entity entity) {
        return entity == null ? ComboConstants.STAGGER_REQUIRED_HITS : martialBeatdownFullThreshold(entity.level());
    }

    public static int martialBeatdownFullThreshold(LevelAccessor world) {
        return clampedInt(world, MARTIAL_BEATDOWN_FULL_THRESHOLD, 16, ComboConstants.STAGGER_REQUIRED_HITS, ComboConstants.COMBO_HIT_MAX);
    }

    public static int martialDodgeComboCost(Entity entity) {
        return clampedInt(entity, MARTIAL_DODGE_COMBO_COST, 1, 0, ComboConstants.COMBO_HIT_MAX);
    }

    public static int martialDodgeEscapeComboCost(Entity entity) {
        return clampedInt(entity, MARTIAL_DODGE_ESCAPE_COMBO_COST, 12, 0, ComboConstants.COMBO_HIT_MAX);
    }

    public static int martialClashComboThreshold(Entity entity) {
        return clampedInt(entity, MARTIAL_CLASH_COMBO_THRESHOLD, 12, 0, ComboConstants.COMBO_HIT_MAX);
    }

    public static int martialClashComboCost(Entity entity) {
        return clampedInt(entity, MARTIAL_CLASH_COMBO_COST, 12, 0, ComboConstants.COMBO_HIT_MAX);
    }

    public static int martialClashWindowTicks(Entity entity) {
        return clampedInt(entity, MARTIAL_CLASH_WINDOW_TICKS, 40,
                BeatdownClashSystem.MIN_CLASH_WINDOW_TICKS, BeatdownClashSystem.MAX_CLASH_WINDOW_TICKS);
    }

    public static int martialBeatdownHitIntervalTicks(Entity entity) {
        return positiveInt(entity, MARTIAL_BEATDOWN_HIT_INTERVAL_TICKS, ComboConstants.STAGGER_HIT_INTERVAL);
    }

    public static int martialSukunaBeatdownHitIntervalTicks(Entity entity) {
        return positiveInt(entity, MARTIAL_SUKUNA_BEATDOWN_HIT_INTERVAL_TICKS, ComboConstants.SUKUNA_BEATDOWN_HIT_INTERVAL_TICKS);
    }

    public static int martialBeatdownLockTicks(Entity entity) {
        return nonNegativeInt(entity, MARTIAL_BEATDOWN_LOCK_TICKS, ComboConstants.BEATDOWN_ATTACKER_LOCK_TICKS);
    }

    public static int martialHeavyFinisherWindupTicks(Entity entity) {
        return nonNegativeInt(entity, MARTIAL_HEAVY_FINISHER_WINDUP_TICKS, ComboConstants.HEAVY_WINDUP_TICKS);
    }

    public static int martialBeatdownFinisherTicks(Entity entity) {
        return nonNegativeInt(entity, MARTIAL_BEATDOWN_FINISHER_TICKS, ComboConstants.BEATDOWN_FINISHER_TICKS);
    }

    public static int martialBeatdownLongFinisherTicks(Entity entity) {
        return nonNegativeInt(entity, MARTIAL_BEATDOWN_LONG_FINISHER_TICKS, ComboConstants.BEATDOWN_LONG_FINISHER_TICKS);
    }

    public static double martialDodgeDistance(Entity entity) {
        return clampedInt(entity, MARTIAL_DODGE_DISTANCE, 90, 0, 1000) / 100.0D;
    }

    public static double scaled(Entity entity, double value, GameRules.Key<GameRules.IntegerValue> percentRule, int fallbackPercent) {
        return value * percent(entity, percentRule, fallbackPercent);
    }

    public static float scaled(Entity entity, float value, GameRules.Key<GameRules.IntegerValue> percentRule, int fallbackPercent) {
        return (float)(value * percent(entity, percentRule, fallbackPercent));
    }

    public static double scaled(LevelAccessor world, double value, GameRules.Key<GameRules.IntegerValue> percentRule, int fallbackPercent) {
        return value * percent(world, percentRule, fallbackPercent);
    }

    public static double domainFormCostMultiplier(Player player, int form) {
        if (player == null || !domainCostRules(player)) {
            return 1.0D;
        }
        int percent = switch (form) {
            case 2 -> intValue(player, DOMAIN_OPEN_COST_PERCENT, 160);
            case 1 -> intValue(player, DOMAIN_CLOSED_COST_PERCENT, 100);
            default -> intValue(player, DOMAIN_INCOMPLETE_COST_PERCENT, 55);
        };
        return Math.max(0, percent) / 100.0D;
    }

    public static double domainFormCostMultiplier(LevelAccessor world, int form) {
        if (!enabled(world, DOMAIN_MASTERY_ENABLED, DOMAIN_COST_RULES_ENABLED)) {
            return 1.0D;
        }
        int percent = switch (form) {
            case 2 -> intValue(world, DOMAIN_OPEN_COST_PERCENT, 160);
            case 1 -> intValue(world, DOMAIN_CLOSED_COST_PERCENT, 100);
            default -> intValue(world, DOMAIN_INCOMPLETE_COST_PERCENT, 55);
        };
        return Math.max(0, percent) / 100.0D;
    }

    public static boolean isGojo(Player player) {
        if (player == null) {
            return false;
        }
        try {
            var vars = player.getCapability(net.mcreator.jujutsucraft.network.JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null)
                    .orElse(new net.mcreator.jujutsucraft.network.JujutsucraftModVariables.PlayerVariables());
            double activeTechnique = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
            return Math.abs(activeTechnique - 2.0D) < 0.001D;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean rawBoolean(LevelAccessor world, GameRules.Key<GameRules.BooleanValue> rule, boolean fallback) {
        if (world instanceof Level level) {
            try {
                return level.getGameRules().getBoolean(rule);
            } catch (Exception ignored) {
                return fallback;
            }
        }
        return fallback;
    }

}
