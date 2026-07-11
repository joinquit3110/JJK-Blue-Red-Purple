package net.mcreator.jujutsucraft.addon.piercingblood;

import java.util.ArrayList;
import java.util.List;

import net.mcreator.jujutsucraft.addon.combat.ComboConstants;
import net.mcreator.jujutsucraft.addon.combat.NpcMartialProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Per-caster reworked Piercing Blood state, backed by the caster's
 * {@link Entity#getPersistentData()} {@link CompoundTag}.
 *
 * <p>All keys use the {@code jjkbrp_} namespace so they never collide with the
 * base skill's {@code cnt*}/{@code PRESS_Z} counters, and every key is removed by
 * {@link #end(ServerLevel, Entity)} so no reworked state persists past a cast
 * (Requirements 4.2, 8.2). The activation latch ({@code jjkbrp_pb_active}) plus
 * the latched variant ({@code jjkbrp_pb_variant}) guarantee a single activation
 * keeps its variant across every tick it is sustained (Requirement 1.3) and lets
 * the start clap fire exactly once per activation (Requirement 3.2, Property 1).
 *
 * <p>A {@link PiercingBloodState} is a thin, per-tick view over the persistent
 * data: construct it with {@link #of(Entity)} at the top of a controller tick,
 * mutate it during the tick, and discard it. The single non-persisted field is
 * the transient {@link #endRequested} flag that {@link #markEnd()} sets and
 * {@link #shouldEnd()} reads within the same tick.
 */
public final class PiercingBloodState {

    // --- Persistent-data keys (jjkbrp_-prefixed; see design "Persistent-data state" table) ---
    /** Activation latch. */
    public static final String ACTIVE_KEY = "jjkbrp_pb_active";
    /** Latched variant ordinal (0 = NORMAL, 1 = CROUCH). */
    public static final String VARIANT_KEY = "jjkbrp_pb_variant";
    /** Elapsed cast ticks (Normal variant). */
    public static final String DURATION_KEY = "jjkbrp_pb_duration";
    /** Accumulated charge ticks (Crouch variant). */
    public static final String CHARGE_KEY = "jjkbrp_pb_charge";
    /** Current Beam_Head position, stored as a 3-element double list. */
    public static final String HEAD_KEY = "jjkbrp_pb_head";
    /** Rolling control-point ring, stored as a flattened list of (x,y,z) triples. */
    public static final String CURVE_KEY = "jjkbrp_pb_curve";
    /** Start-clap-once guard. */
    public static final String CLAP_PLAYED_KEY = "jjkbrp_pb_clap_played";
    /** FOV packet-sent guard. */
    public static final String FOV_SENT_KEY = "jjkbrp_pb_fov_sent";
    /** Release-detection stamp; shared with {@link SkillInput#LAST_SEEN_KEY}. */
    public static final String LAST_SEEN_KEY = SkillInput.LAST_SEEN_KEY;
    /** Crouch firing-phase flag: true once the charge is released and the beam projectile is flying. */
    public static final String FIRING_KEY = "jjkbrp_pb_firing";
    /** Crouch fire target (Explosion_Center), stored as a 3-element double list. */
    public static final String IMPACT_KEY = "jjkbrp_pb_impact";
    /** Crouch fire beam head position (travels from the hands toward the impact), 3-element list. */
    public static final String FIRE_HEAD_KEY = "jjkbrp_pb_fire_head";
    /** Charge-derived shard count captured at release, spawned when the beam detonates. */
    public static final String FIRE_SHARDS_KEY = "jjkbrp_pb_fire_shards";
    /** Charge-derived operating radius captured at release, applied when the beam detonates. */
    public static final String FIRE_RADIUS_KEY = "jjkbrp_pb_fire_radius";
    /** Charged power counter captured at release for the homing burst. */
    public static final String FIRE_CNT6_KEY = "jjkbrp_pb_fire_cnt6";
    /** Release-time direction for the post-impact homing burst. */
    public static final String FIRE_DIRECTION_KEY = "jjkbrp_pb_fire_direction";
    /** Remaining post-impact homing burst ticks. */
    public static final String BURST_REMAINING_KEY = "jjkbrp_pb_burst_remaining";
    /** Number of Convergence blood focus nodes consumed by this activation. */
    public static final String CONVERGENCE_FOCUS_KEY = "jjkbrp_pb_convergence_focus";
    /** Normal variant flag: true once charge has completed and the beam is actively firing. */
    public static final String NORMAL_FIRING_KEY = "jjkbrp_pb_normal_firing";
    /** One-shot guard for the base-style full-charge burst cue. */
    public static final String FULL_CHARGE_FX_KEY = "jjkbrp_pb_full_charge_fx";
    /** Short-lived marker written by Divergent Fist so the next normal Piercing Blood fires instantly. */
    public static final String DIVERGENT_INSTANT_UNTIL_KEY = "jjkbrp_pb_divergent_instant_until";

    /**
     * Maximum number of control points retained in the rolling ring. The ring is
     * capped so the persistent-data blob cannot grow without bound across a long
     * sustained cast (design: "The control-point ring is capped in length so it
     * cannot grow without bound.").
     */
    public static final int MAX_CONTROL_POINTS = 16;

    /** The reworked Piercing Blood variants, keyed by their persisted ordinal. */
    public enum Variant {
        NORMAL(0),
        CROUCH(1);

        private final int id;

        Variant(int id) {
            this.id = id;
        }

        /** The stable persisted id for this variant. */
        public int id() {
            return id;
        }

        /** Resolves a persisted id back to a variant, defaulting to {@link #NORMAL}. */
        public static Variant fromId(int id) {
            return id == CROUCH.id ? CROUCH : NORMAL;
        }
    }

    private final CompoundTag data;

    /** Transient (non-persisted) end request set during the current tick. */
    private boolean endRequested;

    private PiercingBloodState(CompoundTag data) {
        this.data = data;
    }

    /**
     * Creates a state view over the given caster's persistent data.
     *
     * @param caster the entity executing the skill (must not be null)
     * @return a live view over {@code caster.getPersistentData()}
     */
    public static PiercingBloodState of(Entity caster) {
        return new PiercingBloodState(caster.getPersistentData());
    }

    // --- Activation latch ---

    /**
     * Begins a fresh activation with the given latched variant, resetting all
     * per-cast counters and guards. Sets the activation latch so subsequent ticks
     * observe {@link #isActive()} as {@code true} and never re-select the variant
     * (Requirements 1.3, 3.2).
     *
     * @param variant the variant to latch for this activation
     */
    public void begin(Variant variant) {
        data.putBoolean(ACTIVE_KEY, true);
        data.putInt(VARIANT_KEY, (variant == null ? Variant.NORMAL : variant).id());
        data.putInt(DURATION_KEY, 0);
        data.putInt(CHARGE_KEY, 0);
        data.putBoolean(CLAP_PLAYED_KEY, false);
        data.putBoolean(FOV_SENT_KEY, false);
        data.remove(HEAD_KEY);
        data.remove(CURVE_KEY);
        data.remove(FIRING_KEY);
        data.remove(IMPACT_KEY);
        data.remove(FIRE_HEAD_KEY);
        data.remove(FIRE_SHARDS_KEY);
        data.remove(FIRE_RADIUS_KEY);
        data.remove(FIRE_CNT6_KEY);
        data.remove(FIRE_DIRECTION_KEY);
        data.remove(BURST_REMAINING_KEY);
        data.remove(CONVERGENCE_FOCUS_KEY);
        data.remove(NORMAL_FIRING_KEY);
        data.remove(FULL_CHARGE_FX_KEY);
        NpcMartialProfile.clearCommittedSkillHit(data);
        endRequested = false;
    }

    /** @return whether an activation is currently latched active. */
    public boolean isActive() {
        return data.getBoolean(ACTIVE_KEY);
    }

    /** @return the latched variant for the current activation (defaults to NORMAL). */
    public Variant variant() {
        return Variant.fromId(data.getInt(VARIANT_KEY));
    }

    // --- Start-clap-once guard ---

    /** @return whether the start clap has already been played this activation. */
    public boolean clapPlayed() {
        return data.getBoolean(CLAP_PLAYED_KEY);
    }

    /** Marks the start clap as played for this activation. */
    public void markClapPlayed() {
        data.putBoolean(CLAP_PLAYED_KEY, true);
    }

    // --- Duration (Normal variant) ---

    /** @return the elapsed cast ticks. */
    public int duration() {
        return data.getInt(DURATION_KEY);
    }

    /** Sets the elapsed cast ticks (clamped to be non-negative). */
    public void setDuration(int duration) {
        data.putInt(DURATION_KEY, Math.max(0, duration));
    }

    /**
     * Increments and returns the elapsed cast ticks.
     *
     * @return the elapsed cast ticks after incrementing
     */
    public int incrementDuration() {
        int next = duration() + 1;
        data.putInt(DURATION_KEY, next);
        return next;
    }

    // --- Charge (Crouch variant) ---

    /** @return the accumulated charge ticks. */
    public int charge() {
        return data.getInt(CHARGE_KEY);
    }

    /** Sets the accumulated charge ticks (clamped to be non-negative). */
    public void setCharge(int charge) {
        data.putInt(CHARGE_KEY, Math.max(0, charge));
    }

    /** @return consumed Convergence focus count for this activation. */
    public int convergenceFocus() {
        return Math.max(0, data.getInt(CONVERGENCE_FOCUS_KEY));
    }

    /** Stores consumed Convergence focus count for this activation. */
    public void setConvergenceFocus(int count) {
        data.putInt(CONVERGENCE_FOCUS_KEY, Math.max(0, count));
    }

    // --- Normal firing phase ---

    /** @return whether the normal beam has completed charge and is actively firing. */
    public boolean isNormalFiring() {
        return data.getBoolean(NORMAL_FIRING_KEY);
    }

    /** Enters the normal beam firing phase and resets firing-only beam state. */
    public void beginNormalFiring() {
        data.putBoolean(NORMAL_FIRING_KEY, true);
        data.putInt(DURATION_KEY, 0);
        data.remove(HEAD_KEY);
        data.remove(CURVE_KEY);
    }

    /** @return whether the full-charge cue has already played for this activation. */
    public boolean fullChargeFxPlayed() {
        return data.getBoolean(FULL_CHARGE_FX_KEY);
    }

    /** Marks the full-charge cue as already played for this activation. */
    public void markFullChargeFxPlayed() {
        data.putBoolean(FULL_CHARGE_FX_KEY, true);
    }

    /**
     * Records a short Divergent Fist window that lets the next normal Piercing Blood skip charge.
     *
     * @param caster entity receiving the marker
     * @param ticks  marker lifetime in ticks
     */
    public static void markDivergentInstantCharge(Entity caster, int ticks) {
        if (caster == null || caster.level() == null || caster.level().isClientSide()) {
            return;
        }
        caster.getPersistentData().putLong(DIVERGENT_INSTANT_UNTIL_KEY,
                caster.level().getGameTime() + Math.max(1, ticks));
    }

    /**
     * Consumes and returns whether a live Divergent instant-charge marker was present.
     *
     * @param caster entity beginning normal Piercing Blood charge
     * @return true if normal Piercing Blood should fire immediately
     */
    public static boolean consumeDivergentInstantCharge(Entity caster) {
        if (caster == null || caster.level() == null) {
            return false;
        }
        CompoundTag nbt = caster.getPersistentData();
        long until = nbt.getLong(DIVERGENT_INSTANT_UNTIL_KEY);
        boolean active = until >= caster.level().getGameTime();
        nbt.remove(DIVERGENT_INSTANT_UNTIL_KEY);
        return active;
    }

    // --- FOV-sent guard ---

    /** @return whether the FOV zoom packet has already been sent this activation. */
    public boolean fovSent() {
        return data.getBoolean(FOV_SENT_KEY);
    }

    /** Records whether the FOV zoom packet has been sent this activation. */
    public void setFovSent(boolean sent) {
        data.putBoolean(FOV_SENT_KEY, sent);
    }

    // --- Beam head ---

    /**
     * Returns the current Beam_Head position, or {@code null} when none has been
     * recorded yet (a fresh activation before the first head advance).
     *
     * @return the head position, or {@code null} if unset
     */
    public Vec3 headPoint() {
        if (!data.contains(HEAD_KEY, Tag.TAG_LIST)) {
            return null;
        }
        ListTag list = data.getList(HEAD_KEY, Tag.TAG_DOUBLE);
        if (list.size() < 3) {
            return null;
        }
        return new Vec3(list.getDouble(0), list.getDouble(1), list.getDouble(2));
    }

    /**
     * Stores the current Beam_Head position as a 3-element double list. A null or
     * non-finite value is ignored so no NaN can leak into persistent data.
     *
     * @param head the head position to store
     */
    public void setHeadPoint(Vec3 head) {
        if (head == null || !isFinite(head)) {
            return;
        }
        ListTag list = new ListTag();
        list.add(DoubleTag.valueOf(head.x));
        list.add(DoubleTag.valueOf(head.y));
        list.add(DoubleTag.valueOf(head.z));
        data.put(HEAD_KEY, list);
    }

    // --- Control-point ring ---

    /**
     * Returns the current control-point ring in oldest-to-newest order.
     *
     * @return a mutable copy of the control points (never null; may be empty)
     */
    public List<Vec3> controlPoints() {
        List<Vec3> points = new ArrayList<>();
        if (!data.contains(CURVE_KEY, Tag.TAG_LIST)) {
            return points;
        }
        ListTag list = data.getList(CURVE_KEY, Tag.TAG_DOUBLE);
        int triples = list.size() / 3;
        for (int i = 0; i < triples; i++) {
            int base = i * 3;
            points.add(new Vec3(list.getDouble(base), list.getDouble(base + 1), list.getDouble(base + 2)));
        }
        return points;
    }

    /**
     * Appends a control point to the rolling ring, dropping the oldest point(s)
     * once {@link #MAX_CONTROL_POINTS} is exceeded so the ring stays bounded. A
     * null or non-finite point is ignored.
     *
     * @param point the control point to append
     */
    public void pushControlPoint(Vec3 point) {
        if (point == null || !isFinite(point)) {
            return;
        }
        List<Vec3> points = controlPoints();
        points.add(point);
        while (points.size() > MAX_CONTROL_POINTS) {
            points.remove(0);
        }
        ListTag list = new ListTag();
        for (Vec3 p : points) {
            list.add(DoubleTag.valueOf(p.x));
            list.add(DoubleTag.valueOf(p.y));
            list.add(DoubleTag.valueOf(p.z));
        }
        data.put(CURVE_KEY, list);
    }

    // --- Crouch firing phase (beam projectile flying from hands to the impact point) ---

    /** @return whether the crouch fire beam is currently flying toward its impact point. */
    public boolean isFiring() {
        return data.getBoolean(FIRING_KEY);
    }

    /**
     * Begins the crouch firing phase: captures the resolved impact point, the charge-derived shard
     * count and operating radius, and seeds the beam head at {@code startHead}. The beam then flies
     * from the hands toward the impact over subsequent ticks before detonating.
     *
     * @param startHead the beam-head origin (caster hand midpoint)
     * @param impact    the resolved impact point (Explosion_Center)
     * @param shards    the charge-derived shard count to spawn on detonation
     * @param radius    the charge-derived operating radius applied on detonation
     */
    public void beginFiring(Vec3 startHead, Vec3 impact, int shards, double radius) {
        beginFiring(startHead, impact, shards, radius, 0.0D, null);
    }

    /**
     * Begins the crouch firing phase and captures the power/direction used by the post-impact
     * homing burst.
     */
    public void beginFiring(Vec3 startHead, Vec3 impact, int shards, double radius, double cnt6, Vec3 direction) {
        data.putBoolean(FIRING_KEY, true);
        data.putInt(BURST_REMAINING_KEY, 0);
        data.putInt(FIRE_SHARDS_KEY, Math.max(0, shards));
        data.putDouble(FIRE_RADIUS_KEY, Math.max(0.0, radius));
        data.putDouble(FIRE_CNT6_KEY, Math.max(0.0D, cnt6));
        if (impact != null && isFinite(impact)) {
            data.put(IMPACT_KEY, vecToList(impact));
        }
        if (startHead != null && isFinite(startHead)) {
            data.put(FIRE_HEAD_KEY, vecToList(startHead));
        }
        if (direction != null && isFinite(direction) && direction.lengthSqr() > 1.0E-8D) {
            data.put(FIRE_DIRECTION_KEY, vecToList(direction.normalize()));
        }
    }

    /** @return the captured crouch impact point, or {@code null} if unset. */
    public Vec3 fireImpact() {
        return listToVec(IMPACT_KEY);
    }

    /** Updates the crouch impact point, used when the moving fire beam detonates early. */
    public void setFireImpact(Vec3 impact) {
        if (impact != null && isFinite(impact)) {
            data.put(IMPACT_KEY, vecToList(impact));
        }
    }

    /** @return the current crouch fire beam head, or {@code null} if unset. */
    public Vec3 fireHead() {
        return listToVec(FIRE_HEAD_KEY);
    }

    /** Updates the crouch fire beam head as it advances toward the impact. */
    public void setFireHead(Vec3 head) {
        if (head != null && isFinite(head)) {
            data.put(FIRE_HEAD_KEY, vecToList(head));
        }
    }

    /** @return the charge-derived shard count captured at release. */
    public int fireShards() {
        return data.getInt(FIRE_SHARDS_KEY);
    }

    /** @return the charge-derived operating radius captured at release. */
    public double fireRadius() {
        return data.getDouble(FIRE_RADIUS_KEY);
    }

    /** @return the charged power counter captured at release for the homing burst. */
    public double fireCnt6() {
        return data.getDouble(FIRE_CNT6_KEY);
    }

    /** @return the release-time firing direction, or {@code null} if unset. */
    public Vec3 fireDirection() {
        return listToVec(FIRE_DIRECTION_KEY);
    }

    /** Starts the post-impact burst stage and stops the travelling fire beam stage. */
    public void beginBurst(int ticks) {
        data.putBoolean(FIRING_KEY, false);
        data.putInt(BURST_REMAINING_KEY, Math.max(0, ticks));
    }

    /** @return whether the post-impact homing burst is still emitting projectiles. */
    public boolean isBursting() {
        return data.getInt(BURST_REMAINING_KEY) > 0;
    }

    /** @return remaining post-impact burst ticks. */
    public int burstRemaining() {
        return data.getInt(BURST_REMAINING_KEY);
    }

    /** Sets remaining post-impact burst ticks. */
    public void setBurstRemaining(int ticks) {
        data.putInt(BURST_REMAINING_KEY, Math.max(0, ticks));
    }

    private ListTag vecToList(Vec3 v) {
        ListTag list = new ListTag();
        list.add(DoubleTag.valueOf(v.x));
        list.add(DoubleTag.valueOf(v.y));
        list.add(DoubleTag.valueOf(v.z));
        return list;
    }

    private Vec3 listToVec(String key) {
        if (!data.contains(key, Tag.TAG_LIST)) {
            return null;
        }
        ListTag list = data.getList(key, Tag.TAG_DOUBLE);
        if (list.size() < 3) {
            return null;
        }
        return new Vec3(list.getDouble(0), list.getDouble(1), list.getDouble(2));
    }

    // --- End lifecycle ---

    /**
     * Requests that the current activation end this tick. This sets a transient
     * flag observed by {@link #shouldEnd()} within the same tick; it is not
     * persisted, so the controller must act on it before discarding this view.
     */
    public void markEnd() {
        endRequested = true;
    }

    /** @return whether {@link #markEnd()} has been called during this tick. */
    public boolean shouldEnd() {
        return endRequested;
    }

    /**
     * Ends the activation: removes every reworked persistent-data key (so no state
     * survives the cast, Requirements 4.2, 8.2) and requests that the client clear
     * the Normal-variant FOV zoom for player casters (Requirement 8.5). The
     * movement slowdown is intentionally left to expire naturally; ending simply
     * stops it being reapplied (Requirement 8.2).
     *
     * @param level  the server level the cast ran on (may be null)
     * @param caster the entity whose state is being cleared
     */
    public void end(ServerLevel level, Entity caster) {
        // Request FOV clear for player casters, easing the aiming zoom back to the
        // default on the client (Requirement 8.5). Guarded on ServerPlayer so the
        // world-mutating/network path only runs for real player casters.
        if (caster instanceof ServerPlayer) {
            net.mcreator.jujutsucraft.addon.PiercingBloodFovPacket.clearZoom((ServerPlayer) caster);
        }

        data.remove(ACTIVE_KEY);
        data.remove(VARIANT_KEY);
        data.remove(DURATION_KEY);
        data.remove(CHARGE_KEY);
        data.remove(HEAD_KEY);
        data.remove(CURVE_KEY);
        data.remove(CLAP_PLAYED_KEY);
        data.remove(FOV_SENT_KEY);
        data.remove(LAST_SEEN_KEY);
        data.remove(FIRING_KEY);
        data.remove(IMPACT_KEY);
        data.remove(FIRE_HEAD_KEY);
        data.remove(FIRE_SHARDS_KEY);
        data.remove(FIRE_RADIUS_KEY);
        data.remove(FIRE_CNT6_KEY);
        data.remove(FIRE_DIRECTION_KEY);
        data.remove(BURST_REMAINING_KEY);
        data.remove(CONVERGENCE_FOCUS_KEY);
        data.remove(NORMAL_FIRING_KEY);
        data.remove(FULL_CHARGE_FX_KEY);
        NpcMartialProfile.clearCommittedSkillHit(data);

        // Stop the base technique dispatcher from re-invoking the skill. The base
        // PiercingBloodProcedure normally clears the master "skill" flag when it finishes; because
        // our mixin cancels the base body, we must clear it here or CursedTechnique*Procedure would
        // keep calling the controller every tick and immediately restart a fresh activation
        // (infinite Normal beam / instant Crouch re-charge). Also drop the base per-cast counters
        // and the hold flag so the next activation starts clean.
        data.putDouble("skill", 0.0);
        data.putBoolean("PRESS_Z", false);
        data.putDouble("cnt1", 0.0);
        data.putDouble("cnt2", 0.0);
        data.putDouble("cnt3", 0.0);
        data.putDouble("cnt6", 0.0);

        endRequested = false;
    }

    private static boolean isFinite(Vec3 v) {
        return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
    }
}
