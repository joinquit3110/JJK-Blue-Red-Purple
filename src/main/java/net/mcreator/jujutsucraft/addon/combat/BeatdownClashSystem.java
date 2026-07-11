package net.mcreator.jujutsucraft.addon.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Server-only session lifecycle for Beatdown_Clash. Later tasks add mash handling,
 * NPC strategy, and outcome consequences on top of this active-session model.
 */
public final class BeatdownClashSystem {
    public static final int DEFAULT_CLASH_WINDOW_TICKS = 40;
    public static final int MIN_CLASH_WINDOW_TICKS = 20;
    public static final int MAX_CLASH_WINDOW_TICKS = 200;

    /** Lower bound of the randomized clash mash window: 5 seconds (100 ticks). */
    public static final int CLASH_WINDOW_MIN_TICKS = 100;
    /** Upper bound of the randomized clash mash window: 10 seconds (200 ticks). */
    public static final int CLASH_WINDOW_MAX_TICKS = 200;

    /**
     * Base percent chance that an NPC victim contests a beatdown with a clash, evaluated once per
     * beatdown chain when it is being beatdown by another entity (Req 5.7 - NPC participation is
     * AI-decided). Scaled up by the NPC's combat grade so stronger curses contest more often.
     */
    private static final int NPC_CONTEST_BASE_PERCENT = 30;
    /** Added contest percent per combat grade level (Strength amplifier, mirroring EntityAutoGuardProcedure). */
    private static final int NPC_CONTEST_PER_GRADE_PERCENT = 12;
    /** Hard cap on the real-NPC contest chance; dummies still contest deterministically for testing. */
    private static final int NPC_CONTEST_MAX_PERCENT = 95;

    /**
     * Per-tick probability (in percent) that a base-grade NPC taps the mash button once, sampled every
     * server tick from the NPC's own RNG ({@code npc.getRandom()}). Tuned to ~25% so a base-grade curse
     * mashes on roughly one tick in four - about 5 taps/second at 20 TPS - a competent but very beatable
     * masher comparable to a focused human player, rather than the old deterministic every-4-tick climb.
     */
    private static final int NPC_MASH_BASE_CHANCE_PERCENT = 25;
    /**
     * Added per-tick mash probability (in percent) for each combat grade level, so stronger curses tap a
     * little faster (e.g. grade 1 ~= 32%, grade 3 ~= 46%) without ever becoming deterministic.
     */
    private static final int NPC_MASH_CHANCE_PER_GRADE = 7;
    /**
     * Hard cap on the per-tick mash probability (in percent). Even the highest grades stay well below 100%
     * so the NPC never mashes every tick: the bar still ramps probabilistically, varies run-to-run, and a
     * determined player can always out-mash it (no guaranteed NPC win).
     */
    private static final int NPC_MASH_CHANCE_CAP_PERCENT = 55;

    private static final Map<UUID, BeatdownClashSession> SESSIONS = new HashMap<>();

    private BeatdownClashSystem() {
    }

    public enum ClashRoute {
        NPC_CONTEST,
        DODGE_ESCAPE_THRESHOLD
    }

    public enum ClashOutcome {
        ATTACKER_WIN,
        VICTIM_WIN
    }

    public record ParticipantKeys(String sessionKey) {
        public ParticipantKeys {
            if (sessionKey == null || sessionKey.isBlank()) {
                throw new IllegalArgumentException("sessionKey must be non-empty");
            }
        }
    }

    public record BeatdownClashSession(
            UUID id,
            UUID attackerId,
            UUID victimId,
            long startTick,
            long endTick,
            int attackerMash,
            int victimMash,
            boolean resolved,
            ClashRoute route,
            ParticipantKeys participantKeys
    ) {
        public BeatdownClashSession {
            if (id == null || attackerId == null || victimId == null) {
                throw new IllegalArgumentException("clash participants and id are required");
            }
            if (route == null) {
                throw new IllegalArgumentException("clash route is required");
            }
            if (participantKeys == null) {
                throw new IllegalArgumentException("participant keys are required");
            }
        }

        /** Backward-compatible constructor for tests/callers from the initial lifecycle slice. */
        public BeatdownClashSession(UUID id, UUID attackerId, UUID victimId, long startTick, long endTick,
                int attackerMash, int victimMash, ClashRoute route, boolean active, ParticipantKeys participantKeys) {
            this(id, attackerId, victimId, startTick, endTick, attackerMash, victimMash, !active, route,
                    participantKeys);
        }

        public boolean active() {
            return !resolved;
        }

        public boolean insideWindow(long tick) {
            return active() && tick >= startTick && tick < endTick;
        }

        public boolean isAttacker(UUID participantId) {
            return attackerId.equals(participantId);
        }

        public boolean isVictim(UUID participantId) {
            return victimId.equals(participantId);
        }

        public ClashOutcome outcome() {
            return attackerMash >= victimMash ? ClashOutcome.ATTACKER_WIN : ClashOutcome.VICTIM_WIN;
        }

        public BeatdownClashSession withMash(int newAttackerMash, int newVictimMash) {
            return new BeatdownClashSession(id, attackerId, victimId, startTick, endTick,
                    Math.max(0, newAttackerMash), Math.max(0, newVictimMash), resolved, route, participantKeys);
        }

        public BeatdownClashSession resolvedSession() {
            return new BeatdownClashSession(id, attackerId, victimId, startTick, endTick,
                    attackerMash, victimMash, true, route, participantKeys);
        }
    }

    public static int clampClashWindow(int ticks) {
        return Math.max(MIN_CLASH_WINDOW_TICKS, Math.min(MAX_CLASH_WINDOW_TICKS, ticks));
    }

    public static boolean validRoute(ClashRoute route) {
        return route == ClashRoute.NPC_CONTEST || route == ClashRoute.DODGE_ESCAPE_THRESHOLD;
    }

    public static boolean canStart(boolean clashEnabled, ClashRoute route, boolean attackerPresent, boolean victimPresent) {
        return clashEnabled && validRoute(route) && attackerPresent && victimPresent;
    }

    public static BeatdownClashSession newSession(UUID attackerId, UUID victimId, long startTick,
            int clashWindowTicks, ClashRoute route) {
        int window = clampClashWindow(clashWindowTicks);
        return new BeatdownClashSession(UUID.randomUUID(), attackerId, victimId, startTick, startTick + window,
                0, 0, false, route, new ParticipantKeys(ComboConstants.KEY_CLASH_SESSION_ID));
    }

    public static Optional<BeatdownClashSession> startSession(LivingEntity attacker, LivingEntity victim,
            long startTick, ClashRoute route) {
        if (attacker == null || victim == null) {
            return Optional.empty();
        }
        boolean enabled = AddonGameRules.enabled(victim, AddonGameRules.MARTIAL_BEATDOWN_CLASH_ENABLED);
        if (!canStart(enabled, route, attacker.isAlive(), victim.isAlive())) {
            return Optional.empty();
        }

        int window = AddonGameRules.martialClashWindowTicks(victim);
        BeatdownClashSession session = newSession(attacker.getUUID(), victim.getUUID(), startTick, window, route);
        SESSIONS.put(session.id(), session);
        markParticipant(attacker, session.id());
        markParticipant(victim, session.id());
        dispatchFeedback(attacker, victim, CombatFeelTypes.CombatFeedbackType.BEATDOWN_CLASH_START);
        return Optional.of(session);
    }

    public static Optional<BeatdownClashSession> startNpcBeatdownContest(LivingEntity attacker, LivingEntity victim,
            long startTick) {
        return startSession(attacker, victim, startTick, ClashRoute.NPC_CONTEST);
    }

    public static Optional<BeatdownClashSession> startDodgeEscapeThreshold(LivingEntity attacker, LivingEntity victim,
            long startTick) {
        return startSession(attacker, victim, startTick, ClashRoute.DODGE_ESCAPE_THRESHOLD);
    }

    /**
     * AI-driven clash entry for an NPC victim (Req 5.7). A player victim opens a clash through a
     * high-combo double-shift dodge-escape while beatdown-locked; an NPC has no such input, so this is the
     * server-side hook the beatdown loop calls each hit: it rolls once per beatdown chain whether the
     * NPC contests the beatdown, scaling the chance by the NPC's combat grade. On success it opens an
     * NPC-contest clash; {@link #tickNpcMash} then drives the NPC's mash for the rest of the window.
     *
     * @return {@code true} if a new clash session was opened (the current beatdown hit should be paused)
     */
    public static boolean maybeStartNpcVictimClash(LivingEntity attacker, LivingEntity victim, long tick) {
        if (attacker == null || victim == null || victim instanceof Player) {
            return false;
        }
        if (!victim.isAlive() || !attacker.isAlive()) {
            return false;
        }
        if (!AddonGameRules.enabled(victim, AddonGameRules.MARTIAL_BEATDOWN_CLASH_ENABLED)) {
            return false;
        }
        // Only the mod's combat characters that are allowed to defend themselves may contest. This mirrors
        // the base mod's EntityAutoGuardProcedure eligibility (jjkChara + not ranged-ammo + not no_guard),
        // so projectiles, ranged ammo, and entities explicitly tagged "no guard" (animals, props, shikigami
        // balls, structures, etc.) never enter a clash - only humanoid sorcerers/curses do.
        if (!isClashEligibleNpc(victim)) {
            return false;
        }
        // One contest attempt per beatdown chain (reset when a fresh beatdown begins on this victim).
        CompoundTag data = victim.getPersistentData();
        if (data.getBoolean(ComboConstants.KEY_NPC_CLASH_TRIED)) {
            return false;
        }
        if (activeSession(victim).isPresent()) {
            return false;
        }
        // Training dummies ALWAYS contest so the clash and its two-way exchange animation can be tested
        // deterministically via /martialtraining dummy, instead of depending on the per-grade RNG roll
        // (which only opened a clash ~30% of the time, so the player often never saw the NPC fight back).
        boolean trainingDummy = victim.getPersistentData().contains(MartialTrainingDummy.KEY_DUMMY_MODE);
        if (!trainingDummy) {
            int configuredChance = AddonGameRules.clampedInt(victim,
                    AddonGameRules.MARTIAL_NPC_BEATDOWN_CLASH_CHANCE_PERCENT, 35, 0, 100);
            int grade = combatGrade(victim);
            int gradeChance = NPC_CONTEST_BASE_PERCENT + grade * NPC_CONTEST_PER_GRADE_PERCENT;
            int chance = Math.min(NPC_CONTEST_MAX_PERCENT, Math.max(configuredChance, gradeChance));
            if (configuredChance <= 0 || victim.getRandom().nextInt(100) >= chance) {
                return false;
            }
        }
        boolean started = startNpcBeatdownContest(attacker, victim, tick).isPresent();
        if (started) {
            data.putBoolean(ComboConstants.KEY_NPC_CLASH_TRIED, true);
        }
        return started;
    }

    /**
     * Whether an NPC is allowed to enter a Beatdown_Clash, mirroring the base mod's
     * {@code EntityAutoGuardProcedure} eligibility: a {@code jjkChara} combat entity that is neither
     * ranged ammo ({@code forge:ranged_ammo}) nor explicitly excluded from guarding
     * ({@code jujutsucraft:no_guard}). This keeps clashes to humanoid sorcerers/curses and excludes
     * projectiles, props, animals and shikigami balls.
     */
    private static boolean isClashEligibleNpc(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        boolean jjkChara = entity.getPersistentData().getBoolean("jjkChara");
        boolean humanoidCombatant = entity instanceof software.bernie.geckolib.animatable.GeoEntity;
        boolean rangedAmmo = entity.getType()
                .is(TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("forge:ranged_ammo")));
        boolean noGuardTagged = entity.getType()
                .is(TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("jujutsucraft:no_guard")));
        return isClashEligibleNpc(jjkChara, humanoidCombatant, rangedAmmo, noGuardTagged);
    }

    /**
     * Pure, flag-level form of {@link #isClashEligibleNpc(LivingEntity)}, extracted so the eligibility gate
     * can be property-tested without bootstrapping Minecraft entities/tags. Mirrors the base mod's
     * {@code EntityAutoGuardProcedure} eligibility: a {@code jjkChara} humanoid combat character
     * (a {@code GeoEntity}) that is neither ranged ammo ({@code forge:ranged_ammo}) nor explicitly excluded
     * from guarding ({@code jujutsucraft:no_guard}).
     *
     * @param jjkChara           entity carries the {@code jjkChara} persistent flag (a mod combat character)
     * @param humanoidCombatant  entity is a {@code GeoEntity} (animated humanoid combat character)
     * @param rangedAmmo         entity type is in the {@code forge:ranged_ammo} tag (a projectile/ammo)
     * @param noGuardTagged      entity type is in the {@code jujutsucraft:no_guard} tag (excluded from guarding)
     */
    public static boolean isClashEligibleNpc(boolean jjkChara, boolean humanoidCombatant, boolean rangedAmmo,
            boolean noGuardTagged) {
        return jjkChara && humanoidCombatant && !rangedAmmo && !noGuardTagged;
    }

    /**
     * Combat grade of an entity, derived from the Strength (DAMAGE_BOOST) amplifier the base mod uses as
     * a power-level proxy (see {@code EntityAutoGuardProcedure}). Returns 0 when the effect is absent.
     */
    private static int combatGrade(LivingEntity entity) {
        if (entity == null) {
            return 0;
        }
        MobEffect strength = MobEffects.DAMAGE_BOOST;
        if (strength == null) {
            return 0;
        }
        var instance = entity.getEffect(strength);
        if (instance == null) {
            return 0;
        }
        return Math.max(0, instance.getAmplifier() + 1);
    }

    public static Optional<BeatdownClashSession> activeSession(UUID sessionId) {
        BeatdownClashSession session = SESSIONS.get(sessionId);
        return session != null && session.active() ? Optional.of(session) : Optional.empty();
    }

    public static Optional<BeatdownClashSession> activeSession(LivingEntity participant) {
        if (participant == null) {
            return Optional.empty();
        }
        String rawId = participant.getPersistentData().getString(ComboConstants.KEY_CLASH_SESSION_ID);
        if (rawId.isEmpty()) {
            return Optional.empty();
        }
        try {
            return activeSession(UUID.fromString(rawId));
        } catch (IllegalArgumentException ignored) {
            participant.getPersistentData().remove(ComboConstants.KEY_CLASH_SESSION_ID);
            return Optional.empty();
        }
    }

    public static boolean isDamagePaused(LivingEntity attacker, LivingEntity victim, long tick) {
        if (attacker == null || victim == null) {
            return false;
        }
        Optional<BeatdownClashSession> session = activeSession(victim);
        return session.isPresent()
                && session.get().attackerId().equals(attacker.getUUID())
                && session.get().victimId().equals(victim.getUUID())
                && tick < session.get().endTick();
    }

    public static ClashOutcome resolveOutcome(int attackerMash, int victimMash) {
        return attackerMash >= victimMash ? ClashOutcome.ATTACKER_WIN : ClashOutcome.VICTIM_WIN;
    }

    public static Optional<BeatdownClashSession> resolveIfReady(LivingEntity attacker, LivingEntity victim, long tick) {
        if (attacker == null || victim == null) {
            return Optional.empty();
        }
        Optional<BeatdownClashSession> active = activeSession(victim);
        if (active.isEmpty() || tick < active.get().endTick()) {
            return Optional.empty();
        }
        BeatdownClashSession resolved = active.get().resolvedSession();
        SESSIONS.remove(resolved.id());
        clearParticipant(attacker);
        clearParticipant(victim);
        finalizeResolution(resolved, attacker, victim);
        return Optional.of(resolved);
    }

    /**
     * Shared terminal resolution for a clash whose window has ended: grants the winner advantage
     * (Req 5.4 / 5.5) and emits the distinct win feedback (Req 5.6). Both the attacker-driven
     * ({@link #resolveIfReady}) and idle/NPC-driven ({@link #resolveIfWindowEnded}) paths funnel
     * through here so the outcome consequences are identical regardless of how the window closed.
     */
    private static void finalizeResolution(BeatdownClashSession resolved, LivingEntity attacker, LivingEntity victim) {
        boolean attackerWon = resolved.outcome() == ClashOutcome.ATTACKER_WIN;
        boolean tie = resolved.attackerMash() == resolved.victimMash();
        if (!tie) {
            // Defensive Combat_XP for the clash winner (Req 5.10), with the loser as the anti-farm source.
            grantClashWinXp(attackerWon ? attacker : victim, attackerWon ? victim : attacker);
            // Win feedback (SFX/particles + win FX burst). The finishing body animation is the knockback punch below.
            CombatFeelTypes.CombatFeedbackType type = attackerWon
                    ? CombatFeelTypes.CombatFeedbackType.BEATDOWN_CLASH_ATTACKER_WIN
                    : CombatFeelTypes.CombatFeedbackType.BEATDOWN_CLASH_VICTIM_WIN;
            dispatchFeedback(attacker, victim, type);
        }

        // Clear beatdown/target-lock state before the finisher is played. resetComboPreservingHits()
        // stops the active animation layer, so doing this after the finisher would cut off coolheavy.
        endClashBeatdown(attacker, victim);

        // Knockback finish: the loser is punched away and takes damage; a tie uses the dedicated draw
        // finisher so both fighters are launched without the old grab-knockback punch animation.
        if (tie) {
            ComboHandler.applyClashDrawKnockback(attacker, victim);
        } else if (attackerWon) {
            ComboHandler.applyClashKnockbackPunch(attacker, victim);
        } else {
            ComboHandler.applyClashKnockbackPunch(victim, attacker);
        }
    }

    /**
     * Ends the beatdown for both clash participants after the knockback finish: the victim's Target_Lock
     * flags are cleared and Reflex-trained victims get a brief escape/i-frame window, and the attacker's
     * active beatdown state is cleared without wiping Combo_Counter.
     */
    private static void endClashBeatdown(LivingEntity attacker, LivingEntity victim) {
        if (victim != null) {
            ComboHandler.forceReleaseBeatdownVictim(victim);
            int iframeTicks = postClashIframeTicks(victim);
            if (iframeTicks > 0) {
                victim.getPersistentData().putLong(ComboConstants.KEY_DODGE_IFRAME_UNTIL,
                        Math.max(victim.getPersistentData().getLong(ComboConstants.KEY_DODGE_IFRAME_UNTIL),
                                victim.tickCount + iframeTicks));
                victim.invulnerableTime = Math.max(victim.invulnerableTime, iframeTicks);
            }
        }
        if (attacker != null) {
            ComboHandler.resetComboPreservingHits(attacker);
        }
        ComboHandler.restorePostClashHostility(attacker, victim);
    }

    private static int postClashIframeTicks(LivingEntity entity) {
        return postClashIframeTicksForLevel(MartialSkills.getLevel(entity, MartialSkills.Skill.DODGE_REFLEX));
    }

    static int postClashIframeTicksForLevel(int reflexLevel) {
        if (reflexLevel <= 0) {
            return 0;
        }
        return Math.min(10, 2 + reflexLevel * 2);
    }

    /**
     * Grants defensive Combat_XP to the winner of a resolved Beatdown_Clash (Req 5.10), with the loser as
     * the anti-farm source. Gated behind {@link AddonGameRules#MARTIAL_DEFENSE_XP_ENABLED}; the pure
     * {@link XpBalance#isValidDefense(boolean, boolean)} predicate filters out a missing or self opponent so
     * no XP is granted for an invalid clash. The clash is born from a defensive parry / dodge-escape, so the
     * reward reuses the {@link XpBalance.Action#PARRY} defensive value (Req 2.1 mechanism).
     */
    private static void grantClashWinXp(LivingEntity winner, LivingEntity loser) {
        if (winner == null || loser == null) {
            return;
        }
        if (!AddonGameRules.enabled(winner.level(), AddonGameRules.MARTIAL_DEFENSE_XP_ENABLED)) {
            return;
        }
        boolean hasLivingAttacker = true; // loser is a LivingEntity by construction
        boolean attackerIsSelf = winner == loser;
        if (!XpBalance.isValidDefense(hasLivingAttacker, attackerIsSelf)) {
            return;
        }
        CombatTrainingHandler.grantXp(winner, XpBalance.Action.PARRY, loser.getStringUUID());
    }

    public static boolean recordMash(LivingEntity participant, long tick) {
        if (participant == null) {
            return false;
        }
        Optional<BeatdownClashSession> active = activeSession(participant);
        if (active.isEmpty() || !active.get().insideWindow(tick)) {
            return false;
        }

        BeatdownClashSession session = active.get();
        UUID participantId = participant.getUUID();
        // Each mash counts for more when the participant has trained Beatdown: every level adds +1 mash
        // power per press, so a higher Beatdown level wins clashes more easily (Beatdown upgrade also
        // strengthens Beatdown_Clash). NPCs (no skill data) gain the base 1.
        int gain = 1 + Math.max(0, MartialSkills.getLevel(participant, MartialSkills.Skill.BEATDOWN));
        BeatdownClashSession updated;
        if (session.isAttacker(participantId)) {
            updated = session.withMash(session.attackerMash() + gain, session.victimMash());
        } else if (session.isVictim(participantId)) {
            updated = session.withMash(session.attackerMash(), session.victimMash() + gain);
        } else {
            return false;
        }
        SESSIONS.put(updated.id(), updated);
        return true;
    }

    public static void tickNpcMash(ServerLevel level, long tick) {
        if (level == null) {
            return;
        }
        List<BeatdownClashSession> snapshot = new ArrayList<>(SESSIONS.values());
        for (BeatdownClashSession session : snapshot) {
            Entity attacker = level.getEntity(session.attackerId());
            Entity victim = level.getEntity(session.victimId());
            if (!session.insideWindow(tick)) {
                resolveIfWindowEnded(session.id(), level, tick);
                clearClashHud(attacker, victim);
                continue;
            }
            // Per-tick probabilistic sampling: every server tick each non-player participant gets a single
            // chance to mash once (see recordNpcMash), so the bar ramps smoothly and variably like a human
            // tapping a button rather than climbing on a fixed cadence.
            if (attacker instanceof LivingEntity livingAttacker && !(livingAttacker instanceof Player)) {
                recordNpcMash(livingAttacker, tick);
            }
            if (victim instanceof LivingEntity livingVictim && !(livingVictim instanceof Player)) {
                recordNpcMash(livingVictim, tick);
            }
            // Freeze BOTH fighters in place for the whole clash: the attacker must not be able to walk
            // around during the struggle (the clash is a stationary mash duel, like a beam clash).
            ComboHandler.lockClashParticipants(
                    attacker instanceof LivingEntity la ? la : null,
                    victim instanceof LivingEntity lv ? lv : null);
            // Re-play the clash exchange on both participants so neither fighter freezes and the clash reads
            // as a two-way trade of blows for the whole 100-200 tick window. Weapon holders keep the same
            // sword beatdown pool used by the normal beatdown chain; empty-hand fighters use the punch pool.
            long elapsed = tick - session.startTick();
            LivingEntity livingAttacker = attacker instanceof LivingEntity la ? la : null;
            LivingEntity livingVictim = (victim instanceof LivingEntity lv && victim != attacker) ? lv : null;
            boolean replayed = false;
            if (livingAttacker != null) {
                replayed |= playClashExchangeAnimation(livingAttacker, tick);
            }
            if (livingVictim != null) {
                replayed |= playClashExchangeAnimation(livingVictim, tick);
            }
            if (replayed) {
                // Powerful beatdown-style impact between the two fighters on every exchange.
                ComboHandler.spawnClashExchangeFx(livingAttacker, livingVictim, tick);
            }
            // Re-fetch the (possibly mash-updated) session before pushing the HUD snapshot each tick.
            BeatdownClashSession current = SESSIONS.get(session.id());
            if (current != null) {
                sendClashHud(current, attacker, victim, tick);
            }
        }
    }

    /** Pushes the live mash tug-of-war to each human participant (self vs opponent perspective). */
    private static void sendClashHud(BeatdownClashSession session, Entity attacker, Entity victim, long tick) {
        int remaining = (int) Math.max(0L, session.endTick() - tick);
        int window = (int) Math.max(1L, session.endTick() - session.startTick());
        if (attacker instanceof ServerPlayer attackerPlayer) {
            ModNetworking.sendClashHud(attackerPlayer, session.attackerMash(), session.victimMash(), remaining, window);
        }
        if (victim instanceof ServerPlayer victimPlayer) {
            ModNetworking.sendClashHud(victimPlayer, session.victimMash(), session.attackerMash(), remaining, window);
        }
    }

    /** Hides the clash bar on any human participant after the clash window resolves. */
    private static void clearClashHud(Entity attacker, Entity victim) {
        if (attacker instanceof ServerPlayer attackerPlayer) {
            ModNetworking.clearClashHud(attackerPlayer);
        }
        if (victim instanceof ServerPlayer victimPlayer) {
            ModNetworking.clearClashHud(victimPlayer);
        }
    }

    /**
     * Gives an NPC participant a single probabilistic chance to mash once this tick, modelling a human
     * tapping a button at a variable rate rather than the old deterministic grade-scaled climb. Sampled
     * every server tick from the NPC's own RNG: the per-tick mash chance starts at
     * {@link #NPC_MASH_BASE_CHANCE_PERCENT} and rises by {@link #NPC_MASH_CHANCE_PER_GRADE} per combat
     * grade level, capped at {@link #NPC_MASH_CHANCE_CAP_PERCENT}. At most one mash is added per tick so
     * the bar ramps smoothly and the total over a 100-200 tick window is believable, varies run-to-run,
     * and never reaches the top deterministically (the NPC stays beatable by a mashing player).
     */
    private static void recordNpcMash(LivingEntity npc, long tick) {
        if (npc == null) {
            return;
        }
        int chance = Math.min(NPC_MASH_CHANCE_CAP_PERCENT,
                NPC_MASH_BASE_CHANCE_PERCENT + combatGrade(npc) * NPC_MASH_CHANCE_PER_GRADE);
        if (npc.getRandom().nextInt(100) < chance) {
            recordMash(npc, tick);
        }
    }

    public static void cancelForMissingParticipants(LivingEntity attacker, LivingEntity victim) {
        if (attacker == null && victim == null) {
            return;
        }
        Optional<BeatdownClashSession> session = attacker != null ? activeSession(attacker) : activeSession(victim);
        session.ifPresent(active -> cancel(active.id(), attacker, victim));
    }

    public static boolean cancel(UUID sessionId, LivingEntity attacker, LivingEntity victim) {
        BeatdownClashSession removed = SESSIONS.remove(sessionId);
        if (attacker != null) {
            clearParticipant(attacker);
        }
        if (victim != null) {
            clearParticipant(victim);
            ComboHandler.clearBeatdownLock(victim);
        }
        if (removed != null) {
            ComboHandler.restorePostClashHostility(attacker, victim);
            dispatchFeedback(attacker, victim, CombatFeelTypes.CombatFeedbackType.BEATDOWN_CLASH_CANCEL);
        }
        return removed != null;
    }

    /**
     * Terminal cleanup cancels the clash without resolving mash totals or applying either winner advantage.
     */
    public static boolean cancelForTerminal(LivingEntity participant) {
        Optional<BeatdownClashSession> session = activeSession(participant);
        if (session.isEmpty()) {
            clearParticipant(participant);
            return false;
        }

        BeatdownClashSession removed = SESSIONS.remove(session.get().id());
        clearParticipant(participant);
        if (participant.level() instanceof ServerLevel serverLevel) {
            LivingEntity attacker = clearParticipantIfPresent(serverLevel, session.get().attackerId());
            LivingEntity victim = clearParticipantIfPresent(serverLevel, session.get().victimId());
            if (removed != null) {
                dispatchFeedback(attacker, victim, CombatFeelTypes.CombatFeedbackType.BEATDOWN_CLASH_CANCEL);
            }
        }
        return removed != null;
    }

    public static Optional<BeatdownClashSession> resolveIfWindowEnded(UUID sessionId, ServerLevel level, long tick) {
        BeatdownClashSession session = SESSIONS.get(sessionId);
        if (session == null || !session.active() || tick < session.endTick()) {
            return Optional.empty();
        }
        BeatdownClashSession resolved = session.resolvedSession();
        SESSIONS.remove(sessionId);
        LivingEntity attacker = level == null ? null : clearParticipantIfPresent(level, session.attackerId());
        LivingEntity victim = level == null ? null : clearParticipantIfPresent(level, session.victimId());
        finalizeResolution(resolved, attacker, victim);
        return Optional.of(resolved);
    }

    private static LivingEntity clearParticipantIfPresent(ServerLevel serverLevel, UUID entityId) {
        Entity entity = serverLevel.getEntity(entityId);
        if (entity instanceof LivingEntity living) {
            clearParticipant(living);
            return living;
        }
        return null;
    }

    private static void markParticipant(LivingEntity participant, UUID sessionId) {
        participant.getPersistentData().putString(ComboConstants.KEY_CLASH_SESSION_ID, sessionId.toString());
    }

    private static void clearParticipant(LivingEntity participant) {
        CompoundTag data = participant.getPersistentData();
        data.remove(ComboConstants.KEY_CLASH_SESSION_ID);
        data.remove(ComboConstants.KEY_CLASH_LAST_ANIM);
        data.remove(ComboConstants.KEY_CLASH_NEXT_ANIM_TICK);
        ComboHandler.clearClashAnchor(participant);
    }

    private static void dispatchFeedback(LivingEntity attacker, LivingEntity victim,
            CombatFeelTypes.CombatFeedbackType type) {
        // Sound + particle feedback is player-only (needs ServerLevel/ServerPlayer), but the body
        // animation must reach NPC participants too, so it is dispatched separately by role below.
        dispatchFeedbackTo(attacker, type);
        if (victim != attacker) {
            dispatchFeedbackTo(victim, type);
        }
        dispatchClashAnimations(attacker, victim, type);
    }

    /**
     * Plays the clash body animation on both participants by role on every clash event. At clash start both
     * fighters throw a fresh offensive punch (a two-way struggle) and a heavy shockwave erupts; on win the
     * win FX burst plays while the finishing body animation is the knockback punch applied in
     * {@link #finalizeResolution}. Generalized to ANY {@link LivingEntity} (player AND NPC).
     */
    private static void dispatchClashAnimations(LivingEntity attacker, LivingEntity victim,
            CombatFeelTypes.CombatFeedbackType type) {
        if (type == null) {
            return;
        }
        switch (type) {
            case BEATDOWN_CLASH_START -> {
                playClashExchangeAnimation(attacker);
                if (victim != attacker) {
                    playClashExchangeAnimation(victim);
                }
                // Heavy opening shockwave so the clash lock-in feels impactful.
                ComboHandler.spawnClashStartFx(attacker, victim);
            }
            case BEATDOWN_CLASH_ATTACKER_WIN -> {
                // Win burst only; the finishing body animation is the knockback punch applied in
                // finalizeResolution (attacker punches the losing victim away).
                ComboHandler.spawnClashWinFx(attacker, victim);
            }
            case BEATDOWN_CLASH_VICTIM_WIN -> {
                ComboHandler.spawnClashWinFx(victim, attacker);
            }
            default -> { }
        }
    }

    private static void dispatchFeedbackTo(LivingEntity entity, CombatFeelTypes.CombatFeedbackType type) {
        if (!(entity instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level) || type == null) {
            return;
        }
        switch (type) {
            case BEATDOWN_CLASH_START -> {
                level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.7F, 1.35F);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0D, player.getZ(), 18, 0.45D, 0.45D, 0.45D, 0.04D);
            }
            case BEATDOWN_CLASH_CANCEL -> {
                level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 0.6F, 0.75F);
                level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 0.8D, player.getZ(), 12, 0.35D, 0.35D, 0.35D, 0.02D);
            }
            case BEATDOWN_CLASH_ATTACKER_WIN -> {
                level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.8F, 0.9F);
                level.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0D, player.getZ(), 24, 0.5D, 0.5D, 0.5D, 0.08D);
            }
            case BEATDOWN_CLASH_VICTIM_WIN -> {
                level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 0.8F, 1.2F);
                level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 1.0D, player.getZ(), 24, 0.5D, 0.5D, 0.5D, 0.05D);
            }
            default -> { }
        }
    }

    /**
     * Plays one FRESH clash-exchange attack on a participant (player OR NPC). A clash is a two-way struggle,
     * so BOTH fighters throw offensive beatdown hits (not a passive victim reaction). Weapon holders keep
     * sword beatdown animations; empty-hand fighters use punches. A new animation - different from the
     * participant's previous clash hit - is picked each cycle so the GeckoLib/kosmx layers re-trigger
     * naturally and the sequence reads like the varied x16 beatdown flurry.
     */
    private static void playClashExchangeAnimation(LivingEntity entity) {
        long tick = entity != null && entity.level() != null ? entity.level().getGameTime() : 0L;
        playClashExchangeAnimation(entity, tick);
    }

    private static boolean playClashExchangeAnimation(LivingEntity entity, long tick) {
        if (entity == null) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        long nextTick = data.getLong(ComboConstants.KEY_CLASH_NEXT_ANIM_TICK);
        if (nextTick > tick) {
            return false;
        }
        String previous = data.getString(ComboConstants.KEY_CLASH_LAST_ANIM);
        List<String> pool = ComboHandler.beatdownClashAnimationPool(entity);
        int roll = entity.getRandom().nextInt(pool.size());
        String anim = BeatdownAnimations.pickClusterAnim(pool, previous, roll);
        if (anim == null || anim.isEmpty()) {
            return false;
        }
        data.putString(ComboConstants.KEY_CLASH_LAST_ANIM, anim);
        data.putLong(ComboConstants.KEY_CLASH_NEXT_ANIM_TICK,
                tick + AnimationTiming.stopDelayTicks(anim, AddonGameRules.martialBeatdownHitIntervalTicks(entity)));
        ComboHandler.playNamedEntityAnimation(entity.level(), entity, anim, true);
        return true;
    }

    static void clearAllSessionsForTests() {
        SESSIONS.clear();
    }
}
