package net.mcreator.jujutsucraft.addon.combat;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.AddonGlowManager;
import net.mcreator.jujutsucraft.addon.BlueRedPurpleNukeMod;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.limb.LimbCapabilityProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Logic for the Omnidirectional_Dodge (active multi-directional dodge).
 */
public final class DodgeSystem {

	private DodgeSystem() {
	}

	// --- Movement-key bitmask (W=1, S=2, A=4, D=8) ---
	public static final int MOVE_FORWARD = 1;
	public static final int MOVE_BACK = 2;
	public static final int MOVE_LEFT = 4;
	public static final int MOVE_RIGHT = 8;

	/** The eight dodge directions, resolved relative to player yaw during execution. */
	public enum DodgeDirection {
		BACKWARD, FORWARD, LEFT, RIGHT, BACK_LEFT, BACK_RIGHT, FORWARD_LEFT, FORWARD_RIGHT
	}

	public enum DodgeEscapeOutcome {
		NONE, NO_ESCAPE, ESCAPE, CLASH
	}

	public record DodgeInput(boolean doubleTapShift, int moveMask, long clientTimeMs) {
	}

	public static final int DOUBLE_TAP_WINDOW_TICKS = (int) ((ComboConstants.DOUBLE_TAP_WINDOW_MS + 49L) / 50L);

	public record DodgeConfig(boolean enabled, int cost, int cooldownTicks, int iframeTicks, double distance,
			int pingMarginTicks) {
		public DodgeConfig {
			cost = Math.max(0, cost);
			cooldownTicks = Math.max(0, cooldownTicks);
			iframeTicks = Math.max(0, iframeTicks);
			distance = Math.max(0.0D, distance);
			pingMarginTicks = Math.max(0, pingMarginTicks);
		}
	}

	public record DodgeResolution(boolean allowed, DodgeDirection direction, int comboBefore, int comboAfter,
			long cooldownUntil, long iframeUntil, DodgeEscapeOutcome escapeOutcome, String denialReason) {
	}

	private static final int DODGE_ANIMATION_TICKS = 13;
	private static final int DODGE_SIDE_ANIMATION_TICKS = 7;
	private static final String ANIM_DODGE_F = "dodge_f";
	private static final String ANIM_DODGE_B = "dodge_b";
	private static final String ANIM_DODGE_L = "dodge_l";
	private static final String ANIM_DODGE_R = "dodge_r";

	public static DodgeEscapeOutcome resolveBeatdownEscape(int comboCounter, int escapeCost, int clashThreshold,
			boolean dodgeEscapeEnabled, boolean clashEnabled) {
		if (!dodgeEscapeEnabled) {
			return DodgeEscapeOutcome.NO_ESCAPE;
		}
		int combo = Math.max(0, comboCounter);
		int normalizedEscapeCost = Math.max(0, escapeCost);
		int normalizedClashThreshold = Math.max(normalizedEscapeCost, clashThreshold);
		if (combo < normalizedEscapeCost) {
			return DodgeEscapeOutcome.NO_ESCAPE;
		}
		if (clashEnabled && combo >= normalizedClashThreshold) {
			return DodgeEscapeOutcome.CLASH;
		}
		return DodgeEscapeOutcome.ESCAPE;
	}

	public static DodgeDirection resolveDirectionModel(int moveMask) {
		boolean forward = (moveMask & MOVE_FORWARD) != 0;
		boolean back = (moveMask & MOVE_BACK) != 0;
		boolean left = (moveMask & MOVE_LEFT) != 0;
		boolean right = (moveMask & MOVE_RIGHT) != 0;

		if (forward && back) {
			forward = false;
			back = false;
		}
		if (left && right) {
			left = false;
			right = false;
		}

		if (forward) {
			if (left) return DodgeDirection.FORWARD_LEFT;
			if (right) return DodgeDirection.FORWARD_RIGHT;
			return DodgeDirection.FORWARD;
		}
		if (back) {
			if (left) return DodgeDirection.BACK_LEFT;
			if (right) return DodgeDirection.BACK_RIGHT;
			return DodgeDirection.BACKWARD;
		}
		if (left) return DodgeDirection.LEFT;
		if (right) return DodgeDirection.RIGHT;
		return DodgeDirection.BACKWARD;
	}

	public static DodgeResolution resolve(DodgeInput input, DodgeConfig config, int comboCounter, long cooldownUntil,
			long serverTick) {
		DodgeDirection direction = resolveDirectionModel(input == null ? 0 : input.moveMask());
		int comboBefore = Math.max(0, comboCounter);
		if (input == null || !input.doubleTapShift()) {
			return denied(direction, comboBefore, cooldownUntil, serverTick, "no_double_tap");
		}
		if (config == null || !config.enabled()) {
			return denied(direction, comboBefore, cooldownUntil, serverTick, "disabled");
		}
		if (serverTick < cooldownUntil) {
			return denied(direction, comboBefore, cooldownUntil, serverTick, "cooldown");
		}
		long margin = Math.max(0L, config.pingMarginTicks());
		if (input.clientTimeMs() < 0L || input.clientTimeMs() > DOUBLE_TAP_WINDOW_TICKS + margin) {
			return denied(direction, comboBefore, cooldownUntil, serverTick, "double_tap_interval");
		}
		// A dodge now REQUIRES at least `required` combo points: a player with 0 combo (or fewer than
		// the configured cost) cannot dodge. The dodge itself remains cursed-energy free; it is gated
		// purely on accumulated combo points.
		int required = Math.max(1, config.cost());
		if (comboBefore < required) {
			return denied(direction, comboBefore, cooldownUntil, serverTick, "no_combo");
		}
		// comboBefore is guaranteed >= required >= cost, so the dodge spends the full configured cost.
		int spend = Math.min(config.cost(), comboBefore);
		return new DodgeResolution(true, direction, comboBefore, comboBefore - spend,
				serverTick + config.cooldownTicks(), serverTick + config.iframeTicks(), DodgeEscapeOutcome.NONE, "");
	}

	private static DodgeResolution denied(DodgeDirection direction, int comboBefore, long cooldownUntil, long serverTick,
			String reason) {
		return new DodgeResolution(false, direction, comboBefore, comboBefore, cooldownUntil, serverTick,
				DodgeEscapeOutcome.NONE, reason);
	}

	public static boolean canDodge(long now, long cooldownUntil, int comboCounter, int comboCost,
			long serverObservedInterval, long pingMarginTicks) {
		DodgeConfig config = new DodgeConfig(true, comboCost, 0, 0, 0.0D,
				(int) Math.min(Integer.MAX_VALUE, Math.max(0L, pingMarginTicks)));
		DodgeInput input = new DodgeInput(true, 0, serverObservedInterval);
		return resolve(input, config, comboCounter, cooldownUntil, now).allowed();
	}

	public static boolean iframeCoversHit(long iframeStart, int iframeTicks, long hitTick) {
		if (iframeTicks <= 0) {
			return false;
		}
		return hitTick >= iframeStart && hitTick < iframeStart + iframeTicks;
	}

	public static boolean iframeCoversHit(long iframeUntil, long hitTick) {
		return iframeUntil > 0L && hitTick < iframeUntil;
	}

	static boolean iframeCoversHitForReflexLevel(int reflexLevel, long iframeUntil, long hitTick) {
		int level = Math.max(0, Math.min(MartialSkills.MAX_LEVEL, reflexLevel));
		return level > 0 && iframeCoversHit(iframeUntil, hitTick);
	}

	public static boolean hasActiveDodgeIframe(LivingEntity entity) {
		if (entity == null) {
			return false;
		}
		return iframeCoversHitForReflexLevel(
				MartialSkills.getLevel(entity, MartialSkills.Skill.DODGE_REFLEX),
				entity.getPersistentData().getLong(ComboConstants.KEY_DODGE_IFRAME_UNTIL),
				entity.tickCount);
	}

	public static void emitPerfectDodgeFeedback(ServerPlayer player) {
		if (player == null) {
			return;
		}
		ModNetworking.sendDodgeFeedback(player, true);
		if (!(player.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		BlockPos pos = player.blockPosition();
		serverLevel.playSound(null, pos, SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.PLAYERS, 0.85F, 1.75F);
		serverLevel.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(),
				10, 0.25, 0.35, 0.25, 0.03);
	}

	public static boolean tryDodgeFromInput(ServerPlayer player, int moveMask, long clientTimestamp) {
		if (player == null) {
			return false;
		}
		if (!AddonGameRules.enabled(player, AddonGameRules.MARTIAL_DODGE_ENABLED)) {
			return false;
		}
		if (LimbCapabilityProvider.get(player).map(limbs -> limbs.countSeveredLegs() >= 2).orElse(false)) {
			return false;
		}

		long now = player.tickCount;
		CompoundTag data = player.getPersistentData();
		if (BlueRedPurpleNukeMod.shouldGojoTeleportConsumeDodge(player)) {
			data.putLong(ComboConstants.KEY_LAST_SHIFT_TAP_TICK, 0L);
			return false;
		}
		DodgeConfig config = currentConfig(player);
		// The client has already confirmed the double-tap (reliable millisecond timing). The server
		// no longer reconstructs the double-tap from two packets - that was fragile and could drop the
		// dodge. We still validate gamerule, cooldown, and combo here. interval 0 = an accepted, in-window
		// double-tap. Clear any stale tap marker so the legacy detector can't interfere.
		data.putLong(ComboConstants.KEY_LAST_SHIFT_TAP_TICK, 0L);
		if (ComboHandler.isBeatdownVictim(player)) {
			DodgeResolution beatdownEscape = resolveBeatdownEscapeFromInput(player, config, moveMask, now);
			if (!beatdownEscape.allowed()) {
				return false;
			}
			applyDodge(player, beatdownEscape);
			return true;
		}
		DodgeResolution resolution = resolve(new DodgeInput(true, moveMask, 0L), config,
				data.getInt(ComboConstants.KEY_HIT_COUNT), data.getLong(ComboConstants.KEY_DODGE_COOLDOWN_UNTIL), now);
		if (!resolution.allowed()) {
			return false;
		}

		applyDodge(player, routeBeatdownEscape(player, resolution));
		return true;
	}

	private static DodgeResolution resolveBeatdownEscapeFromInput(ServerPlayer player, DodgeConfig config,
			int moveMask, long now) {
		CompoundTag data = player.getPersistentData();
		int comboBefore = Math.max(0, data.getInt(ComboConstants.KEY_HIT_COUNT));
		DodgeDirection direction = resolveDirectionModel(moveMask);
		if (config == null || !config.enabled()) {
			return denied(direction, comboBefore, data.getLong(ComboConstants.KEY_DODGE_COOLDOWN_UNTIL), now, "disabled");
		}
		int escapeCost = Math.max(12, AddonGameRules.martialDodgeEscapeComboCost(player));
		int clashThreshold = Math.max(12, AddonGameRules.martialClashComboThreshold(player));
		DodgeEscapeOutcome outcome = resolveBeatdownEscape(comboBefore, escapeCost, clashThreshold,
				AddonGameRules.enabled(player, AddonGameRules.MARTIAL_DODGE_ESCAPE_ENABLED),
				AddonGameRules.enabled(player, AddonGameRules.MARTIAL_BEATDOWN_CLASH_ENABLED));
		if (outcome == DodgeEscapeOutcome.NO_ESCAPE || outcome == DodgeEscapeOutcome.NONE) {
			return denied(direction, comboBefore, data.getLong(ComboConstants.KEY_DODGE_COOLDOWN_UNTIL), now, "beatdown_escape_no_combo");
		}
		int cost = outcome == DodgeEscapeOutcome.CLASH
				? Math.max(12, AddonGameRules.martialClashComboCost(player))
				: escapeCost;
		return new DodgeResolution(true, direction, comboBefore, Math.max(0, comboBefore - Math.max(0, cost)),
				now + config.cooldownTicks(), now + config.iframeTicks(), outcome, "");
	}

	// Package-private (not {@code private}) so the server-side double-tap detector can be exercised
	// directly by unit/property tests with a plain {@link CompoundTag}; behavior is unchanged.
	static long recordServerShiftTap(CompoundTag data, long serverTick, int pingMarginTicks) {
		long lastTap = data.getLong(ComboConstants.KEY_LAST_SHIFT_TAP_TICK);
		data.putLong(ComboConstants.KEY_LAST_SHIFT_TAP_TICK, serverTick);
		if (lastTap <= 0L) {
			return -1L;
		}
		long interval = serverTick - lastTap;
		long maxInterval = DOUBLE_TAP_WINDOW_TICKS + Math.max(0L, pingMarginTicks);
		// A fast double-tap may deliver both DodgeInputPackets within the same server tick
		// (player.tickCount unchanged), yielding interval == 0. That is still a valid double-tap
		// and must be accepted. Only reject negative intervals (tick went backwards) or
		// intervals that exceed the double-tap window (too-slow taps / a single tap).
		if (interval < 0L || interval > maxInterval) {
			return -1L;
		}
		data.putLong(ComboConstants.KEY_LAST_SHIFT_TAP_TICK, 0L);
		return interval;
	}

	private static DodgeResolution routeBeatdownEscape(ServerPlayer player, DodgeResolution normalResolution) {
		if (!ComboHandler.isBeatdownVictim(player)) {
			return normalResolution;
		}
		int escapeCost = Math.max(12, AddonGameRules.martialDodgeEscapeComboCost(player));
		int clashThreshold = Math.max(12, AddonGameRules.martialClashComboThreshold(player));
		DodgeEscapeOutcome outcome = resolveBeatdownEscape(normalResolution.comboBefore(), escapeCost, clashThreshold,
				AddonGameRules.enabled(player, AddonGameRules.MARTIAL_DODGE_ESCAPE_ENABLED),
				AddonGameRules.enabled(player, AddonGameRules.MARTIAL_BEATDOWN_CLASH_ENABLED));
		int cost = normalResolution.comboBefore() - normalResolution.comboAfter();
		if (outcome == DodgeEscapeOutcome.ESCAPE) {
			cost = escapeCost;
		} else if (outcome == DodgeEscapeOutcome.CLASH) {
			cost = Math.max(12, AddonGameRules.martialClashComboCost(player));
		}
		return new DodgeResolution(normalResolution.allowed(), normalResolution.direction(), normalResolution.comboBefore(),
				Math.max(0, normalResolution.comboBefore() - Math.max(0, cost)), normalResolution.cooldownUntil(),
				normalResolution.iframeUntil(), outcome, normalResolution.denialReason());
	}

	private static void applyDodge(ServerPlayer player, DodgeResolution resolution) {
		CompoundTag data = player.getPersistentData();
		data.putInt(ComboConstants.KEY_HIT_COUNT, resolution.comboAfter());
		data.putInt(ComboConstants.KEY_COMBO_COUNT, resolution.comboAfter());
		data.putLong(ComboConstants.KEY_DODGE_COOLDOWN_UNTIL, resolution.cooldownUntil());
		data.putLong(ComboConstants.KEY_DODGE_IFRAME_UNTIL, resolution.iframeUntil());

		int iframeTicks = Math.max(0, (int) (resolution.iframeUntil() - player.tickCount));
		if (iframeTicks > 0) {
			AddonGlowManager.applyIframeGlow(player, iframeTicks);
			// True invulnerability for the whole dodge window: set vanilla i-frames so EVERY damage
			// source is negated (not only Forge LivingHurtEvent). MartialCombatEvents.onLivingHurt still
			// covers modded damage that ignores invulnerableTime.
			player.invulnerableTime = Math.max(player.invulnerableTime, iframeTicks);
		}

		Vec3 push = dodgeVelocity(resolution.direction(), player.getYRot(), currentConfig(player).distance());
		Vec3 current = player.getDeltaMovement();
		player.setDeltaMovement(push.x, current.y, push.z);
		player.hasImpulse = true;
		player.hurtMarked = true;
		player.connection.send(new ClientboundSetEntityMotionPacket(player));

		boolean playDodgeAnimation = true;
		if (resolution.escapeOutcome() == DodgeEscapeOutcome.CLASH) {
			playDodgeAnimation = !startBeatdownDodgeClash(player, player.level().getGameTime());
			if (playDodgeAnimation) {
				ComboHandler.clearBeatdownLock(player);
			}
		} else if (resolution.escapeOutcome() == DodgeEscapeOutcome.ESCAPE) {
			ComboHandler.clearBeatdownLock(player);
		}

		if (playDodgeAnimation) {
			playDodgeAnimation(player, resolution.direction());
		}
		emitDodgeFeedback(player);
	}

	private static boolean startBeatdownDodgeClash(ServerPlayer victim, long now) {
		if (!(victim.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		String attackerId = victim.getPersistentData().getString("jjkbrp_grabbed_by");
		if (attackerId.isEmpty()) {
			return false;
		}
		try {
			Entity attacker = serverLevel.getEntity(java.util.UUID.fromString(attackerId));
			if (attacker instanceof LivingEntity livingAttacker) {
				return BeatdownClashSystem.startDodgeEscapeThreshold(livingAttacker, victim, now).isPresent();
			}
		} catch (IllegalArgumentException ignored) {
		}
		return false;
	}

	private static DodgeConfig currentConfig(ServerPlayer player) {
		int baseCooldown = AddonGameRules.positiveInt(player, AddonGameRules.MARTIAL_DODGE_COOLDOWN_TICKS,
				ComboConstants.DODGE_COOLDOWN_TICKS);
		int baseIframe = AddonGameRules.positiveInt(player, AddonGameRules.MARTIAL_DODGE_IFRAME_TICKS,
				ComboConstants.DODGE_IFRAME_TICKS);
		int reflexCooldown = MartialSkills.effectiveDodgeCooldown(player, baseCooldown, 0);
		// Conditioning shaves a little more off the Dodge_Cooldown on top of Reflex (endurance branch).
		int cooldown = Math.max(0, reflexCooldown - 2 * MartialSkills.getLevel(player, MartialSkills.Skill.DODGE_CONDITIONING));
		int reflexLevel = MartialSkills.getLevel(player, MartialSkills.Skill.DODGE_REFLEX);
		int iframe = playerDodgeIframeTicks(reflexLevel, baseIframe);
		// Dodge_Distance branch (NOT Reflex) controls travel distance.
		double baseDistance = AddonGameRules.martialDodgeDistance(player);
		double distance = MartialSkills.effectiveDodgeDistance(player, baseDistance,
				baseDistance + ComboConstants.DODGE_DISTANCE_BONUS_PER_LEVEL * MartialSkills.MAX_LEVEL);
		return new DodgeConfig(true, AddonGameRules.martialDodgeComboCost(player), cooldown, iframe, distance,
				AddonGameRules.nonNegativeInt(player, AddonGameRules.MARTIAL_DODGE_PING_MARGIN_TICKS,
						ComboConstants.DODGE_PING_MARGIN_TICKS));
	}

	static int playerDodgeIframeTicks(int reflexLevel, int configuredMaxIframeTicks) {
		int level = Math.max(0, Math.min(MartialSkills.MAX_LEVEL, reflexLevel));
		int maxIframe = Math.max(0, configuredMaxIframeTicks);
		if (level <= 0 || maxIframe <= 0) {
			return 0;
		}
		return Math.max(1, (int) Math.ceil(maxIframe * (level / (double) MartialSkills.MAX_LEVEL)));
	}

	private static Vec3 dodgeVelocity(DodgeDirection dir, float yawDegrees, double magnitude) {
		double yaw = Math.toRadians(yawDegrees);
		double fx = -Math.sin(yaw);
		double fz = Math.cos(yaw);
		double rx = -Math.cos(yaw);
		double rz = -Math.sin(yaw);

		double f;
		double r;
		switch (dir) {
			case FORWARD: f = 1.0; r = 0.0; break;
			case BACKWARD: f = -1.0; r = 0.0; break;
			case LEFT: f = 0.0; r = -1.0; break;
			case RIGHT: f = 0.0; r = 1.0; break;
			case FORWARD_LEFT: f = 1.0; r = -1.0; break;
			case FORWARD_RIGHT: f = 1.0; r = 1.0; break;
			case BACK_LEFT: f = -1.0; r = -1.0; break;
			case BACK_RIGHT: f = -1.0; r = 1.0; break;
			default: f = -1.0; r = 0.0; break;
		}
		double vx = fx * f + rx * r;
		double vz = fz * f + rz * r;
		double len = Math.sqrt(vx * vx + vz * vz);
		if (len < 1.0E-6) {
			return Vec3.ZERO;
		}
		double scale = magnitude / len;
		return new Vec3(vx * scale, 0.0, vz * scale);
	}

	private static void emitDodgeFeedback(ServerPlayer player) {
		if (!(player.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		BlockPos pos = player.blockPosition();
		serverLevel.playSound(null, pos, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7F, 1.4F);
		serverLevel.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(),
				8, 0.18, 0.05, 0.18, 0.02);
		ModNetworking.sendDodgeFeedback(player, false);
	}

	private static void playDodgeAnimation(ServerPlayer player, DodgeDirection direction) {
		if (player == null || player.level().isClientSide()) {
			return;
		}
		String animation = switch (direction) {
			case FORWARD, FORWARD_LEFT, FORWARD_RIGHT -> ANIM_DODGE_F;
			case BACKWARD, BACK_LEFT, BACK_RIGHT -> ANIM_DODGE_B;
			case LEFT -> ANIM_DODGE_L;
			case RIGHT -> ANIM_DODGE_R;
		};
		int fallbackClearTicks = (direction == DodgeDirection.LEFT || direction == DodgeDirection.RIGHT)
				? DODGE_SIDE_ANIMATION_TICKS
				: DODGE_ANIMATION_TICKS;
		int clearTicks = AnimationTiming.stopDelayTicks(animation, fallbackClearTicks);
		ComboHandler.stopNamedEntityAnimation(player.level(), player);
		ComboHandler.playNamedEntityAnimation(player.level(), player, animation);
		player.getPersistentData().putLong(ComboConstants.KEY_ANIMATION_CLEAR_TICK,
				player.level().getGameTime() + clearTicks);
	}
}
