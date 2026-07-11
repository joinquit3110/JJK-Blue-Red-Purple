package net.mcreator.jujutsucraft.addon.ui;

/**
 * Pure responsive-layout helpers for martial UI screens and HUD overlays.
 *
 * <p>This class is intentionally free of any Minecraft / {@code GuiGraphics} dependency so that its
 * approach used by {@code DomainMasteryScreen.computeResponsiveLayout}: a panel is scaled relative to
 * the available screen, clamped to a minimum size, centered, and finally clamped so it always stays
 * fully inside the viewport.</p>
 */
public final class UiLayout {

    private UiLayout() {
    }

    /** A computed, centered and screen-clamped panel rectangle. */
    public record PanelRect(int x, int y, int w, int h) {
    }

    /**
     * Computes a responsive panel rectangle.
     *
     * <p>The panel is scaled by {@code min(screenW/baseW, screenH/baseH)} (never enlarged beyond its
     * base size), clamped to {@code [minW, minH]}, centered on screen, and finally clamped so the
     * returned rectangle is always fully contained: {@code 0 <= x}, {@code 0 <= y},
     * {@code x + w <= screenW} and {@code y + h <= screenH}.</p>
     *
     * @param screenW current screen width
     * @param screenH current screen height
     * @param baseW   the design (unscaled) panel width
     * @param baseH   the design (unscaled) panel height
     * @param minW    minimum allowed panel width
     * @param minH    minimum allowed panel height
     * @return a centered, containment-guaranteed {@link PanelRect}
     */
    public static PanelRect responsivePanel(int screenW, int screenH, int baseW, int baseH,
                                            int minW, int minH) {
        int safeScreenW = Math.max(0, screenW);
        int safeScreenH = Math.max(0, screenH);
        int safeBaseW = Math.max(1, baseW);
        int safeBaseH = Math.max(1, baseH);

        // Scale relative to the available screen, mirroring computeResponsiveLayout; never upscale.
        float scale = Math.min(1.0f, Math.min((float) safeScreenW / (float) safeBaseW,
                (float) safeScreenH / (float) safeBaseH));

        int w = Math.max(Math.max(0, minW), (int) ((float) safeBaseW * scale));
        int h = Math.max(Math.max(0, minH), (int) ((float) safeBaseH * scale));

        // Guarantee the panel can never exceed the viewport, even when the minimum is larger.
        w = Math.min(w, safeScreenW);
        h = Math.min(h, safeScreenH);

        // Center then clamp into [0, screen] so containment always holds.
        int x = clamp((safeScreenW - w) / 2, 0, safeScreenW - w);
        int y = clamp((safeScreenH - h) / 2, 0, safeScreenH - h);

        return new PanelRect(x, y, w, h);
    }

    /**
     * Anchors a HUD element to the center-right of the screen.
     *
     * <p>The right edge is anchored {@code margin} pixels from the screen's right edge
     * ({@code x = screenW - w - margin}) and the element is vertically centered. Inputs are clamped so
     * the returned rectangle is always contained: {@code x >= 0}, {@code x + w + margin <= screenW},
     * {@code 0 <= y} and {@code y + h <= screenH}.</p>
     *
     * @param screenW current screen width
     * @param screenH current screen height
     * @param w       element width
     * @param h       element height
     * @param margin  gap between the element's right edge and the screen's right edge
     * @return a center-right anchored, containment-guaranteed {@link PanelRect}
     */
    public static PanelRect anchorCenterRight(int screenW, int screenH, int w, int h, int margin) {
        int safeScreenW = Math.max(0, screenW);
        int safeScreenH = Math.max(0, screenH);

        int clampedW = clamp(w, 0, safeScreenW);
        int clampedH = clamp(h, 0, safeScreenH);
        // Clamp margin so the right-anchored x can never go negative.
        int clampedMargin = clamp(margin, 0, safeScreenW - clampedW);

        int x = safeScreenW - clampedW - clampedMargin;
        int y = clamp((safeScreenH - clampedH) / 2, 0, safeScreenH - clampedH);

        return new PanelRect(x, y, clampedW, clampedH);
    }

    private static int clamp(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
