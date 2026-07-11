package net.mcreator.jujutsucraft.addon;

import java.util.List;
import net.mcreator.jujutsucraft.addon.DomainMasteryCapabilityProvider;
import net.mcreator.jujutsucraft.addon.DomainMasteryScreen;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.AddonGameRulesScreen;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.mcreator.jujutsucraft.addon.combat.ComboState;
import net.mcreator.jujutsucraft.addon.combat.MartialSkills;
import net.mcreator.jujutsucraft.addon.ui.DodgeFeedback;
import net.mcreator.jujutsucraft.addon.quest.QuestProgress;
import net.mcreator.jujutsucraft.addon.SkillWheelScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Client-side packet sink and cache hub used by addon networking. Incoming sync packets update lightweight caches that GUI screens and HUD overlays can read without touching server logic.
 */
public final class ClientPacketHandler {
    /**
     * Creates a new client packet handler instance and initializes its addon state.
     */
    private ClientPacketHandler() {
    }

    /**
     * Opens skill wheel on the appropriate client screen or workflow.
     * @param pages pages used by this method.
     * @param currentSelect current select used by this method.
     */
    public static void openSkillWheel(List<List<ModNetworking.WheelTechniqueEntry>> pages, double currentSelect) {
        Minecraft.getInstance().setScreen((Screen)new SkillWheelScreen(pages, currentSelect));
    }

    public static void syncAddonGameRules(List<AddonGameRules.RuleSnapshot> rules) {
        AddonGameRules.updateClientSyncedRules(rules);
    }

    /**
     * Updates cooldowns using the latest available data.
     * @param techRemaining tech remaining used by this method.
     * @param techMax tech max used by this method.
     * @param combatRemaining combat remaining used by this method.
     * @param combatMax combat max used by this method.
     */
    public static void updateCooldowns(int techRemaining, int techMax, int combatRemaining, int combatMax) {
        ClientCooldownCache.updateTechnique(techRemaining, techMax);
        ClientCooldownCache.updateCombat(combatRemaining, combatMax);
    }

    /**
     * Updates black flash using the latest available data.
     * @param bfPercent bf percent used by this method.
     * @param mastery mastery used by this method.
     * @param charging charging used by this method.
     */
    public static void updateBlackFlash(float bfPercent, boolean mastery, boolean charging, long timingStartTick, float timingPeriodTicks, float timingRedStart, float timingRedSize, long timingNonce, int flow, int flowCooldown, long serverNowTick, int latencyMs) {
        Minecraft mc = Minecraft.getInstance();
        boolean sameLocalReleaseNonce = ClientBlackFlashCache.localReleaseResolved && ClientBlackFlashCache.localReleaseNonce == timingNonce;
        boolean localReleasedThisSession = sameLocalReleaseNonce;
        boolean newSession = charging && !localReleasedThisSession && (!ClientBlackFlashCache.charging || ClientBlackFlashCache.timingNonce != timingNonce);
        long clientNowTick = mc.level != null ? mc.level.getGameTime() : 0L;
        ClientBlackFlashCache.bfPercent = bfPercent;
        ClientBlackFlashCache.mastery = mastery;
        ClientBlackFlashCache.charging = charging && !localReleasedThisSession;
        ClientBlackFlashCache.timingStartTick = timingStartTick;
        ClientBlackFlashCache.timingPeriodTicks = Math.max(1.0f, timingPeriodTicks);
        ClientBlackFlashCache.timingRedStart = timingRedStart;
        ClientBlackFlashCache.timingRedSize = timingRedSize;
        ClientBlackFlashCache.timingNonce = timingNonce;
        ClientBlackFlashCache.flow = Math.max(0, Math.min(BlueRedPurpleNukeMod.BF_FLOW_MAX, flow));
        ClientBlackFlashCache.flowCooldown = Math.max(0, flowCooldown);
        ClientBlackFlashCache.serverNowTick = serverNowTick;
        ClientBlackFlashCache.latencyMs = Math.max(0, latencyMs);
        if (charging && timingStartTick > 0L && timingNonce != 0L) {
            long safeServerNow = Math.max(serverNowTick, timingStartTick);
            float elapsedAtSync = Math.max(0.0f, (float)(safeServerNow - timingStartTick)) + ClientBlackFlashCache.getOneWayLatencyTicks(latencyMs);
            ClientBlackFlashCache.timingSyncClientTick = clientNowTick;
            ClientBlackFlashCache.timingSyncNanoTime = System.nanoTime();
            ClientBlackFlashCache.timingElapsedAtSync = elapsedAtSync;
            ClientBlackFlashCache.clientTimingStartTick = timingStartTick;
        }
        if (newSession) {
            ClientBlackFlashCache.awaitingReleaseAck = false;
            ClientBlackFlashCache.localReleaseResolved = false;
            ClientBlackFlashCache.localReleaseNonce = 0L;
            ClientBlackFlashCache.localReleaseNeedle = 0.0f;
        }
        if (!charging) {
            ClientBlackFlashCache.clientTimingStartTick = Long.MIN_VALUE;
            ClientBlackFlashCache.timingSyncClientTick = Long.MIN_VALUE;
            ClientBlackFlashCache.timingSyncNanoTime = 0L;
            ClientBlackFlashCache.timingElapsedAtSync = 0.0f;
            ClientBlackFlashCache.timingStartTick = 0L;
            ClientBlackFlashCache.timingRedStart = 0.0f;
            ClientBlackFlashCache.timingRedSize = 0.0f;
            if (sameLocalReleaseNonce || ClientBlackFlashCache.localReleaseResolved && ClientBlackFlashCache.localReleaseNonce != 0L) {
                // A charging=false sync with the same nonce is the server acknowledgement that the release
                // left the ring phase. Close the local RELEASED/ring state immediately; explicit feedback
                // packets may then show RELEASED, BLACK FLASH, or FAILED without leaving a pending timeout path.
                ClientBlackFlashCache.awaitingReleaseAck = false;
                ClientBlackFlashCache.localReleaseResolved = false;
                ClientBlackFlashCache.localReleaseNonce = 0L;
                ClientBlackFlashCache.localReleaseNeedle = 0.0f;
            } else {
                ClientBlackFlashCache.awaitingReleaseAck = false;
                ClientBlackFlashCache.localReleaseResolved = false;
                ClientBlackFlashCache.localReleaseNonce = 0L;
                ClientBlackFlashCache.localReleaseNeedle = 0.0f;
            }
        }
    }

    public static void markClientTick(long clientGameTick) {
        ClientBlackFlashCache.lastClientTick = clientGameTick;
        ClientBlackFlashCache.lastClientTickNanos = System.nanoTime();
    }

    public static boolean markBlackFlashReleasedLocally(float needle, long timingNonce) {
        if (timingNonce == 0L || ClientBlackFlashCache.localReleaseResolved && ClientBlackFlashCache.localReleaseNonce == timingNonce) {
            return false;
        }
        ClientBlackFlashCache.localReleaseResolved = true;
        ClientBlackFlashCache.localReleaseNonce = timingNonce;
        ClientBlackFlashCache.localReleaseNeedle = frac(needle);
        ClientBlackFlashCache.localReleaseStartMs = System.currentTimeMillis();
        ClientBlackFlashCache.awaitingReleaseAck = true;
        ClientBlackFlashCache.charging = false;
        ClientBlackFlashCache.clientTimingStartTick = Long.MIN_VALUE;
        showBlackFlashPendingFeedback();
        return true;
    }

    public static void showBlackFlashPendingFeedback() {
        applyBlackFlashFeedback(false, false, true);
    }

    public static void showBlackFlashFeedback(boolean success, boolean confirmedHit) {
        ClientBlackFlashCache.awaitingReleaseAck = false;
        applyBlackFlashFeedback(success, confirmedHit, false);
    }

    public static void showDodgeFeedback(boolean perfectDodge) {
        // Dodge flash/sound now lives in the standalone DodgeFeedback helper (the old DodgeHudOverlay was
        // removed; dodge cooldown is shown via the Dodge_Cooldown_Line in the Combo_HUD instead).
        if (perfectDodge) {
            DodgeFeedback.onPerfectDodge();
        } else {
            DodgeFeedback.onDodge();
        }
    }

    public static void showTechniqueTextBox(int entityId, String text, int kind, int durationTicks) {
        TechniqueTextBoxClient.show(entityId, text, kind, durationTicks);
    }

    public static void showTechniqueTextBox(int entityId, String text, int kind, int durationTicks, int bgColor, int textColor) {
        TechniqueTextBoxClient.show(entityId, text, kind, durationTicks, bgColor, textColor);
    }

    public static void showTechniqueTextBox(int entityId, String text, int kind, int durationTicks, int bgColor, int textColor, int priority) {
        TechniqueTextBoxClient.show(entityId, text, kind, durationTicks, bgColor, textColor, priority);
    }

    public static void showTechniqueTextBox(int entityId, String text, int kind, int durationTicks, int bgColor, int textColor,
                                            int priority, boolean shake) {
        TechniqueTextBoxClient.show(entityId, text, kind, durationTicks, bgColor, textColor, priority, shake);
    }

    /** Client handler for the Beatdown_Clash HUD snapshot (drives the thin clash bar). */
    public static void updateClashHud(int selfMash, int opponentMash, int remainingTicks, int windowTicks) {
        ClientMartialCache.updateClash(selfMash, opponentMash, remainingTicks, windowTicks);
    }

    /** Client handler that hides the clash bar when the clash resolves/cancels. */
    public static void clearClashHud() {
        ClientMartialCache.clearClash();
    }

    public static void updateDomainLeashHud(boolean active, int remainingTicks, int maxTicks, int form) {
        ClientDomainLeashCache.update(active, remainingTicks, maxTicks, form);
    }

    private static void applyBlackFlashFeedback(boolean success, boolean confirmedHit, boolean pending) {
        long now = System.currentTimeMillis();
        int feedbackType = pending ? 0 : (success ? (confirmedHit ? 3 : 2) : 1);
        boolean duplicateBurst = ClientBlackFlashCache.lastFeedbackType == feedbackType && now - ClientBlackFlashCache.lastFeedbackUpdateMs < ClientBlackFlashCache.FEEDBACK_DEBOUNCE_MS;
        boolean suppressWaitingTimedRefresh = feedbackType == 2 && ClientBlackFlashCache.lastFeedbackType == 2 && now - ClientBlackFlashCache.feedbackStartMs < ClientBlackFlashCache.TIMED_REFRESH_SUPPRESS_MS;
        ClientBlackFlashCache.feedbackSuccess = success;
        ClientBlackFlashCache.feedbackConfirmedHit = confirmedHit;
        ClientBlackFlashCache.feedbackPending = pending;
        ClientBlackFlashCache.lastFeedbackType = feedbackType;
        ClientBlackFlashCache.lastFeedbackUpdateMs = now;
        if (duplicateBurst || suppressWaitingTimedRefresh) {
            return;
        }
        ClientBlackFlashCache.feedbackStartMs = now;
        ClientBlackFlashCache.feedbackNonce++;
    }

    public static void failBlackFlashPendingFeedback() {
        if (ClientBlackFlashCache.awaitingReleaseAck || ClientBlackFlashCache.localReleaseResolved) {
            showBlackFlashFeedback(false, false);
            ClientBlackFlashCache.awaitingReleaseAck = false;
            ClientBlackFlashCache.localReleaseResolved = false;
            ClientBlackFlashCache.localReleaseNonce = 0L;
            ClientBlackFlashCache.localReleaseNeedle = 0.0f;
        }
    }

    public static float getBlackFlashClientNeedle() {
        if (ClientBlackFlashCache.localReleaseResolved && ClientBlackFlashCache.awaitingReleaseAck) {
            return ClientBlackFlashCache.localReleaseNeedle;
        }
        return frac(getBlackFlashClientElapsedTicks() / Math.max(1.0f, ClientBlackFlashCache.timingPeriodTicks));
    }

    public static float getBlackFlashClientNeedle(float partialTick) {
        return getBlackFlashClientNeedle();
    }

    public static float getBlackFlashClientElapsedTicks() {
        Minecraft mc = Minecraft.getInstance();
        long gameTime = mc.level != null ? mc.level.getGameTime() : ClientBlackFlashCache.timingSyncClientTick;
        if (ClientBlackFlashCache.timingSyncNanoTime > 0L) {
            float elapsedSinceSync = Math.max(0.0f, (float)(System.nanoTime() - ClientBlackFlashCache.timingSyncNanoTime) / 50000000.0f);
            return Math.max(0.0f, ClientBlackFlashCache.timingElapsedAtSync + Math.min(120.0f, elapsedSinceSync));
        }
        long startTick = ClientBlackFlashCache.clientTimingStartTick != Long.MIN_VALUE ? ClientBlackFlashCache.clientTimingStartTick : ClientBlackFlashCache.timingStartTick;
        return Math.max(0.0f, (float)(gameTime - startTick) + ClientBlackFlashCache.getClientTickFraction(gameTime));
    }

    private static float frac(float value) {
        return value - (float)Math.floor(value);
    }

    /**
     * Updates near death cooldown using the latest available data.
     * @param cdRemaining cd remaining used by this method.
     * @param cdMax cd max used by this method.
     * @param rctLevel3Unlocked rct level 3 unlocked used by this method.
     */
    public static void updateNearDeathCooldown(int cdRemaining, int cdMax, boolean rctLevel3Unlocked) {
        ClientNearDeathCdCache.cdRemaining = cdRemaining;
        ClientNearDeathCdCache.cdMax = cdMax;
        ClientNearDeathCdCache.rctLevel3Unlocked = rctLevel3Unlocked;
    }

    /**
     * Opens domain mastery screen on the appropriate client screen or workflow.
     */
    public static void openDomainMasteryScreen() {
        Minecraft.getInstance().setScreen((Screen)new DomainMasteryScreen());
    }

    public static void openMartialTrainingScreen() {
        Minecraft.getInstance().setScreen((Screen)new MartialTrainingScreen());
    }

    public static void openQuestScreen() {
        Minecraft.getInstance().setScreen((Screen)new QuestScreen());
    }

    public static void syncMartialTraining(double xp, double xpRequired, int points, int bestCombo, int state,
                                           int hitCount, int decayTimer, int comboWindow, int recoveryTimer,
                                           int recoveryMax, int grabTicks, int grabMax, int beatdownHits,
                                           int beatdownMax, int grabHand, int[] skillLevels,
                                           List<QuestProgress.Progress> quests) {
        int oldState = ClientMartialCache.state;
        int nextState = Math.max(0, state);
        ClientMartialCache.xp = Math.max(0.0, xp);
        ClientMartialCache.xpRequired = Math.max(1.0, xpRequired);
        ClientMartialCache.points = Math.max(0, points);
        ClientMartialCache.bestCombo = Math.max(0, bestCombo);
        ClientMartialCache.state = nextState;
        ClientMartialCache.hitCount = Math.max(0, hitCount);
        ClientMartialCache.decayTimer = Math.max(0, decayTimer);
        ClientMartialCache.comboWindow = Math.max(1, comboWindow);
        ClientMartialCache.recoveryTimer = Math.max(0, recoveryTimer);
        ClientMartialCache.recoveryMax = Math.max(1, recoveryMax);
        ClientMartialCache.grabTicks = Math.max(0, grabTicks);
        ClientMartialCache.grabMax = Math.max(1, grabMax);
        ClientMartialCache.beatdownHits = Math.max(0, beatdownHits);
        ClientMartialCache.beatdownMax = Math.max(1, beatdownMax);
        ClientMartialCache.grabHand = Math.max(0, Math.min(2, grabHand));
        int count = MartialSkills.Skill.values().length;
        ClientMartialCache.skillLevels = new int[count];
        if (skillLevels != null) {
            for (int i = 0; i < Math.min(count, skillLevels.length); i++) {
                ClientMartialCache.skillLevels[i] = Math.max(0, Math.min(MartialSkills.MAX_LEVEL, skillLevels[i]));
            }
        }
        long now = System.currentTimeMillis();
        ClientMartialCache.quests = quests == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(quests);
        if (ClientMartialCache.isSneakSuppressedState(nextState)) {
            long duration = ClientMartialCache.isSneakSuppressedState(oldState) ? 350L : 700L;
            ClientMartialCache.sneakSuppressUntilMs = Math.max(ClientMartialCache.sneakSuppressUntilMs, now + duration);
        }
        ClientMartialCache.lastSyncMs = now;
    }

    public static void suppressSneakFor(int durationMs) {
        long now = System.currentTimeMillis();
        ClientMartialCache.sneakSuppressUntilMs = Math.max(ClientMartialCache.sneakSuppressUntilMs,
                now + Math.max(50, durationMs));
        ClientMartialCache.lastSyncMs = now;
    }

    public static void openAddonGameRulesScreen(List<AddonGameRules.RuleSnapshot> rules) {
        AddonGameRules.updateClientSyncedRules(rules);
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AddonGameRulesScreen screen) {
            screen.updateRules(rules);
            return;
        }
        mc.setScreen((Screen)new AddonGameRulesScreen(rules));
    }

    /**
     * Synchronizes domain mastery with the client or server side copy.
     * @param xp xp used by this method.
     * @param level level value used by this operation.
     * @param form form used by this method.
     * @param points points used by this method.
     * @param propLevels prop levels used by this method.
     * @param negativeLevel level value used by this operation.
     * @param hasOpenBarrierAdvancement has open barrier advancement used by this method.
     */
    public static void syncDomainMastery(double xp, int level, int form, int points, int[] propLevels, String negativeProperty, int negativeLevel, boolean hasOpenBarrierAdvancement, boolean sukunaIncompleteSureHitUnlocked, boolean blackFlashMasteryUnlocked) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        mc.player.getCapability(DomainMasteryCapabilityProvider.DOMAIN_MASTERY_CAPABILITY, null).ifPresent(data -> data.applySync(xp, level, form, points, propLevels, negativeProperty, negativeLevel, hasOpenBarrierAdvancement, sukunaIncompleteSureHitUnlocked, blackFlashMasteryUnlocked));
    }

    public static void spawnGojoTeleportGhost(double x, double y, double z, float yaw, int lifetime) {
        // Gojo teleport ghost renderer is optional in this build; server-side teleport, particles, and sound remain authoritative.
    }

    public static void updateDomainClash(float casterPower, int casterDomainId,
                                          int casterForm, String casterName,
                                          boolean active, long syncedGameTime,
                                          List<ModNetworking.DomainClashOpponentPayload> opponents) {
        ClientDomainClashCache.casterPower = Math.max(0.0f, casterPower);
        ClientDomainClashCache.casterDomainId = casterDomainId;
        ClientDomainClashCache.casterForm = casterForm;
        ClientDomainClashCache.casterName = casterName == null ? "" : casterName;
        ClientDomainClashCache.active = active;
        ClientDomainClashCache.syncedGameTime = syncedGameTime;
        ClientDomainClashCache.opponents.clear();
        if (opponents != null) {
            for (ModNetworking.DomainClashOpponentPayload opponent : opponents) {
                if (opponent == null) {
                    continue;
                }
                ClientDomainClashCache.opponents.add(new ClientDomainClashCache.OpponentCacheEntry(
                        opponent.power(), opponent.form(), opponent.domainId(), opponent.name()));
            }
        }
    }

    public static final class ClientMartialCache {
        public static double xp = 0.0;
        public static double xpRequired = 50.0;
        public static int points = 0;
        public static int bestCombo = 0;
        public static int state = 0;
        public static int hitCount = 0;
        public static int decayTimer = 0;
        public static int comboWindow = 15;
        public static int recoveryTimer = 0;
        public static int recoveryMax = 30;
        public static int grabTicks = 0;
        public static int grabMax = 60;
        public static int beatdownHits = 0;
        public static int beatdownMax = 1;
        public static int grabHand = 0;
        // Dodge cooldown holders surfaced by Spec1_Combat (martial-combat-feel). Until that spec wires
        // the values into the sync payload, both default to 0 so Combo_HUD degrades safely: a
        // dodgeCooldownMax of 0 makes HudVisibility.dodgeCooldownLineVisible(...) return false and the
        // Dodge_Cooldown_Line is simply not drawn (no error, no stale line).
        public static int dodgeCooldownRemaining = 0;
        public static int dodgeCooldownMax = 0;
        // Beatdown_Clash HUD state (pushed each tick to participants while a clash is active). The bar is
        // hidden unless a fresh clash packet arrived recently (clashFresh()), so it auto-clears if the
        // session ends without an explicit clear.
        public static boolean clashActive = false;
        public static int clashSelfMash = 0;
        public static int clashOpponentMash = 0;
        public static int clashRemainingTicks = 0;
        public static int clashWindowTicks = 0;
        public static long clashSyncMs = 0L;
        public static int[] skillLevels = new int[MartialSkills.Skill.values().length];
        public static java.util.List<QuestProgress.Progress> quests = new java.util.ArrayList<>();
        public static long lastSyncMs = 0L;
        public static long sneakSuppressUntilMs = 0L;

        private ClientMartialCache() {
        }

        public static int skillLevel(int index) {
            return index >= 0 && index < skillLevels.length ? skillLevels[index] : 0;
        }

        /**
         * Safe entry point for Spec1_Combat to surface the latest dodge cooldown into the read-only cache.
         * Values are clamped so a missing/negative payload degrades to "no cooldown line" rather than an
         * invalid drain ratio. Until Spec1 calls this, both fields stay 0 (line hidden).
         * @param remaining remaining dodge cooldown ticks.
         * @param max total dodge cooldown ticks for the current cycle.
         */
        public static void updateDodgeCooldown(int remaining, int max) {
            dodgeCooldownMax = Math.max(0, max);
            dodgeCooldownRemaining = Math.max(0, Math.min(remaining, dodgeCooldownMax));
        }

        /** Surfaces the latest Beatdown_Clash mash tug-of-war for the local participant's HUD bar. */
        public static void updateClash(int selfMash, int opponentMash, int remainingTicks, int windowTicks) {
            clashActive = true;
            clashSelfMash = Math.max(0, selfMash);
            clashOpponentMash = Math.max(0, opponentMash);
            clashRemainingTicks = Math.max(0, remainingTicks);
            clashWindowTicks = Math.max(1, windowTicks);
            clashSyncMs = System.currentTimeMillis();
        }

        /** Hides the clash bar (sent when a clash resolves or is cancelled). */
        public static void clearClash() {
            clashActive = false;
            clashSelfMash = 0;
            clashOpponentMash = 0;
            clashRemainingTicks = 0;
        }

        /** True only while a clash is active and a fresh snapshot arrived in the last ~0.6s. */
        public static boolean clashFresh() {
            return clashActive && clashSyncMs > 0L && System.currentTimeMillis() - clashSyncMs <= 600L;
        }

        public static boolean isFresh(long maxAgeMs) {
            return lastSyncMs > 0L && System.currentTimeMillis() - lastSyncMs <= maxAgeMs;
        }

        public static boolean shouldSuppressSneak() {
            long now = System.currentTimeMillis();
            if (now <= sneakSuppressUntilMs) {
                return true;
            }
            return isFresh(1000L)
                    && isSneakSuppressedState(state);
        }

        public static boolean isSneakSuppressedState(int state) {
            return state == ComboState.GRAB_STARTUP.ordinal()
                    || state == ComboState.GRAB_HOLD.ordinal()
                    || state == ComboState.BEATDOWN.ordinal()
                    || state == ComboState.BEATDOWN_FINISHER.ordinal()
                    || state == ComboState.COUNTER_BEATDOWN.ordinal();
        }
    }

    /**
     * Lightweight client cache for the most recent technique and combat cooldown sync values.
     */
    public static final class ClientCooldownCache {
        // Remaining ticks on the currently relevant technique cooldown.
        private static int techRemaining = 0;
        // Largest technique cooldown value seen for the current cooldown cycle.
        private static int techMax = 0;
        // Remaining ticks on the combat cooldown used by physical attacks and combat lockouts.
        private static int combatRemaining = 0;
        // Largest combat cooldown value seen for the current cooldown cycle.
        private static int combatMax = 0;

        /**
         * Creates a new client cooldown cache instance and initializes its addon state.
         */
        private ClientCooldownCache() {
        }

        /**
         * Updates technique using the latest available data.
         * @param remaining remaining used by this method.
         * @param max max used by this method.
         */
        public static void updateTechnique(int remaining, int max) {
            techRemaining = Math.max(0, remaining);
            techMax = Math.max(techRemaining, Math.max(0, max));
        }

        /**
         * Updates combat using the latest available data.
         * @param remaining remaining used by this method.
         * @param max max used by this method.
         */
        public static void updateCombat(int remaining, int max) {
            combatRemaining = Math.max(0, remaining);
            combatMax = Math.max(combatRemaining, Math.max(0, max));
        }

        /**
         * Returns remaining for the current addon state.
         * @param physical physical used by this method.
         * @return the resolved remaining.
         */
        public static int getRemaining(boolean physical) {
            return physical ? Math.max(0, combatRemaining) : Math.max(0, techRemaining);
        }

        /**
         * Returns max for the current addon state.
         * @param physical physical used by this method.
         * @return the resolved max.
         */
        public static int getMax(boolean physical) {
            return physical ? Math.max(0, combatMax) : Math.max(0, techMax);
        }

        /**
         * Advances decay by one tick.
         */
        public static void tickDecay() {
            if (techRemaining > 0 && --techRemaining <= 0) {
                techMax = 0;
            }
            if (combatRemaining > 0 && --combatRemaining <= 0) {
                combatMax = 0;
            }
            if (ClientBlackFlashCache.flowCooldown > 0) {
                ClientBlackFlashCache.flowCooldown--;
            }
        }
    }

    /**
     * Client cache for Black Flash chance, mastery status, and charge state used by overlays.
     */
    public static final class ClientBlackFlashCache {
        // Most recently synced Black Flash percentage for client rendering.
        public static float bfPercent = 0.0f;
        // Whether the client should treat Black Flash mastery as unlocked.
        public static boolean mastery = false;
        // Whether the Black Flash charge state is currently active for HUD effects.
        public static boolean charging = false;
        // Server game tick when the current timing ring started.
        public static long timingStartTick = 0L;
        // Client game tick when the HUD received the current timing session, used as the rendered phase anchor.
        public static long clientTimingStartTick = Long.MIN_VALUE;
        // Difference between local client game time and the synced server timing start; render math uses this bridge but never packet-arrival time as phase zero.
        public static long clientServerTickOffset = 0L;
        public static long serverNowTick = 0L;
        public static int latencyMs = 0;
        public static long timingSyncClientTick = Long.MIN_VALUE;
        public static long timingSyncNanoTime = 0L;
        public static float timingElapsedAtSync = 0.0f;
        public static long lastClientTick = Long.MIN_VALUE;
        public static long lastClientTickNanos = 0L;
        // Server-authoritative needle lap duration for the current timing session.
        public static float timingPeriodTicks = BlueRedPurpleNukeMod.BF_TIMING_PERIOD_TICKS;
        // Randomized red target arc start, normalized to the 0..1 ring interval.
        public static float timingRedStart = 0.0f;
        // Randomized red target arc size, normalized to the 0..1 ring interval.
        public static float timingRedSize = 0.0f;
        // Monotonic session id from the server; release packets echo it to reject stale sessions.
        public static long timingNonce = 0L;
        public static final long FEEDBACK_DEBOUNCE_MS = 220L;
        public static final long TIMED_REFRESH_SUPPRESS_MS = 1400L;
        public static boolean feedbackSuccess = false;
        public static boolean feedbackConfirmedHit = false;
        public static boolean feedbackPending = false;
        public static long feedbackStartMs = 0L;
        public static int feedbackNonce = 0;
        public static int lastFeedbackType = -1;
        public static long lastFeedbackUpdateMs = 0L;
        public static boolean localReleaseResolved = false;
        public static long localReleaseNonce = 0L;
        public static float localReleaseNeedle = 0.0f;
        public static long localReleaseStartMs = 0L;
        public static boolean awaitingReleaseAck = false;
        public static int flow = 0;
        public static int flowCooldown = 0;

        /**
         * Creates a new client black flash cache instance and initializes its addon state.
         */
        private ClientBlackFlashCache() {
        }

        private static float getOneWayLatencyTicks(int latencyMs) {
            return Math.max(0.0f, Math.min(6.0f, (float)Math.max(0, latencyMs) / 100.0f));
        }

        private static float getClientTickFraction(long currentGameTick) {
            if (lastClientTickNanos <= 0L || lastClientTick == Long.MIN_VALUE || currentGameTick != lastClientTick) {
                return 0.0f;
            }
            float fraction = (float)(System.nanoTime() - lastClientTickNanos) / 50000000.0f;
            return Math.max(0.0f, Math.min(1.25f, fraction));
        }
    }

    /**
     * Client cache for the near-death cooldown ring and unlock visibility state.
     */
    public static final class ClientNearDeathCdCache {
        // Remaining near-death cooldown ticks synced from the server.
        public static int cdRemaining = 0;
        // Maximum near-death cooldown duration used to normalize ring progress.
        public static int cdMax = 6000;
        // Whether the client should render near-death UI because RCT level 3 has been unlocked.
        public static boolean rctLevel3Unlocked = false;

        /**
         * Creates a new client near death cd cache instance and initializes its addon state.
         */
        private ClientNearDeathCdCache() {
        }
    }

    public static final class ClientDomainLeashCache {
        public static boolean active = false;
        public static int remainingTicks = 0;
        public static int maxTicks = 60;
        public static int form = 0;
        public static long lastSyncMs = 0L;

        private ClientDomainLeashCache() {
        }

        public static void update(boolean nextActive, int nextRemainingTicks, int nextMaxTicks, int nextForm) {
            if (!nextActive || nextRemainingTicks <= 0) {
                clear();
                return;
            }
            maxTicks = Math.max(1, nextMaxTicks);
            remainingTicks = Math.max(0, Math.min(nextRemainingTicks, maxTicks));
            form = Math.max(0, Math.min(2, nextForm));
            active = true;
            lastSyncMs = System.currentTimeMillis();
        }

        public static void clear() {
            active = false;
            remainingTicks = 0;
            lastSyncMs = System.currentTimeMillis();
        }

        public static boolean isFresh(long maxAgeMs) {
            return active && lastSyncMs > 0L && System.currentTimeMillis() - lastSyncMs <= maxAgeMs;
        }

        public static int estimatedRemainingTicks() {
            if (!active) {
                return 0;
            }
            long elapsedTicks = Math.max(0L, (System.currentTimeMillis() - lastSyncMs) / 50L);
            return Math.max(0, remainingTicks - (int)elapsedTicks);
        }
    }

    public static final class ClientDomainClashCache {
        private static final long STALE_TICK_WINDOW = 40L;
        public static float casterPower = 0.0f;
        public static int casterDomainId = 0;
        public static int casterForm = 1;
        public static String casterName = "";
        public static boolean active = false;
        public static long syncedGameTime = Long.MIN_VALUE;
        public static final List<OpponentCacheEntry> opponents = new java.util.ArrayList<>();

        private ClientDomainClashCache() {
        }

        public static boolean isActive() {
            Minecraft mc = Minecraft.getInstance();
            if (!active || mc.level == null) {
                return false;
            }
            if (syncedGameTime == Long.MIN_VALUE) {
                return false;
            }
            long age = mc.level.getGameTime() - syncedGameTime;
            return age >= 0L && age <= STALE_TICK_WINDOW && !opponents.isEmpty();
        }

        public static final class OpponentCacheEntry {
            public final float power;
            public final int form;
            public final int domainId;
            public final String name;

            public OpponentCacheEntry(float power, int form, int domainId, String name) {
                this.power = Math.max(0.0f, power);
                this.form = form;
                this.domainId = domainId;
                this.name = name == null ? "" : name;
            }
        }
    }
}
