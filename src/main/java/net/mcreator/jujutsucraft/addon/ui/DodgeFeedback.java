package net.mcreator.jujutsucraft.addon.ui;

import java.util.function.LongSupplier;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Dodge_Feedback presentation helper, extracted from the (now removed) {@code DodgeHudOverlay}.
 *
 * <p>Per the Martial UI Overhaul (Req 6.1, 6.2) the standalone dodge overlay is gone: the dodge cooldown
 * is surfaced as the Dodge_Cooldown_Line inside the Combo_HUD and Cursed Energy is read from the base
 * mod's existing bar. The only piece worth keeping from the old overlay is the short feedback that fires
 * <b>after</b> a dodge happens. This class owns that responsibility:</p>
 *
 * <ul>
 *   <li>{@link #onDodge()} opens a short flash window ({@link #DODGE_FEEDBACK_MS}) and plays a dodge sound
 *       (Req 6.3).</li>
 *   <li>{@link #onPerfectDodge()} opens a <b>distinct</b> flash window ({@link #PERFECT_FEEDBACK_MS}) with a
 *       different color and sound to signal a Perfect_Dodge negated an incoming hit, with <b>no telegraph</b>
 *       forewarning the hit (Req 6.4).</li>
 * </ul>
 *
 * <p>The flash windows are exposed as <b>pure, testable time functions</b>: every "is the feedback active"
 * / intensity query has a deterministic overload that takes {@code now} (epoch millis) as a parameter, and a
 * convenience overload that reads the current time through an overridable {@link LongSupplier} clock. This
 * lets unit tests verify the window behavior without any {@code Minecraft}/{@code GuiGraphics} dependency.</p>
 *
 * <p>Sound playback is guarded for headless/test environments exactly like {@link ReferenceStyle}: if there
 * is no Minecraft client or sound manager, the sound is silently skipped and only the feedback window state
 * is updated (the window is set <b>before</b> the sound call, so feedback timing is never affected).</p>
 */
public final class DodgeFeedback {

    /** Duration (ms) of the Dodge_Feedback flash on a normal dodge (Req 6.3). */
    public static final long DODGE_FEEDBACK_MS = 220L;
    /** Duration (ms) of the distinct Dodge_Feedback flash when a Perfect_Dodge negates a hit (Req 6.4). */
    public static final long PERFECT_FEEDBACK_MS = 360L;

    /** Flash color for a normal dodge (blue), distinct from the Perfect_Dodge color. */
    public static final int DODGE_COLOR = ReferenceStyle.BLUE;
    /** Flash color for a Perfect_Dodge (gold), distinct from the normal dodge color (Req 6.4). */
    public static final int PERFECT_COLOR = ReferenceStyle.GOLD;

    /** End-of-flash mark (epoch ms) for a normal dodge. {@code 0} = no feedback running. */
    private static volatile long dodgeFeedbackUntilMs = 0L;
    /** End-of-flash mark (epoch ms) for a Perfect_Dodge. {@code 0} = no feedback running. */
    private static volatile long perfectFeedbackUntilMs = 0L;

    /** Time source; overridable in tests so the time-window logic is fully deterministic. */
    private static volatile LongSupplier clock = System::currentTimeMillis;

    private DodgeFeedback() {
    }

    /**
     * Signals a dodge was just performed: opens a short Dodge_Feedback flash window and plays the dodge
     * sound. This is feedback <b>after</b> the event, never a telegraph forewarning a hit (Req 6.3).
     */
    public static void onDodge() {
        dodgeFeedbackUntilMs = now() + DODGE_FEEDBACK_MS;
        playFeedback(() -> SoundEvents.PLAYER_ATTACK_SWEEP, 0.22f, 1.35f);
    }

    /**
     * Signals a Perfect_Dodge just negated an incoming hit: opens a <b>distinct</b> Dodge_Feedback window
     * (longer duration, gold color, different/higher-pitched sound) so the player can tell the dodge negated
     * an attack. There is <b>no</b> telegraph/marker forewarning the hit (Req 6.4).
     */
    public static void onPerfectDodge() {
        perfectFeedbackUntilMs = now() + PERFECT_FEEDBACK_MS;
        playFeedback(() -> SoundEvents.AMETHYST_BLOCK_CHIME, 0.30f, 1.55f);
    }

    // ===== Pure, testable time-window functions =====

    /**
     * {@code true} when the normal-dodge feedback is within its flash window at the given time.
     *
     * @param now current time in epoch millis
     */
    public static boolean isDodgeFeedbackActive(long now) {
        return now < dodgeFeedbackUntilMs;
    }

    /** {@code true} when the normal-dodge feedback is within its flash window (using the clock). */
    public static boolean isDodgeFeedbackActive() {
        return isDodgeFeedbackActive(now());
    }

    /**
     * {@code true} when the distinct Perfect_Dodge feedback is within its flash window at the given time.
     *
     * @param now current time in epoch millis
     */
    public static boolean isPerfectFeedbackActive(long now) {
        return now < perfectFeedbackUntilMs;
    }

    /** {@code true} when the distinct Perfect_Dodge feedback is within its flash window (using the clock). */
    public static boolean isPerfectFeedbackActive() {
        return isPerfectFeedbackActive(now());
    }

    /** End mark (epoch ms) of the normal dodge feedback window; {@code 0} when none is running. */
    public static long dodgeFeedbackDeadlineMs() {
        return dodgeFeedbackUntilMs;
    }

    /** End mark (epoch ms) of the Perfect_Dodge feedback window; {@code 0} when none is running. */
    public static long perfectFeedbackDeadlineMs() {
        return perfectFeedbackUntilMs;
    }

    /**
     * Pure flash intensity in {@code [0, 1]} for a feedback window: {@code 1} right after the trigger and
     * draining linearly to {@code 0} at the deadline. Returns {@code 0} when the window is over or invalid.
     * Used by the Combo_HUD to draw the flash border alpha.
     *
     * @param until the window end mark (epoch ms)
     * @param span  the full window duration (ms)
     * @param now   current time in epoch millis
     * @return intensity clamped to {@code [0, 1]}
     */
    public static float feedbackIntensity(long until, long span, long now) {
        if (span <= 0L || now >= until) {
            return 0.0f;
        }
        long remaining = until - now;
        if (remaining >= span) {
            return 1.0f;
        }
        return (float) remaining / (float) span;
    }

    /** Normal-dodge flash intensity in {@code [0, 1]} at the given time. */
    public static float dodgeFeedbackIntensity(long now) {
        return feedbackIntensity(dodgeFeedbackUntilMs, DODGE_FEEDBACK_MS, now);
    }

    /** Normal-dodge flash intensity in {@code [0, 1]} (using the clock). */
    public static float dodgeFeedbackIntensity() {
        return dodgeFeedbackIntensity(now());
    }

    /** Perfect_Dodge flash intensity in {@code [0, 1]} at the given time. */
    public static float perfectFeedbackIntensity(long now) {
        return feedbackIntensity(perfectFeedbackUntilMs, PERFECT_FEEDBACK_MS, now);
    }

    /** Perfect_Dodge flash intensity in {@code [0, 1]} (using the clock). */
    public static float perfectFeedbackIntensity() {
        return perfectFeedbackIntensity(now());
    }

    // ===== Test hooks =====

    /** Clears both feedback windows (isolates tests that share a JVM, since the state is static). */
    public static void reset() {
        dodgeFeedbackUntilMs = 0L;
        perfectFeedbackUntilMs = 0L;
    }

    /**
     * Overrides the time source for deterministic tests. Passing {@code null} restores the system clock.
     *
     * @param testClock the clock to use, or {@code null} to restore {@link System#currentTimeMillis()}
     */
    static void setClockForTest(LongSupplier testClock) {
        clock = testClock == null ? System::currentTimeMillis : testClock;
    }

    private static long now() {
        return clock.getAsLong();
    }

    private static void playFeedback(Supplier<SoundEvent> eventSupplier, float volume, float pitch) {
        if (eventSupplier == null) {
            return;
        }
        // Guarded for headless / test environments where no Minecraft client or sound manager exists.
        // The SoundEvent is resolved via the supplier INSIDE the try so that even a SoundEvents
        // class-init failure (registry not bootstrapped under unit tests) is swallowed safely, matching
        // the ReferenceStyle.playUi convention. Passing the SoundEvent directly would trigger that
        // class-init while evaluating the argument, escaping this guard.
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getSoundManager() == null) {
                return;
            }
            SoundEvent event = eventSupplier.get();
            if (event == null) {
                return;
            }
            SoundInstance instance = SimpleSoundInstance.forUI(event, volume, pitch);
            if (instance == null) {
                return;
            }
            mc.getSoundManager().play(instance);
        } catch (Throwable ignored) {
            // Sound is non-essential cosmetic feedback: never let it break feedback logic (e.g. headless tests).
        }
    }
}
