package net.mcreator.jujutsucraft.addon;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Client-side runtime state for the Piercing Blood Normal_Variant aiming zoom (Requirements 8.3, 8.5).
 *
 * <p>The server sends a {@code PiercingBloodFovPacket} that calls {@link #setZoom(float)} when the
 * Normal_Variant begins for a player caster and {@link #clear()} when it ends. This singleton holds a
 * target zoom multiplier plus a smoothed current value so the FOV eases in on activation and eases back
 * to the default (1.0) on deactivation rather than snapping. The current value is advanced once per
 * client tick from {@code ClientEvents.onClientTick} (wired in task 10.3).</p>
 *
 * <p>The {@link ComputeFovModifierEvent} handler ({@link #onComputeFovModifier}) applies the smoothed
 * zoom to the local player while active and restores the default modifier once the ease-out completes.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class PiercingBloodFovClientState {
    /** Default (un-zoomed) FOV modifier multiplier. */
    private static final float DEFAULT_ZOOM = 1.0f;
    /** Narrowest allowed aiming zoom, guards against a degenerate/zero modifier from the server. */
    private static final float MIN_ZOOM = 0.05f;
    /** Per-tick smoothing factor used to ease the current zoom toward the target. */
    private static final float SMOOTHING = 0.35f;
    /** Distance from a target below which the smoothed value snaps to avoid an endless tail. */
    private static final float SNAP_EPSILON = 1.0e-3f;

    /** True while the zoom is requested (set by the server packet), false once a clear is requested. */
    private static boolean active;
    /** The requested aiming zoom multiplier while active; 1.0 while easing back out. */
    private static float targetZoom = DEFAULT_ZOOM;
    /** The smoothed multiplier actually applied to the FOV modifier this frame. */
    private static float currentZoom = DEFAULT_ZOOM;

    private PiercingBloodFovClientState() {
    }

    /**
     * Requests the aiming zoom. Called from the client-bound FOV packet when the Normal_Variant begins.
     *
     * @param zoom the target FOV modifier multiplier (values below 1.0 zoom in); clamped to a sane range
     */
    public static void setZoom(float zoom) {
        active = true;
        targetZoom = Mth.clamp(zoom, MIN_ZOOM, DEFAULT_ZOOM);
    }

    /**
     * Requests a return to the default FOV. Called from the client-bound FOV packet when the
     * Normal_Variant ends. The smoothed value eases back to {@link #DEFAULT_ZOOM} before the state
     * reports itself inactive (Requirement 8.5).
     */
    public static void clear() {
        active = false;
        targetZoom = DEFAULT_ZOOM;
    }

    /** Advances the smoothed zoom toward its target. Ticked once per client tick from {@code ClientEvents}. */
    public static void clientTick() {
        currentZoom = Mth.lerp(SMOOTHING, currentZoom, targetZoom);
        if (Math.abs(currentZoom - targetZoom) <= SNAP_EPSILON) {
            currentZoom = targetZoom;
        }
    }

    /**
     * @return true while the zoom is requested or the ease-out has not yet fully restored the default,
     *         so the FOV handler keeps applying the interpolated modifier until it settles.
     */
    public static boolean isActive() {
        return active || Math.abs(currentZoom - DEFAULT_ZOOM) > SNAP_EPSILON;
    }

    /**
     * Applies the current smoothed zoom to the base FOV modifier supplied by the event, composing with
     * any other modifiers (sprint, speed, etc.) rather than overriding them.
     *
     * @param baseModifier the FOV modifier computed before this handler runs
     * @return the adjusted FOV modifier
     */
    public static float currentModifier(float baseModifier) {
        return baseModifier * currentZoom;
    }

    /**
     * Forge client event: while the aiming zoom is active for the local player, reduces the FOV modifier
     * to the smoothed aiming level (Requirement 8.3) and restores the default once the ease-out settles
     * (Requirement 8.5). Registration on the Forge client bus is performed in task 10.3.
     */
    @SubscribeEvent
    public static void onComputeFovModifier(ComputeFovModifierEvent event) {
        if (!isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || event.getPlayer() != mc.player) {
            return;
        }
        event.setNewFovModifier(currentModifier(event.getFovModifier()));
    }
}
