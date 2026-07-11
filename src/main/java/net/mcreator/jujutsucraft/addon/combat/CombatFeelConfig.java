package net.mcreator.jujutsucraft.addon.combat;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;

/**
 * Immutable snapshot of Martial combat-feel gamerules for one decision pass.
 *
 * <p>Each feature keeps its own enabled flag so disabling guard, dodge, RCT, or clash only no-ops that
 * branch and never suppresses unrelated combat-feel systems.</p>
 */
public record CombatFeelConfig(
		Beatdown beatdown,
		Guard guard,
		Dodge dodge,
		Rct rct,
		Clash clash) {
	private static final CombatFeelConfig DEFAULTS = new CombatFeelConfig(
			new Beatdown(true, 2, 3, 16),
			new Guard(true, true, true, true, true, 5, 3, 0.5D, 0.5D, 30),
			new Dodge(true, true, 1, 8, 20, 10, 0.9D, 4),
			new Rct(true),
			new Clash(true, 40, 12, 12));

	public static CombatFeelConfig defaults() {
		return DEFAULTS;
	}

	public static CombatFeelConfig snapshot(Entity entity) {
		if (entity == null) {
			return defaults();
		}
		return snapshot(entity.level());
	}

	public static CombatFeelConfig snapshot(LevelAccessor world) {
		if (world == null) {
			return defaults();
		}

		int sukunaMaxHits = AddonGameRules.martialSukunaClusterMaxHits(world);
		int sukunaMinHits = AddonGameRules.martialSukunaClusterMinHits(world);

		return new CombatFeelConfig(
				new Beatdown(
						AddonGameRules.addonEnabled(world),
						sukunaMinHits,
						sukunaMaxHits,
						AddonGameRules.martialBeatdownFullThreshold(world)),
				new Guard(
						AddonGameRules.enabled(world, AddonGameRules.MARTIAL_PERFECT_BLOCK_ENABLED),
						AddonGameRules.enabled(world, AddonGameRules.MARTIAL_PARRY_ENABLED),
						AddonGameRules.enabled(world, AddonGameRules.MARTIAL_AUTO_COUNTER_ENABLED),
						AddonGameRules.enabled(world, AddonGameRules.MARTIAL_PROJECTILE_DEFLECT_ENABLED),
						AddonGameRules.enabled(world, AddonGameRules.MARTIAL_BLOCK_REDUCTION_ENABLED),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_PERFECT_BLOCK_WINDOW_TICKS, 5, 0, 100),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_PARRY_WINDOW_TICKS, 3, 0, 100),
						AddonGameRules.clampedPercent(world, AddonGameRules.MARTIAL_BLOCK_DAMAGE_REMAINING_PERCENT, 50),
						AddonGameRules.clampedPercent(world, AddonGameRules.MARTIAL_OVERPOWER_PROJECTILE_DAMAGE_REMAINING_PERCENT, 50),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_DEFLECT_POWER_THRESHOLD, 30, 0, 100000)),
				new Dodge(
						AddonGameRules.enabled(world, AddonGameRules.MARTIAL_DODGE_ENABLED),
						AddonGameRules.enabled(world, AddonGameRules.MARTIAL_DODGE_ESCAPE_ENABLED),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_DODGE_COMBO_COST, 1, 0, ComboConstants.COMBO_HIT_MAX),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_DODGE_ESCAPE_COMBO_COST, 12, 0, ComboConstants.COMBO_HIT_MAX),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_DODGE_COOLDOWN_TICKS, 20, 0, 1200),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_DODGE_IFRAME_TICKS, 10, 0, 200),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_DODGE_DISTANCE, 90, 0, 1000) / 100.0D,
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_DODGE_PING_MARGIN_TICKS, 4, 0, 200)),
				new Rct(AddonGameRules.enabled(world, AddonGameRules.MARTIAL_RCT_BEATDOWN_INTERRUPT_ENABLED)),
				new Clash(
						AddonGameRules.enabled(world, AddonGameRules.MARTIAL_BEATDOWN_CLASH_ENABLED),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_CLASH_WINDOW_TICKS, 40,
								BeatdownClashSystem.MIN_CLASH_WINDOW_TICKS, BeatdownClashSystem.MAX_CLASH_WINDOW_TICKS),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_CLASH_COMBO_THRESHOLD, 12, 0, ComboConstants.COMBO_HIT_MAX),
						AddonGameRules.clampedInt(world, AddonGameRules.MARTIAL_CLASH_COMBO_COST, 12, 0, ComboConstants.COMBO_HIT_MAX)));
	}

	public record Beatdown(boolean enabled, int sukunaClusterMinHits, int sukunaClusterMaxHits, int fullThreshold) {
	}

	public record Guard(boolean perfectBlockEnabled, boolean parryEnabled, boolean autoCounterEnabled,
			boolean projectileDeflectEnabled, boolean blockReductionEnabled, int perfectBlockWindowTicks,
			int parryWindowTicks, double blockDamageRemainingRatio, double overpowerProjectileDamageRemainingRatio,
			int deflectPowerThreshold) {
	}

	public record Dodge(boolean enabled, boolean escapeEnabled, int comboCost, int escapeComboCost,
			int cooldownTicks, int iframeTicks, double distance, int pingMarginTicks) {
	}

	public record Rct(boolean beatdownInterruptEnabled) {
	}

	public record Clash(boolean enabled, int windowTicks, int comboThreshold, int comboCost) {
	}
}
