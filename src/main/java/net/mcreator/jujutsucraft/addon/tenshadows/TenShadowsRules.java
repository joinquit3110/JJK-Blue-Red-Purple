package net.mcreator.jujutsucraft.addon.tenshadows;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LevelAccessor;

public final class TenShadowsRules {
    public static final GameRules.Key<GameRules.BooleanValue> MASTER = bool("jjkbrpTsReworkEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOG_HOUNDS = bool("jjkbrpTsShadowHoundsEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOG_REVEAL = bool("jjkbrpTsDivineDogRevealEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> FALL_COVER = bool("jjkbrpTsFallCoverEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> ELEPHANT_CATCH = bool("jjkbrpTsElephantCatchEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NUE_RIDE = bool("jjkbrpTsNueRideEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> RABBIT_SURF = bool("jjkbrpTsRabbitSurfEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> ELEPHANT_STOMP = bool("jjkbrpTsElephantStompEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> PIERCING_WATER = bool("jjkbrpTsPiercingWaterEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> OROCHI = bool("jjkbrpTsOrochiGrabEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> TOAD_RIDE = bool("jjkbrpTsToadRideEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> TOAD_TONGUE = bool("jjkbrpTsToadTongueEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> TOAD_TRAP = bool("jjkbrpTsToadTrapEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> OX_CHARGE = bool("jjkbrpTsOxChargeEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> OX_RIDE = bool("jjkbrpTsOxRideEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> BEHAVIOR = bool("jjkbrpTsBehaviorWheelEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> STANCE = bool("jjkbrpTsStanceEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> TARGETING = bool("jjkbrpTsTargetingEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DOG_DEFENSE = bool("jjkbrpTsDogDefenseEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> RABBIT_DEFENSE = bool("jjkbrpTsRabbitDefenseEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> DEER_DEFENSE = bool("jjkbrpTsDeerDefenseEnabled", true);
    public static final GameRules.Key<GameRules.BooleanValue> NPC_AI = bool("jjkbrpTsNpcMegumiAiEnabled", true);

    public static final GameRules.Key<GameRules.IntegerValue> AIM_RANGE = integer("jjkbrpTsAimRangeBlocks", 100);
    public static final GameRules.Key<GameRules.IntegerValue> LOCK_BREAK_RANGE = integer("jjkbrpTsLockBreakRangeBlocks", 128);
    public static final GameRules.Key<GameRules.IntegerValue> LOOK_DOWN_PITCH = integer("jjkbrpTsLookDownPitchDegrees", 55);

    public static final GameRules.Key<GameRules.IntegerValue> DOG_DAMAGE_PERCENT = integer("jjkbrpTsShadowHoundDamagePercent", 150);
    public static final GameRules.Key<GameRules.IntegerValue> DOG_ZONE_RADIUS_TENTHS = integer("jjkbrpTsShadowZoneRadiusTenths", 30);
    public static final GameRules.Key<GameRules.IntegerValue> DOG_ZONE_DURATION = integer("jjkbrpTsShadowZoneDurationTicks", 120);
    public static final GameRules.Key<GameRules.IntegerValue> DOG_CE = integer("jjkbrpTsShadowHoundsCeCost", 200);
    public static final GameRules.Key<GameRules.IntegerValue> DOG_CD = integer("jjkbrpTsShadowHoundsCooldownTicks", 200);
    public static final GameRules.Key<GameRules.IntegerValue> REVEAL_CE = integer("jjkbrpTsRevealCeCost", 100);
    public static final GameRules.Key<GameRules.IntegerValue> REVEAL_CD = integer("jjkbrpTsRevealCooldownTicks", 100);

    public static final GameRules.Key<GameRules.IntegerValue> FALL_DISTANCE_TENTHS = integer("jjkbrpTsFallCoverDistanceTenths", 40);
    public static final GameRules.Key<GameRules.IntegerValue> FALL_CE = integer("jjkbrpTsFallCoverCeCost", 250);
    public static final GameRules.Key<GameRules.IntegerValue> FALL_CD = integer("jjkbrpTsFallCoverCooldownTicks", 50);
    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_CATCH_DAMAGE = integer("jjkbrpTsElephantCatchDamage", 24);
    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_CATCH_RADIUS = integer("jjkbrpTsElephantCatchRadius", 4);
    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_CATCH_STAND = integer("jjkbrpTsElephantCatchStandTicks", 30);
    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_CATCH_CE = integer("jjkbrpTsElephantCatchCeCost", 750);
    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_CATCH_CD = integer("jjkbrpTsElephantCatchCooldownTicks", 100);
    public static final GameRules.Key<GameRules.IntegerValue> NUE_SPEED_PERCENT = integer("jjkbrpTsNueRideSpeedPercent", 300);
    public static final GameRules.Key<GameRules.IntegerValue> NUE_VERTICAL_TENTHS = integer("jjkbrpTsNueVerticalTenths", 5);

    public static final GameRules.Key<GameRules.IntegerValue> RABBIT_LIFT = integer("jjkbrpTsRabbitSurfLiftBlocks", 10);
    public static final GameRules.Key<GameRules.IntegerValue> RABBIT_DURATION = integer("jjkbrpTsRabbitSurfDurationTicks", 120);
    public static final GameRules.Key<GameRules.IntegerValue> RABBIT_SPEED_HUNDREDTHS = integer("jjkbrpTsRabbitSurfSpeedHundredths", 120);
    public static final GameRules.Key<GameRules.IntegerValue> RABBIT_DAMAGE = integer("jjkbrpTsRabbitSurfDamage", 8);
    public static final GameRules.Key<GameRules.IntegerValue> RABBIT_HARDNESS_TENTHS = integer("jjkbrpTsRabbitBreakHardnessTenths", 15);
    public static final GameRules.Key<GameRules.IntegerValue> RABBIT_CE = integer("jjkbrpTsRabbitSurfCeCost", 125);
    public static final GameRules.Key<GameRules.IntegerValue> RABBIT_DRAIN = integer("jjkbrpTsRabbitSurfCePerSecond", 50);
    public static final GameRules.Key<GameRules.IntegerValue> RABBIT_CD = integer("jjkbrpTsRabbitSurfCooldownTicks", 120);

    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_HEIGHT = integer("jjkbrpTsElephantStompHeight", 32);
    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_DAMAGE = integer("jjkbrpTsElephantStompDamage", 30);
    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_RADIUS = integer("jjkbrpTsElephantStompRadius", 5);
    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_CE = integer("jjkbrpTsElephantStompCeCost", 750);
    public static final GameRules.Key<GameRules.IntegerValue> ELEPHANT_CD = integer("jjkbrpTsElephantStompCooldownTicks", 200);
    public static final GameRules.Key<GameRules.IntegerValue> WATER_CHARGE_PERCENT = integer("jjkbrpTsWaterChargePercent", 67);
    public static final GameRules.Key<GameRules.IntegerValue> WATER_DAMAGE_PERCENT = integer("jjkbrpTsWaterDamagePercent", 100);
    public static final GameRules.Key<GameRules.IntegerValue> WATER_CE = integer("jjkbrpTsWaterCeCost", 750);
    public static final GameRules.Key<GameRules.IntegerValue> WATER_DRAIN = integer("jjkbrpTsWaterCePerSecond", 100);
    public static final GameRules.Key<GameRules.IntegerValue> WATER_CD = integer("jjkbrpTsWaterCooldownTicks", 160);

    public static final GameRules.Key<GameRules.IntegerValue> OROCHI_DURATION = integer("jjkbrpTsOrochiHoldTicks", 80);
    public static final GameRules.Key<GameRules.IntegerValue> OROCHI_DPS = integer("jjkbrpTsOrochiDamagePerSecond", 4);
    public static final GameRules.Key<GameRules.IntegerValue> OROCHI_PULL_TENTHS = integer("jjkbrpTsOrochiPullDistanceTenths", 25);
    public static final GameRules.Key<GameRules.IntegerValue> OROCHI_BREAK_BUDGET = integer("jjkbrpTsOrochiBreakBudget", 12);
    public static final GameRules.Key<GameRules.IntegerValue> OROCHI_CE = integer("jjkbrpTsOrochiCeCost", 300);
    public static final GameRules.Key<GameRules.IntegerValue> OROCHI_DRAIN = integer("jjkbrpTsOrochiCePerSecond", 75);
    public static final GameRules.Key<GameRules.IntegerValue> OROCHI_CD = integer("jjkbrpTsOrochiCooldownTicks", 160);

    public static final GameRules.Key<GameRules.IntegerValue> TOAD_SWIM_PERCENT = integer("jjkbrpTsToadSwimPercent", 150);
    public static final GameRules.Key<GameRules.IntegerValue> TOAD_LEAP_HUNDREDTHS = integer("jjkbrpTsToadLeapHundredths", 85);
    public static final GameRules.Key<GameRules.IntegerValue> TOAD_LONG_REACH_TENTHS = integer("jjkbrpTsToadLongReachTenths", 90);
    public static final GameRules.Key<GameRules.IntegerValue> TOAD_JAB_REACH_TENTHS = integer("jjkbrpTsToadJabReachTenths", 45);
    public static final GameRules.Key<GameRules.IntegerValue> TOAD_TONGUE_DAMAGE_PERCENT = integer("jjkbrpTsToadTongueDamagePercent", 50);
    public static final GameRules.Key<GameRules.IntegerValue> TOAD_TRAP_RADIUS_TENTHS = integer("jjkbrpTsToadTrapRadiusTenths", 60);
    public static final GameRules.Key<GameRules.IntegerValue> TOAD_TRAP_DURATION = integer("jjkbrpTsToadTrapDurationTicks", 0);
    public static final GameRules.Key<GameRules.IntegerValue> TOAD_TONGUE_HP = integer("jjkbrpTsToadTongueHp", 80);
    public static final GameRules.Key<GameRules.IntegerValue> TOAD_TRAP_CE = integer("jjkbrpTsToadTrapCeCost", 225);
    public static final GameRules.Key<GameRules.IntegerValue> TOAD_TRAP_CD = integer("jjkbrpTsToadTrapCooldownTicks", 200);

    public static final GameRules.Key<GameRules.IntegerValue> OX_DAMAGE = integer("jjkbrpTsOxDamage", 20);
    public static final GameRules.Key<GameRules.IntegerValue> OX_SPEED_HUNDREDTHS = integer("jjkbrpTsOxSpeedHundredths", 190);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RADIUS = integer("jjkbrpTsOxChargeRadius", 64);
    public static final GameRules.Key<GameRules.IntegerValue> OX_BREAK_BUDGET = integer("jjkbrpTsOxBreakBudget", 48);
    public static final GameRules.Key<GameRules.IntegerValue> OX_CE = integer("jjkbrpTsOxChargeCeCost", 400);
    public static final GameRules.Key<GameRules.IntegerValue> OX_CD = integer("jjkbrpTsOxChargeCooldownTicks", 160);
    public static final GameRules.Key<GameRules.IntegerValue> OX_STEER_DEGREES = integer("jjkbrpTsOxSteerDegrees", 5);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RIDE_BREAK_BUDGET = integer("jjkbrpTsOxRideBreakBudget", 192);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RIDE_CE = integer("jjkbrpTsOxRideCeCost", 400);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RIDE_DRAIN = integer("jjkbrpTsOxRideCePerSecond", 100);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RIDE_DRAIN_GROWTH_PERCENT = integer("jjkbrpTsOxRideCeGrowthPercentPerSecond", 15);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RIDE_DAMAGE_GAIN_PERCENT = integer("jjkbrpTsOxRideDamageGainPercentPerSecond", 12);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RIDE_TURN_LOSS_PERCENT = integer("jjkbrpTsOxRideTurnLossPercentPerDegree", 5);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RIDE_STRAIGHT_TOLERANCE_TENTHS = integer("jjkbrpTsOxRideStraightToleranceTenths", 5);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RIDE_MIN_DAMAGE_PERCENT = integer("jjkbrpTsOxRideMinimumDamagePercent", 50);
    public static final GameRules.Key<GameRules.IntegerValue> OX_RIDE_CD = integer("jjkbrpTsOxRideCooldownTicks", 200);

    public static final GameRules.Key<GameRules.IntegerValue> DEFENSIVE_NEAR = integer("jjkbrpTsDefensiveNearRadius", 6);
    public static final GameRules.Key<GameRules.IntegerValue> DEFENSIVE_REACT = integer("jjkbrpTsDefensiveReactRadius", 10);
    public static final GameRules.Key<GameRules.IntegerValue> OFFENSIVE_RANGE = integer("jjkbrpTsOffensiveRange", 24);
    public static final GameRules.Key<GameRules.IntegerValue> DOG_DEFENSE_CD = integer("jjkbrpTsDogDefenseCooldownTicks", 40);
    public static final GameRules.Key<GameRules.IntegerValue> DEER_HEAL_TENTHS = integer("jjkbrpTsDeerHealTenths", 10);
    public static final GameRules.Key<GameRules.IntegerValue> ALLY_RANGE = integer("jjkbrpTsAllyTargetRange", 100);

    private TenShadowsRules() {
    }

    public static void init() {
    }

    public static boolean enabled(LevelAccessor level, GameRules.Key<GameRules.BooleanValue> key) {
        return level != null && level.getLevelData().getGameRules().getBoolean(MASTER)
                && level.getLevelData().getGameRules().getBoolean(key);
    }

    public static boolean enabled(Entity source, GameRules.Key<GameRules.BooleanValue> key) {
        return source != null && enabled(source.level(), key);
    }

    public static int value(LevelAccessor level, GameRules.Key<GameRules.IntegerValue> key, int fallback) {
        return level == null ? fallback : level.getLevelData().getGameRules().getInt(key);
    }

    public static int value(Entity source, GameRules.Key<GameRules.IntegerValue> key, int fallback) {
        return source == null ? fallback : value(source.level(), key, fallback);
    }

    public static int ce(Entity source, TenShadowsMove move) {
        return switch (move) {
            case SHADOW_HOUNDS -> value(source, DOG_CE, 200);
            case REVEAL -> value(source, REVEAL_CE, 100);
            case FALL_COVER -> value(source, FALL_CE, 250);
            case ELEPHANT_CATCH -> value(source, ELEPHANT_CATCH_CE, 750);
            case RABBIT_SURF -> value(source, RABBIT_CE, 125);
            case ELEPHANT_STOMP -> value(source, ELEPHANT_CE, 750);
            case PIERCING_WATER -> value(source, WATER_CE, 750);
            case OROCHI_GRAB -> value(source, OROCHI_CE, 300);
            case TOAD_TRAP -> value(source, TOAD_TRAP_CE, 225);
            case OX_CHARGE -> value(source, OX_CE, 400);
            case OX_RIDE -> value(source, OX_RIDE_CE, 400);
        };
    }

    public static int cooldown(Entity source, TenShadowsMove move) {
        return switch (move) {
            case SHADOW_HOUNDS -> value(source, DOG_CD, 200);
            case REVEAL -> value(source, REVEAL_CD, 100);
            case FALL_COVER -> value(source, FALL_CD, 50);
            case ELEPHANT_CATCH -> value(source, ELEPHANT_CATCH_CD, 100);
            case RABBIT_SURF -> value(source, RABBIT_CD, 120);
            case ELEPHANT_STOMP -> value(source, ELEPHANT_CD, 200);
            case PIERCING_WATER -> value(source, WATER_CD, 160);
            case OROCHI_GRAB -> value(source, OROCHI_CD, 160);
            case TOAD_TRAP -> value(source, TOAD_TRAP_CD, 200);
            case OX_CHARGE -> value(source, OX_CD, 160);
            case OX_RIDE -> value(source, OX_RIDE_CD, 200);
        };
    }

    /** Detailed help text shown by the addon's gamerule HUD. */
    public static String description(String id, String label) {
        return switch (id) {
            case "jjkbrpTsReworkEnabled" -> "Master switch for the complete Ten Shadows rework. Disabling it leaves the original JujutsuCraft summon behavior untouched.";
            case "jjkbrpTsShadowHoundsEnabled" -> "Enables Shift + Divine Dog Black: three incomplete shadow hounds leap, air-run, dive through targets, and leave disabling shadow zones.";
            case "jjkbrpTsDivineDogRevealEnabled" -> "Enables right-click reveal for White, Black, and Totality while preserving their original bark or howl interaction.";
            case "jjkbrpTsFallCoverEnabled" -> "Enables held-shift fall recovery using a tamed Nue or Rabbit, including fall-damage cancellation and next-ground-touch reset.";
            case "jjkbrpTsElephantCatchEnabled" -> "Enables the airborne double-shift Max Elephant catch and landing stomp.";
            case "jjkbrpTsNueRideEnabled" -> "Enables the addon's faster rider-controlled Nue flight behavior.";
            case "jjkbrpTsRabbitSurfEnabled" -> "Enables Shift + Rabbit Escape as the offensive rabbit surf wave.";
            case "jjkbrpTsElephantStompEnabled" -> "Enables plain Shift + Max Elephant as the high-altitude crushing drop.";
            case "jjkbrpTsPiercingWaterEnabled" -> "Enables Shift + look down at the caster's feet to route Max Elephant into Piercing Water.";
            case "jjkbrpTsOrochiGrabEnabled" -> "Enables the held Shift Great Serpent bite, hold, and drag variant.";
            case "jjkbrpTsToadRideEnabled" -> "Enables riding inside a base Toad with redirected damage, leap control, swimming, and air support.";
            case "jjkbrpTsToadTongueEnabled" -> "Enables the Toad's replacement Attack and Barrage tongue moves while ridden.";
            case "jjkbrpTsToadTrapEnabled" -> "Enables Shift + Toad as the three-tongue target trap.";
            case "jjkbrpTsToadTrapDurationTicks" -> "Optional safety timeout for Toad Tongue Trap. Default 0 has no timeout, so the victim must break every tether to escape.";
            case "jjkbrpTsToadTongueHp" -> "Durability of each Toad Trap tether. Every 10 points equal one hit; each tether always requires at least 8 hits.";
            case "jjkbrpTsOxChargeEnabled" -> "Enables Shift + Piercing Ox as the destructive aimed charge.";
            case "jjkbrpTsOxRideEnabled" -> "Enables Shift + look down as a sustained Piercing Ox ride. It continues until Shift is released, the rider is interrupted, CE is exhausted, or the Ox becomes stuck.";
            case "jjkbrpTsRevealCeCost" -> "Cursed-energy cost for Divine Dog Reveal. Default: 100 CE, equal to a normal Divine Dog summon.";
            case "jjkbrpTsFallCoverCeCost" -> "Cursed-energy cost for Nue/Rabbit fall cover. Default: 250 CE so either random result can never undercut its normal summon.";
            case "jjkbrpTsElephantCatchCeCost" -> "Cursed-energy cost for the double-Shift Max Elephant catch. Default: 750 CE, equal to a normal Max Elephant summon.";
            case "jjkbrpTsRabbitSurfCeCost" -> "Initial cursed-energy cost for Rabbit Surf. Default: 125 CE, matching normal Rabbit Escape; the wave then drains 50 CE per second.";
            case "jjkbrpTsRabbitSurfCePerSecond" -> "Cursed energy drained per second while Rabbit Surf remains active. Default: 50 CE/s.";
            case "jjkbrpTsWaterCeCost" -> "Initial cursed-energy cost for Piercing Water. Default: 750 CE, matching normal Max Elephant; charging and firing then drain up to 100 CE per second.";
            case "jjkbrpTsWaterCePerSecond" -> "Maximum cursed-energy drain per second for Piercing Water's charge and firing cycle. Default: 100 CE/s.";
            case "jjkbrpTsOrochiCeCost" -> "Initial cursed-energy cost for the Great Serpent Shift grab. Default: 300 CE, matching the normal summon.";
            case "jjkbrpTsOrochiCePerSecond" -> "Cursed energy drained per second while Great Serpent extends, holds, or drags its victim. Default: 75 CE/s.";
            case "jjkbrpTsOxRideCeCost" -> "Initial cursed-energy cost for the sustained Piercing Ox ride. Default: 400 CE, matching the normal summon.";
            case "jjkbrpTsOxRideCePerSecond" -> "Base cursed-energy drain per second for Piercing Ox ride before elapsed-time growth is applied. Default: 100 CE/s.";
            case "jjkbrpTsElephantStompCeCost" -> "Cursed-energy cost for the Shift Max Elephant sky stomp. Default: 750 CE, equal to the normal summon.";
            case "jjkbrpTsOxChargeCeCost" -> "Cursed-energy cost for the instant Piercing Ox charge. Default: 400 CE, equal to the normal summon.";
            case "jjkbrpTsBehaviorWheelEnabled" -> "Adds the Ten Shadows behavior page to the skill wheel and enables behavior control for non-shift base summons.";
            case "jjkbrpTsStanceEnabled" -> "Shows the single auto-active Stance wheel button. Selecting it toggles all owned base summons between Defensive and Offensive.";
            case "jjkbrpTsTargetingEnabled" -> "Shows the Target wheel button, RED revealed-hostile selection, GREEN ally selection, and Attack-move confirmation flow.";
            case "jjkbrpTsDogDefenseEnabled" -> "Allows Divine Dogs in Defensive stance to trigger a no-combo-cost martial guard against melee or dodge against projectiles.";
            case "jjkbrpTsRabbitDefenseEnabled" -> "Allows Rabbit Escape in Defensive stance to form a one-hit shield wall and take the intercepted damage.";
            case "jjkbrpTsDeerDefenseEnabled" -> "Makes Round Deer prioritize healing the player or assigned ally in Defensive stance.";
            case "jjkbrpTsNpcMegumiAiEnabled" -> "Allows supported Megumi NPCs to use Ten Shadows variants and behavior logic.";
            case "jjkbrpTsAimRangeBlocks" -> "Divine Dog reveal radius and maximum RED target aiming distance, in blocks. Default: 100.";
            case "jjkbrpTsLockBreakRangeBlocks" -> "Distance at which an individual RED Divine Dog mark is removed from the owner. Default: 128 blocks.";
            case "jjkbrpTsLookDownPitchDegrees" -> "Minimum downward pitch before the feet ray-check can route Elephant to Piercing Water or Ox to ride mode. Default: 55 degrees.";
            case "jjkbrpTsElephantStompHeight" -> "Spawn height above the RED lock, aimed ground point, or maximum look point for Shift + Max Elephant. Default: 32 blocks.";
            case "jjkbrpTsElephantStompDamage" -> "Shift + Max Elephant impact damage before the original summon damage pipeline. Default: 30.";
            case "jjkbrpTsOxChargeRadius" -> "Maximum destructive travel radius for the non-ride Piercing Ox charge. Default: 64 blocks.";
            case "jjkbrpTsOxSteerDegrees" -> "Piercing Ox turning per tick at full A/D input. Looking around never steers it; releasing A/D resumes straight-line momentum gain. Default: 5 degrees.";
            case "jjkbrpTsOxRideCeGrowthPercentPerSecond" -> "Ride-time pressure on Piercing Ox CE drain. Each elapsed second adds this percentage of the base drain; default 15%.";
            case "jjkbrpTsOxRideDamageGainPercentPerSecond" -> "Unbounded damage-multiplier gain while Piercing Ox remains within its straight-line tolerance. Default: +12 percentage points per second.";
            case "jjkbrpTsOxRideTurnLossPercentPerDegree" -> "Sharp multiplicative momentum loss for every degree Piercing Ox actually turns in a tick. Default: 5% per degree.";
            case "jjkbrpTsOxRideStraightToleranceTenths" -> "Heading change still treated as straight driving, in tenths of a degree. Default: 5 (0.5 degrees).";
            case "jjkbrpTsOxRideMinimumDamagePercent" -> "Lowest Piercing Ox ride damage after cornering. Values below 50 are clamped to the required 50% floor.";
            case "jjkbrpTsDefensiveNearRadius" -> "Preferred distance that Defensive base summons maintain from the player or assigned ally. Default: 6 blocks.";
            case "jjkbrpTsDefensiveReactRadius" -> "Defensive stance threat radius around the protected player or ally. Default: 10 blocks.";
            case "jjkbrpTsOffensiveRange" -> "Free-engagement search radius used by Offensive base summons. Default: 24 blocks.";
            case "jjkbrpTsDogDefenseCooldownTicks" -> "Dedicated delay between Divine Dog automatic martial defenses. This does not spend combo hits or martial points. Default: 40 ticks.";
            case "jjkbrpTsDeerHealTenths" -> "Round Deer Defensive healing every 20 ticks, measured in tenths of a health point. Default: 10 (1.0 health).";
            case "jjkbrpTsAllyTargetRange" -> "Range in which Target mode highlights eligible non-hostiles and same-profession players GREEN. Default: 100 blocks.";
            default -> numericDescription(id, label);
        };
    }

    private static String numericDescription(String id, String label) {
        String lower = id == null ? "" : id.toLowerCase();
        if (lower.endsWith("enabled")) {
            return "Enables or disables " + label + " without disabling unrelated Ten Shadows features.";
        }
        if (lower.endsWith("cecost")) {
            return "Initial cursed-energy cost for " + label + ". Channel drains, when present, are configured separately.";
        }
        if (lower.endsWith("cepersecond")) {
            return "Cursed energy drained per second while " + label + " remains active. Empty CE cancels the move.";
        }
        if (lower.endsWith("cooldownticks")) {
            return "Shared base-skill-slot cooldown for " + label + ", measured in server ticks and shown on both the original HUD and skill wheel.";
        }
        if (lower.endsWith("durationticks") || lower.endsWith("holdticks") || lower.endsWith("standticks")) {
            return "Server-tick duration for " + label + ". Twenty ticks equal one second.";
        }
        if (lower.endsWith("percent")) {
            return "Percentage tuning for " + label + ". A value of 100 keeps the referenced original-mod value.";
        }
        if (lower.endsWith("damage") || lower.endsWith("damagepersecond")) {
            return "Base damage tuning for " + label + "; final damage follows the original mod's owner and summon scaling pipeline.";
        }
        if (lower.contains("breakbudget")) {
            return "Maximum number of eligible blocks " + label + " may destroy during one activation.";
        }
        if (lower.contains("hardness")) {
            return "Maximum block hardness affected by " + label + ", stored in tenths where applicable.";
        }
        if (lower.contains("speed")) {
            return "Movement-speed tuning for " + label + ", stored as a percentage or hundredths as named.";
        }
        if (lower.contains("radius") || lower.endsWith("blocks")) {
            return "Range or radius tuning for " + label + ", measured in blocks unless the name specifies tenths.";
        }
        if (lower.contains("height") || lower.contains("lift")) {
            return "Vertical-distance tuning for " + label + ", measured in blocks.";
        }
        if (lower.contains("reach") || lower.contains("pull")) {
            return "Distance tuning for " + label + ", stored in tenths of a block.";
        }
        return "Runtime Ten Shadows tuning for " + label + ". Changes are server-authoritative and reflected by the addon gamerule HUD.";
    }

    private static GameRules.Key<GameRules.BooleanValue> bool(String id, boolean value) {
        return GameRules.register(id, GameRules.Category.PLAYER, GameRules.BooleanValue.create(value));
    }

    private static GameRules.Key<GameRules.IntegerValue> integer(String id, int value) {
        return GameRules.register(id, GameRules.Category.PLAYER, GameRules.IntegerValue.create(value));
    }
}
