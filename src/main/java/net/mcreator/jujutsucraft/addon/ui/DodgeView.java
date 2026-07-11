package net.mcreator.jujutsucraft.addon.ui;

/**
 * <b>Pure</b> presentation logic for the dodge HUD indicators.
 *
 * <p>This class is free of {@code Minecraft}/{@code GuiGraphics} dependencies so it can be unit/property tested
 * with jqwik. It only holds the functions that compute "what to show" for the dodge HUD, separated from the
 * draw calls.</p>
 *
 * <p>Per the Martial UI Overhaul (Req 6.1, 6.2), the dodge cooldown is now surfaced as the
 * Dodge_Cooldown_Line inside the Combo_HUD, and there is no longer a standalone Stamina_Indicator: Cursed
 * Energy (the "stamina" the dodge consumes) is read directly from the base mod's existing Cursed Energy bar.
 * Consequently {@link #cooldownProgress(int, int)} is <b>kept and reused</b> to drain the Dodge_Cooldown_Line,
 * while {@link #staminaSufficient(float, float)} and {@link #MAX_EXHAUSTION} are <b>deprecated</b> (the addon no
 * longer draws a stamina indicator).</p>
 */
public final class DodgeView {

	private DodgeView() {
	}

	/**
	 * The food-exhaustion ceiling used as the bound for the stamina check, matching
	 * {@code DodgeSystem.MAX_EXHAUSTION} server-side (Minecraft {@code FoodData} clamps exhaustion at this level).
	 *
	 * <p>Kept in sync with the server-side constant so {@link #staminaSufficient(float, float)} returns the same
	 * result as the stamina branch of {@code DodgeSystem.canDodge}.</p>
	 *
	 * @deprecated The addon no longer draws a standalone Stamina_Indicator (Req 6.2): Cursed Energy is read
	 *             directly from the base mod's existing Cursed Energy bar. Retained for backward compatibility;
	 *             do not use for new UI.
	 */
	@Deprecated
	public static final float MAX_EXHAUSTION = 40.0F;

	/**
	 * The Stamina_Indicator reports "sufficient" to perform a dodge if and only if adding {@code staminaCost} to
	 * the current {@code exhaustion} does not exceed the {@link #MAX_EXHAUSTION} ceiling - the same stamina
	 * condition as {@code DodgeSystem.canDodge} server-side.
	 *
	 * <p>Invalid values ({@code NaN}, or a negative {@code staminaCost}) are treated as "insufficient" (returns
	 * {@code false}), consistent with the server rejecting the dodge in those cases.</p>
	 *
	 * @param exhaustion  the Player's current food exhaustion (read from {@code mc.player.getFoodData()})
	 * @param staminaCost the stamina cost (already converted to exhaustion) for one dodge
	 * @return {@code true} if there is enough stamina for one dodge
	 * @deprecated The addon no longer draws a standalone Stamina_Indicator (Req 6.2): Cursed Energy is read
	 *             directly from the base mod's existing Cursed Energy bar, so this presentation check is no
	 *             longer used by the dodge HUD. Retained for backward compatibility; do not use for new UI.
	 */
	@Deprecated
	public static boolean staminaSufficient(float exhaustion, float staminaCost) {
		if (Float.isNaN(exhaustion) || Float.isNaN(staminaCost) || staminaCost < 0.0F) {
			return false;
		}
		return exhaustion + staminaCost <= MAX_EXHAUSTION;
	}

	/**
	 * Progress ratio for the Dodge_Cooldown_Line (drawn inside the Combo_HUD per Req 4.8, 6.1):
	 * {@code clamp(remaining / max)} into {@code [0, 1]}.
	 *
	 * <p>The denominator uses {@code Math.max(1, max)} to avoid divide-by-zero / NaN. The result is clamped into
	 * {@code [0, 1]} so it is monotonically <b>non-increasing</b> as {@code remaining} decreases (the cooldown
	 * runs down to 0 -> the Dodge_Cooldown_Line drains steadily until the dodge is ready again).</p>
	 *
	 * @param remaining the cooldown ticks remaining
	 * @param max       the total cooldown duration (ticks)
	 * @return the ratio in {@code [0, 1]}
	 */
	public static float cooldownProgress(int remaining, int max) {
		int safeMax = Math.max(1, max);
		float ratio = (float) remaining / (float) safeMax;
		if (ratio < 0.0F) {
			return 0.0F;
		}
		if (ratio > 1.0F) {
			return 1.0F;
		}
		return ratio;
	}
}
