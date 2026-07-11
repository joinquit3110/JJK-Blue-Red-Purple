package net.mcreator.jujutsucraft.addon.combat;

/**
 * NBT keys and tuning constants for the addon combo / grab / beatdown system.
 * All PersistentData keys use the {@code jjkbrp_combo_} prefix to avoid collisions.
 */
public final class ComboConstants {

    private ComboConstants() {}

    // NBT keys (PersistentData)
    /** Canonical combo-point pool backing Combo_Counter and dodge/clash spending. */
    public static final String KEY_COMBO_COUNT = "jjkbrp_combo_count";
    /** Skill NBT marker set only while an addon held skill has committed a real damaging hitbox. */
    public static final String KEY_COMMITTED_SKILL_HIT = "jjkbrp_committed_skill_hit";
    /** Skill id that produced the active committed-hit marker. Prevents stale markers leaking to a new charge. */
    public static final String KEY_COMMITTED_SKILL_ID = "jjkbrp_committed_skill_id";
    /** Entity tick through which the committed-hit marker is still considered an active threat. */
    public static final String KEY_COMMITTED_SKILL_VALID_UNTIL = "jjkbrp_committed_skill_valid_until";
    /** Short grace for per-tick hitbox markers. The real hitbox refreshes this every damaging sweep. */
    public static final int COMMITTED_SKILL_THREAT_TICKS = 6;
    /** Last physical attack skill id used to compute cross-skill combo bonuses. */
    public static final String KEY_LAST_PHYSICAL_SKILL_ID = "jjkbrp_last_physical_skill_id";
    /** Canonical non-finisher Beatdown_Hit_Count used by threshold finishers. */
    public static final String KEY_BEATDOWN_HIT_COUNT = "jjkbrp_beatdown_hit_count";
    /** Last normal beatdown animation, used to prevent adjacent repeats. */
    public static final String KEY_BEATDOWN_LAST_ANIM = "jjkbrp_beatdown_last_anim";
    /** Held Sukuna slash animation for active beatdown animation clusters. */
    public static final String KEY_SUKUNA_CLUSTER_ANIM = "jjkbrp_sukuna_cluster_anim";
    /** Remaining hits in the held Sukuna slash animation cluster. */
    public static final String KEY_SUKUNA_CLUSTER_HITS_REMAINING = "jjkbrp_sukuna_cluster_hits_remaining";
    /** Server game tick when a fresh Sukuna slash clip has finished and its held final frame may deal cluster hits. */
    public static final String KEY_SUKUNA_CLUSTER_HOLD_READY_TICK = "jjkbrp_sukuna_cluster_hold_ready_tick";
    /** Current grabbed or beatdown target UUID stored on the attacker. */
    public static final String KEY_GRABBED_TARGET_UUID = "jjkbrp_grabbed_target_uuid";
    /** Target_Lock flag stored on the beatdown victim. */
    public static final String KEY_BEATDOWN_LOCKED = "jjkbrp_beatdown_locked";
    /** Attacker UUID maintaining the victim's Target_Lock. */
    public static final String KEY_BEATDOWN_ATTACKER_UUID = "jjkbrp_beatdown_attacker_uuid";
    /** Last server-observed Shift tap used for double-tap dodge validation. */
    public static final String KEY_LAST_SHIFT_TAP_TICK = "jjkbrp_last_shift_tap_tick";
    /** Boolean guard request queued while guard cooldown is active. */
    public static final String KEY_GUARD_QUEUED = "jjkbrp_guard_queued";
    /** Active Beatdown_Clash membership id stored on participants. */
    public static final String KEY_CLASH_ID = "jjkbrp_clash_id";
    /** Last clash-exchange animation played on a participant, to prevent adjacent repeats. */
    public static final String KEY_CLASH_LAST_ANIM = "jjkbrp_clash_last_anim";
    /** Server game tick when this participant's next clash exchange clip may start. */
    public static final String KEY_CLASH_NEXT_ANIM_TICK = "jjkbrp_clash_next_anim_tick";
    /** Anchored clash position (set on the first pin tick) so both fighters stay frozen during a clash. */
    public static final String KEY_CLASH_ANCHOR_X = "jjkbrp_clash_anchor_x";
    public static final String KEY_CLASH_ANCHOR_Y = "jjkbrp_clash_anchor_y";
    public static final String KEY_CLASH_ANCHOR_Z = "jjkbrp_clash_anchor_z";

    public static final String KEY_STATE           = "jjkbrp_combo_state";
    public static final String KEY_HIT_COUNT       = "jjkbrp_combo_hit_count";
    public static final String KEY_TIMER           = "jjkbrp_combo_timer";
    public static final String KEY_DECAY_TIMER     = "jjkbrp_combo_decay_timer";
    public static final String KEY_TARGET_UUID     = "jjkbrp_combo_target_uuid";
    public static final String KEY_GRAB_TICKS      = "jjkbrp_combo_grab_ticks";
    public static final String KEY_GRAB_HAND       = "jjkbrp_combo_grab_hand";
    public static final String KEY_GRAB_START_HITS = "jjkbrp_combo_grab_start_hits";
    public static final String KEY_GRAB_VARIANT    = "jjkbrp_combo_grab_variant";
    public static final String KEY_BEATDOWN_HITS   = "jjkbrp_combo_beatdown_hits";
    public static final String KEY_BEATDOWN_MAX    = "jjkbrp_combo_beatdown_max";
    public static final String KEY_BEATDOWN_LONG   = "jjkbrp_combo_beatdown_long";
    public static final String KEY_BEATDOWN_SUKUNA = "jjkbrp_combo_beatdown_sukuna";
    public static final String KEY_SUKUNA_SLASH_CLUSTER_LEFT = "jjkbrp_combo_sukuna_slash_cluster_left";
    public static final String KEY_SUKUNA_SLASH_CLUSTER_ANIM = "jjkbrp_combo_sukuna_slash_cluster_anim";
    public static final String KEY_SUKUNA_SLASH_PAUSE_TICKS = "jjkbrp_combo_sukuna_slash_pause_ticks";
    public static final String KEY_BEATDOWN_CLUSTER_ANIM = "jjkbrp_combo_beatdown_cluster_anim";
    public static final String KEY_BEATDOWN_CLUSTER_LEFT = "jjkbrp_combo_beatdown_cluster_left";
    public static final String KEY_LAST_CLUSTER_ANIM = "jjkbrp_combo_last_cluster_anim";
    public static final String KEY_BEATDOWN_LAST_ANIM_END_TICK = "jjkbrp_combo_beatdown_last_anim_end_tick";
    public static final String KEY_DODGE_ESCAPE_USED = "jjkbrp_dodge_escape_used";
    /** Server tick at which the active Dodge_Cooldown ends. */
    public static final String KEY_DODGE_COOLDOWN_UNTIL = "jjkbrp_dodge_cooldown_until";
    /** Server tick at which the active dodge I_Frame window ends. */
    public static final String KEY_DODGE_IFRAME_UNTIL = "jjkbrp_dodge_iframe_until";
    /** Active Beatdown_Clash session id stored on both participants. */
    public static final String KEY_CLASH_SESSION_ID = KEY_CLASH_ID;
    /** True once an NPC victim has already attempted a clash contest in the current beatdown chain. */
    public static final String KEY_NPC_CLASH_TRIED = "jjkbrp_npc_clash_tried";
    /** Remaining Auto_Counter Light_Chain hits queued after a successful parry. */
    public static final String KEY_AUTO_COUNTER_LEFT = "jjkbrp_combo_auto_counter_left";
    /** Tick accumulator pacing the queued Auto_Counter hits through the light-chain pipeline. */
    public static final String KEY_AUTO_COUNTER_TIMER = "jjkbrp_combo_auto_counter_timer";
    /** True while Auto_Counter is occupying the visible BEATDOWN state without a finisher. */
    public static final String KEY_AUTO_COUNTER_ACTIVE = "jjkbrp_combo_auto_counter_active";
    /** Server tick at which guard started, used to compute guardDeltaTicks for timing perfect-block. */
    public static final String KEY_GUARD_START_TICK = "jjkbrp_guard_start_tick";
    /** Server tick until which a guard queued during COOLDOWN_TIME_GUARD stays armed to auto-fire. */
    public static final String KEY_GUARD_QUEUED_UNTIL = "jjkbrp_guard_queued_until";
    public static final String KEY_BEATDOWN_INPUT_TICK = "jjkbrp_combo_beatdown_input_tick";
    public static final String KEY_GRAB_HINT_TICK  = "jjkbrp_combo_grab_hint_tick";
    public static final String KEY_RECOVERY_TIMER  = "jjkbrp_combo_recovery_timer";
    public static final String KEY_LAST_ANIM_ID    = "jjkbrp_combo_last_anim";
    public static final String KEY_LAST_VICTIM_ANIM_ID = "jjkbrp_combo_last_victim_anim";
    public static final String KEY_PENDING_PHYSICAL_ATTACK = "jjkbrp_combo_pending_physical";
    public static final String KEY_PENDING_PHYSICAL_CONSUMED = "jjkbrp_combo_pending_physical_consumed";
    public static final String KEY_PENDING_PHYSICAL_TICK = "jjkbrp_combo_pending_physical_tick";
    public static final String KEY_PENDING_PHYSICAL_VALID_UNTIL = "jjkbrp_combo_pending_physical_valid_until";
    public static final String KEY_PENDING_BF_PROBE_HIT = "jjkbrp_combo_pending_bf_probe";
    public static final String KEY_PENDING_BF_PROBE_TICK = "jjkbrp_combo_pending_bf_probe_tick";
    public static final String KEY_PENDING_BF_PROBE_TARGET = "jjkbrp_combo_pending_bf_probe_target";
    public static final String KEY_PENDING_BF_PROBE_AMOUNT = "jjkbrp_combo_pending_bf_probe_amount";
    public static final String KEY_INTERNAL_STRIKE = "jjkbrp_combo_internal_strike";
    public static final String KEY_LAST_SYNC_TICK  = "jjkbrp_combo_last_sync_tick";
    public static final String KEY_LAST_COMBO_TICK = "jjkbrp_combo_last_combo_tick";
    public static final String KEY_COMBO_TEST_LOCK = "jjkbrp_combo_test_lock";
    public static final String KEY_LAST_GUARD_XP_TICK = "jjkbrp_combo_last_guard_xp_tick";
    public static final String KEY_DEBUG_ATTACK_STARTS = "jjkbrp_combo_dbg_attack_starts";
    public static final String KEY_DEBUG_RANGE_HITS = "jjkbrp_combo_dbg_range_hits";
    public static final String KEY_DEBUG_CONFIRMED_HITS = "jjkbrp_combo_dbg_confirmed_hits";
    public static final String KEY_DEBUG_LAST_TICK = "jjkbrp_combo_dbg_last_tick";
    public static final String KEY_DEBUG_LAST_TARGET = "jjkbrp_combo_dbg_last_target";
    public static final String KEY_DEBUG_LAST_REASON = "jjkbrp_combo_dbg_last_reason";
    public static final String KEY_DEBUG_LAST_SHAPE = "jjkbrp_combo_dbg_last_shape";
    /** Server tick at which a custom player/NPC animation layer should be cleared back to vanilla/default. */
    public static final String KEY_ANIMATION_CLEAR_TICK = "jjkbrp_combo_anim_clear_tick";
    /** Server tick until which base guard/shift animation should not overwrite custom parry animations. */
    public static final String KEY_SUPPRESS_BASE_GUARD_ANIM_UNTIL = "jjkbrp_suppress_base_guard_anim_until";
    /** Server tick on which Forge events already resolved perfect dodge/guard for this victim. */
    public static final String KEY_PERFECT_DEFENSE_HANDLED_TICK = "jjkbrp_perfect_defense_handled_tick";
    /** Normal combo increment for a confirmed physical hit that repeats the same skill. */
    public static final int COMBO_NORMAL_HIT_INCREMENT = 1;
    /** Default combo increment when switching between physical attack skills. */
    public static final int CROSS_SKILL_COMBO_BONUS = 2;
    /** Default Black Flash multiplier applied to Combo_Counter, expressed as a percent. */
    public static final int BLACK_FLASH_COMBO_MULTIPLIER_PERCENT = 200;

    // XP / training
    public static final String KEY_COMBAT_XP       = "jjkbrp_combat_xp";
    public static final String KEY_TRAINING_POINTS = "jjkbrp_training_points";
    public static final String KEY_COMBO_BEST      = "jjkbrp_combo_best_chain";

    // Light chain tuning
    /** Hard cap for the visible/current combo-hit pool. Values clamp here instead of wrapping/resetting. */
    public static final int    COMBO_HIT_MAX           = 64;
    /** Maximum hits counted in a light chain (hard cap). */
    public static final int    LIGHT_CHAIN_MAX          = COMBO_HIT_MAX;
    /** Hits at which the decay-expiry heavy finisher becomes available. */
    public static final int    HEAVY_FINISHER_MIN_HITS  = 5;
    /** Ticks allowed between hits before the combo decays. */
    public static final int    COMBO_DECAY_WINDOW_TICKS = 15;
    /** Grace ticks after AttackWeakPunch returns where the hurt event may still confirm the same physical hit. */
    public static final int    PHYSICAL_HIT_CONFIRM_GRACE_TICKS = 4;
    /** Base damage per light hit (before DamageFix scaling). */
    public static final double LIGHT_HIT_BASE_DAMAGE    = 7.0;
    /** Knockback for light hits (low, keeps target close). */
    public static final double LIGHT_HIT_KNOCKBACK      = 0.05;

    // Heavy finisher tuning
    /** Wind-up ticks before the heavy finisher lands. */
    public static final int    HEAVY_WINDUP_TICKS       = 8;
    /** Base damage for the heavy finisher. */
    public static final double HEAVY_FINISHER_DAMAGE    = 16.0;
    /** Knockback for the heavy finisher (sends target flying). */
    public static final double HEAVY_FINISHER_KNOCKBACK = 2.5;

    // Grab tuning
    /** Light hits required before sneak+attack enters the grab-action tier. */
    public static final int    GRAB_REQUIRED_HITS       = 8;
    /** Highest hit count where grab-action resolves as a knockback punch. */
    public static final int    GRAB_KNOCKBACK_MAX_HITS  = 11;
    /** Light hits required before grab-action resolves as a half-length beatdown. */
    public static final int    GRAB_SHORT_BEATDOWN_HITS = 12;
    /** Highest hit count reserved for the short beatdown tier when full beatdown is not higher priority. */
    public static final int    GRAB_SHORT_BEATDOWN_MAX_HITS = 15;
    /** Light hits required before sneak+attack triggers the full beatdown lock. */
    public static final int    STAGGER_REQUIRED_HITS    = 16;
    /** Startup frames (ticks) for the grab lunge. */
    public static final int    GRAB_STARTUP_TICKS       = 2;
    /** Maximum range (blocks) for grab to connect. */
    public static final double GRAB_RANGE               = 3.5;
    /** Maximum ticks the grab hold lasts before auto-release. */
    public static final int    GRAB_HOLD_MAX_TICKS      = 60;

    // Beatdown tuning
    /** Base manual beatdown punches allowed per grab (before Beatdown skill). */
    public static final int    BEATDOWN_BASE_MANUAL_HITS = 2;
    /** Extra manual beatdown punches per Beatdown skill level; one base-length step per level. */
    public static final int    BEATDOWN_HITS_PER_LEVEL   = 2;
    /** Base auto hits in the 16-hit beatdown-lock flurry (Barrage style). */
    public static final int    STAGGER_BEATDOWN_BASE_HITS = 2;
    /** Extra beatdown-lock flurry hits per Beatdown skill level; one base-length step per level. */
    public static final int    STAGGER_HITS_PER_LEVEL    = 2;
    /** Ticks reserved for each beatdown punch animation before the next damage hit may fire. */
    public static final int    BEATDOWN_ANIMATION_INTERVAL_TICKS = 4;
    /** Ticks between each beatdown-lock flurry hit, locked to one visible punch animation. */
    public static final int    STAGGER_HIT_INTERVAL      = BEATDOWN_ANIMATION_INTERVAL_TICKS;
    /** Short combat cooldown refreshed on the attacker while beatdown is active. */
    public static final int    BEATDOWN_ATTACKER_LOCK_TICKS = 12;
    /** Sukuna slash cluster: minimum number of slash hits per single animation play. */
    public static final int    SUKUNA_SLASH_CLUSTER_MIN_HITS = 2;
    /** Sukuna slash cluster: maximum number of slash hits per single animation play. */
    public static final int    SUKUNA_SLASH_CLUSTER_MAX_HITS = 3;
    /** Pause ticks between two Sukuna slash clusters. Lower = faster. */
    public static final int    SUKUNA_SLASH_CLUSTER_PAUSE_TICKS = 1;
    /** Tick interval between individual Sukuna beatdown slash hits. Lower = faster. */
    public static final int    SUKUNA_BEATDOWN_HIT_INTERVAL_TICKS = 2;
    /** Reference normal punch damage used before the Beatdown per-hit damage ratio is applied. */
    public static final double BEATDOWN_HIT_DAMAGE      = 9.0;
    /** Minimum per-hit damage ratio at high Beatdown level. */
    public static final double BEATDOWN_MIN_HIT_RATIO   = 0.15;
    /** Maximum per-hit damage ratio at low Beatdown level. */
    public static final double BEATDOWN_MAX_HIT_RATIO   = 0.20;
    /** Black Flash damage multiplier mirrored from the base physical attack Black Flash path. */
    public static final double BEATDOWN_BLACK_FLASH_DAMAGE_MULTIPLIER = 4.0;
    /** Non-finisher beatdown hits keep only 30% of the normal Black Flash chance. */
    public static final double BEATDOWN_BLACK_FLASH_NORMAL_HIT_CHANCE_SCALE = 0.30;
    /** Finisher slam damage after beatdown. */
    public static final double BEATDOWN_FINISHER_DAMAGE = 22.0;
    /** Damage multiplier for the x8-x11 knockback punch compared to the beatdown knockback finisher. */
    public static final double GRAB_KNOCKBACK_DAMAGE_MULTIPLIER = 1.5;
    /** OG RangeAttack knockback value for the x8-x11 grab punch. RangeAttack multiplies this by 3 internally. */
    public static final double GRAB_KNOCKBACK_PUNCH_KB = 2.25;
    /** Finisher slam knockback. */
    public static final double BEATDOWN_FINISHER_KB     = 3.5;
    /** Finisher slam wind-up ticks, matched to the heavy impact keyframes rather than file length. */
    public static final int    BEATDOWN_FINISHER_TICKS  = 14;
    /** Long finisher impact tick, matched to the coolheavy landing keyframes rather than file length. */
    public static final int    BEATDOWN_LONG_FINISHER_TICKS = 17;
    /** Grab throw release tick, matched to the throw swing keyframes rather than file length. */
    public static final int    GRAB_THROW_IMPACT_TICKS = 8;

    // Recovery
    /** Cooldown ticks after a full combo/beatdown before the next one. */
    public static final int    RECOVERY_TICKS           = 30;

    // -- Combat feel: normal beatdown cluster --------------------------------
    /** Normal beatdown cluster: minimum number of hits per single animation play. */
    public static final int    BEATDOWN_CLUSTER_MIN_HITS = 2;
    /** Normal beatdown cluster: maximum number of hits per single animation play. */
    public static final int    BEATDOWN_CLUSTER_MAX_HITS = 3;

    // -- Combat feel: timing block / perfect-block / parry / deflect ---------
    /** Default Perfect_Block_Window width (ticks). */
    public static final int    PERFECT_BLOCK_WINDOW_TICKS = 5;
    /** Default parry window width (ticks, stricter than perfect block). */
    public static final int    PARRY_WINDOW_TICKS        = 3;
    /** Percentage of damage remaining on a normal block (or projectile over threshold). */
    public static final int    BLOCK_REDUCTION_PERCENT   = 50;
    /** Projectile power threshold at or below which a parry can deflect it. */
    public static final int    DEFLECT_POWER_THRESHOLD   = 30;
    /** Base auto-counter hit count (capped at 5 via Guard_Branch). */
    public static final int    AUTO_COUNTER_BASE_HITS    = 1;

    // -- Combat feel: omnidirectional dodge ----------------------------------
    /** Stamina (exhaustion) cost per dodge. */
    public static final int    DODGE_STAMINA_COST        = 3;
    /** Default dodge cooldown (ticks). */
    public static final int    DODGE_COOLDOWN_TICKS      = 20;
    /** Default dodge i-frame duration (ticks). */
    public static final int    DODGE_IFRAME_TICKS        = 10;
    /** Default ping-compensation margin for dodge timestamp validation (ticks). */
    public static final int    DODGE_PING_MARGIN_TICKS   = 4;
    /** Velocity magnitude applied when dodging. */
    public static final double DODGE_VELOCITY            = 0.9;
    /** Double-tap Shift detection window (milliseconds, client side). */
    public static final long   DOUBLE_TAP_WINDOW_MS      = 300;

    // XP / Training
    /** Combat XP per light hit landed. */
    public static final double XP_PER_LIGHT_HIT         = 0.5;
    /** Combat XP per heavy finisher landed. */
    public static final double XP_PER_HEAVY_FINISHER    = 5.0;
    /** Combat XP per grab connect. */
    public static final double XP_PER_GRAB              = 3.0;
    /** Combat XP per beatdown hit. */
    public static final double XP_PER_BEATDOWN_HIT      = 0.75;
    /** Combat XP per beatdown finisher. */
    public static final double XP_PER_BEATDOWN_FINISHER = 8.0;
    /** Combat XP required per training point (XP_Conversion_Threshold). */
    public static final double XP_PER_TRAINING_POINT    = 100.0;
    /** Combat XP per perfect (just) guard. */
    public static final double XP_PER_JUST_GUARD        = 3.0;
    /** Combat XP per successful parry. */
    public static final double XP_PER_PARRY             = 4.0;
    /** Combat XP per successful perfect dodge. */
    public static final double XP_PER_PERFECT_DODGE     = 3.0;
    /** Default Anti_Farm_Cooldown between repeated XP grants from the same source (~10s). */
    public static final int    ANTI_FARM_COOLDOWN_TICKS = 200;
    /** Default XP_Rate_Multiplier expressed as a percent (100 = 1.0x). */
    public static final int    XP_RATE_MULTIPLIER_PERCENT = 100;

    // Dodge_Branch / Quest progression defaults
    /** Ticks shaved off Dodge_Cooldown per Dodge_Reflex level. */
    public static final int    DODGE_COOLDOWN_REDUCTION_PER_LEVEL = 2;
    /** I_Frame ticks gained per Dodge_Reflex level. */
    public static final int    DODGE_IFRAME_BONUS_PER_LEVEL       = 1;
    /** Stamina (exhaustion) cost reduction per Dodge_Conditioning level. */
    public static final double DODGE_STAMINA_REDUCTION_PER_LEVEL  = 0.3;
    /** Dodge_Distance (blocks) gained per Dodge_Distance level, clamped to the server cap. */
    public static final double DODGE_DISTANCE_BONUS_PER_LEVEL     = 0.1;
    /** Default Training_Point reward granted for a training quest. */
    public static final int    QUEST_DEFAULT_REWARD_TP            = 1;

    // Skill tree NBT prefix
    /** PersistentData prefix for martial skill levels ({@code jjkbrp_skill_<id>}). */
    public static final String KEY_SKILL_PREFIX         = "jjkbrp_skill_";

    // Sound resource locations
    public static final String SOUND_LIGHT_HIT       = "entity.player.attack.strong";
    public static final String SOUND_HEAVY_WINDUP    = "entity.player.attack.sweep";
    public static final String SOUND_HEAVY_IMPACT    = "entity.player.attack.knockback";
    public static final String SOUND_GRAB_CONNECT    = "entity.player.attack.knockback";
    public static final String SOUND_BEATDOWN_HIT    = "jujutsucraft:punch";
    public static final String SOUND_BEATDOWN_FINISH = "entity.player.attack.knockback";
    public static final String SOUND_COMBO_BREAK     = "entity.item.break";
    public static final String SOUND_STAGGER         = "entity.player.attack.crit";
    public static final String SOUND_SKILL_UP        = "entity.player.levelup";
    /** Base-mod Dismantle / Cleave slash sound used for Sukuna beatdown hits. */
    public static final String SUKUNA_BEATDOWN_SLASH_SOUND    = "jujutsucraft:sword_sweep";
    /** Louder Dismantle / Cleave slash sound for the Sukuna beatdown finisher. */
    public static final String SUKUNA_BEATDOWN_FINISHER_SOUND = "jujutsucraft:sword_sweep";

    // Animation IDs (mapped to OG EntityAttackStrike idle1-3)
    public static final String ANIM_JAB       = "idle1";
    public static final String ANIM_CROSS     = "idle2";
    public static final String ANIM_HOOK      = "idle3";
    public static final String ANIM_UPPERCUT  = "idle3";
    public static final String ANIM_SLAM      = "idle3";

    // Player/victim body animations provided by the addon beatdown animation pack.
    public static final String ANIM_BEATDOWN_CROSS_L        = "cross_l";
    public static final String ANIM_BEATDOWN_CROSS_R        = "cross_r";
    public static final String ANIM_BEATDOWN_HOOK_L         = "hook_l";
    public static final String ANIM_BEATDOWN_HOOK_R         = "hook_r";
    public static final String ANIM_BEATDOWN_JAB_L          = "jab_l";
    public static final String ANIM_BEATDOWN_JAB_R          = "jab_r";
    public static final String ANIM_BEATDOWN_SWORD_R_1      = "sword_r_1";
    public static final String ANIM_BEATDOWN_SWORD_R_2      = "sword_r_2";
    public static final String ANIM_BEATDOWN_SWORD_L_1      = "sword_l_1";
    public static final String ANIM_BEATDOWN_SWORD_L_2      = "sword_l_2";
    public static final String ANIM_BEATDOWN_SWORD_BOTH_1   = "sword_both_1";
    public static final String ANIM_BEATDOWN_SWORD_BOTH_2   = "sword_both_2";
    public static final String ANIM_BEATDOWN_SWORD_BOTH_3   = "sword_both_3";
    public static final String ANIM_BEATDOWN_SWORD_BOTH_4   = "sword_both_4";
    public static final String ANIM_BEATDOWN_HEAVY_R        = "heavy";
    public static final String ANIM_BEATDOWN_JUMPKICK_R     = "coolheavy";
    public static final String ANIM_BEATDOWN_SLASH_HOOK_L   = "slash_hook_l";
    public static final String ANIM_BEATDOWN_SLASH_HOOK_R   = "slash_hook_r";
    public static final String ANIM_BEATDOWN_SLASH_CROSS_L  = "slash_cross_l";
    public static final String ANIM_BEATDOWN_SLASH_CROSS_R  = "slash_cross_r";
    public static final String ANIM_BEATDOWN_SLASH_OVERHEAD_R = "slash_overhead";
    public static final String ANIM_BEATDOWN_SLASH_OVERHEAD_BOTHHANDS = "slash_overhead";
    public static final String ANIM_BEATDOWN_SLASH_HOOK_L_HOLD = "slash_hook_l_hold";
    public static final String ANIM_BEATDOWN_SLASH_HOOK_R_HOLD = "slash_hook_r_hold";
    public static final String ANIM_BEATDOWN_SLASH_CROSS_L_HOLD = "slash_cross_l_hold";
    public static final String ANIM_BEATDOWN_SLASH_CROSS_R_HOLD = "slash_cross_r_hold";
    public static final String ANIM_BEATDOWN_SLASH_OVERHEAD_HOLD = "slash_overhead_hold";
    public static final String ANIM_BEATDOWN_COOLHEAVY_HOLD = "coolheavy_hold";
    public static final String ANIM_BEATDOWN_VICTIM_COOLHEAVY_HOLD = "victim_coolheavy_hold";
    public static final String ANIM_THROW = "throw";
    public static final String ANIM_GRAB_1 = "grab_start";
    public static final String ANIM_GRAB_HOLD = "grab_hold";
    public static final String ANIM_GRAB_SWORD_R = "grab_sword_r";
    public static final String ANIM_GRAB_SWORD_R_HOLD = "grab_sword_r_hold";
    public static final String ANIM_GRAB_SWORD_L = "grab_sword_l";
    public static final String ANIM_GRAB_SWORD_L_HOLD = "grab_sword_l_hold";
    public static final String ANIM_GRAB_SWORD_THROW_R = "grab_sword_throw_r";
    public static final String ANIM_GRAB_SWORD_THROW_L = "grab_sword_throw_l";
    public static final String ANIM_VICTIM_GRAB_1 = "victim_grab";
    public static final String ANIM_VICTIM_GRAB_1_HOLD = "victim_grab_hold";
    public static final String ANIM_EMPTY = "empty";
    public static final String ANIM_BEATDOWN_VICTIM_CROSS_L = "victim_cross_l";
    public static final String ANIM_BEATDOWN_VICTIM_CROSS_R = "victim_cross_r";
    public static final String ANIM_BEATDOWN_VICTIM_HOOK_L  = "victim_hook_l";
    public static final String ANIM_BEATDOWN_VICTIM_HOOK_R  = "victim_hook_r";
    public static final String ANIM_BEATDOWN_VICTIM_JAB_L   = "jab_l_victim";
    public static final String ANIM_BEATDOWN_VICTIM_JAB_R   = "jab_r_victim2";
    public static final String ANIM_BEATDOWN_VICTIM_COOLHEAVY = "victim_coolheavy";
}
