package net.mcreator.jujutsucraft.addon.tenshadows.client;

import net.mcreator.jujutsucraft.addon.tenshadows.entity.ox.OxEntity;
import net.mcreator.jujutsucraft.addon.ui.ReferenceStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

@OnlyIn(Dist.CLIENT)
public final class OxMomentumHudOverlay implements IGuiOverlay {
    public static final OxMomentumHudOverlay INSTANCE = new OxMomentumHudOverlay();
    public static final String OVERLAY_ID = "ox_momentum";

    private static final int PANEL_H = 18;
    private static final int MIN_PANEL_W = 76;
    private static final int SCREEN_MARGIN = 4;

    private int trackedEntityId = -1;
    private float displayedMultiplier = 1.0F;
    private float lastMultiplier = 1.0F;
    private float gainFlash;
    private float lossFlash;
    private long lastRenderNanos;

    private OxMomentumHudOverlay() {
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics gfx, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui
                || !(mc.player.getVehicle() instanceof OxEntity ox)
                || ox.constructMode() != OxEntity.MODE_RIDE) {
            reset();
            return;
        }

        float multiplier = Math.max(OxMomentumDisplay.MIN_MULTIPLIER, ox.getDamageMultiplier());
        int trend = ox.getMomentumTrend();
        updateAnimation(ox.getId(), multiplier);

        Font font = mc.font;
        String value = OxMomentumDisplay.formatPercent(ox.getDamageMultiplierPercent())
                + OxMomentumDisplay.trendSuffix(trend);
        int desiredW = Math.max(MIN_PANEL_W, font.width(value) + 28);
        int panelW = Math.min(Math.max(1, screenWidth - SCREEN_MARGIN * 2), desiredW);
        int x = (screenWidth - panelW) / 2;
        int y = Math.max(SCREEN_MARGIN, screenHeight - 75);

        double time = (mc.level.getGameTime() + partialTick) * 0.18D;
        if (lossFlash > 0.0F) {
            int shake = Math.round((float)Math.sin(time * 8.0D) * lossFlash * 1.6F);
            x = Math.max(0, Math.min(screenWidth - panelW, x + shake));
        }

        int accent = accentColor(multiplier, trend);
        drawPanel(gfx, x, y, panelW, accent, time);

        int valueX = x + (panelW - font.width(value)) / 2;
        gfx.drawString(font, value, valueX + 1, y + 5, ReferenceStyle.argb(145, 0x000000), false);
        gfx.drawString(font, value, valueX, y + 4, ReferenceStyle.argb(255, accent), false);

        int railX = x + 7;
        int railW = Math.max(0, panelW - 14);
        drawUnboundedRail(gfx, railX, y + PANEL_H - 4, railW, displayedMultiplier, accent, trend, time);
    }

    private void updateAnimation(int entityId, float multiplier) {
        long now = System.nanoTime();
        if (trackedEntityId != entityId || lastRenderNanos == 0L) {
            trackedEntityId = entityId;
            displayedMultiplier = multiplier;
            lastMultiplier = multiplier;
            gainFlash = 0.0F;
            lossFlash = 0.0F;
            lastRenderNanos = now;
            return;
        }

        float elapsed = Math.min(0.1F, Math.max(0.0F, (now - lastRenderNanos) / 1_000_000_000.0F));
        lastRenderNanos = now;
        float smoothing = 1.0F - (float)Math.exp(-elapsed * 13.0F);
        displayedMultiplier += (multiplier - displayedMultiplier) * smoothing;

        if (multiplier < lastMultiplier - 0.004F) {
            lossFlash = 1.0F;
        } else if (multiplier > lastMultiplier + 0.001F) {
            gainFlash = Math.min(1.0F, gainFlash + 0.35F);
        }
        lastMultiplier = multiplier;
        lossFlash = Math.max(0.0F, lossFlash - elapsed * 3.8F);
        gainFlash = Math.max(0.0F, gainFlash - elapsed * 2.3F);
    }

    private void drawPanel(GuiGraphics gfx, int x, int y, int w, int accent, double time) {
        int glowAlpha = 44 + Math.round(gainFlash * 70.0F + lossFlash * 100.0F);
        gfx.fill(x - 2, y - 1, x + w + 2, y, ReferenceStyle.argb(glowAlpha, accent));
        gfx.fill(x - 2, y + PANEL_H, x + w + 2, y + PANEL_H + 1,
                ReferenceStyle.argb(glowAlpha / 2, accent));
        ReferenceStyle.fillVerticalGradient(gfx, x, y, x + w, y + PANEL_H,
                ReferenceStyle.argb(224, ReferenceStyle.HEADER_TOP),
                ReferenceStyle.argb(218, ReferenceStyle.PANEL_BOTTOM));
        gfx.fill(x, y, x + w, y + 1, ReferenceStyle.argb(175, accent));
        gfx.fill(x, y + PANEL_H - 1, x + w, y + PANEL_H, ReferenceStyle.argb(110, accent));
        gfx.fill(x, y, x + 1, y + PANEL_H, ReferenceStyle.argb(105, ReferenceStyle.BLUE));
        gfx.fill(x + w - 1, y, x + w, y + PANEL_H, ReferenceStyle.argb(105, ReferenceStyle.RED));

        if (gainFlash > 0.0F) {
            int shineX = x + 3 + Math.floorMod((int)Math.floor(time * 13.0D), Math.max(1, w - 12));
            gfx.fill(shineX, y + 1, Math.min(x + w - 2, shineX + 7), y + 2,
                    ReferenceStyle.argb(Math.round(40.0F + gainFlash * 80.0F), accent));
        }
    }

    private static void drawUnboundedRail(GuiGraphics gfx, int x, int y, int w, float multiplier,
            int accent, int trend, double time) {
        if (w <= 2) {
            return;
        }
        int center = x + w / 2;
        int marker = x + Math.round((w - 1) * OxMomentumDisplay.railPosition(multiplier));
        marker = Math.max(x, Math.min(x + w - 1, marker));

        gfx.fill(x, y, x + w, y + 2, ReferenceStyle.argb(135, 0x020409));
        gfx.fill(x, y, center, y + 1, ReferenceStyle.argb(65, ReferenceStyle.RED));
        gfx.fill(center, y, x + w, y + 1, ReferenceStyle.argb(65, ReferenceStyle.GOLD));
        if (marker < center) {
            gfx.fill(marker, y, center, y + 2, ReferenceStyle.argb(210, ReferenceStyle.RED));
        } else if (marker > center) {
            gfx.fill(center, y, marker + 1, y + 2, ReferenceStyle.argb(210, accent));
        }

        gfx.fill(center, y - 2, center + 1, y + 4, ReferenceStyle.argb(185, ReferenceStyle.TEXT));
        gfx.fill(marker - 1, y - 1, marker + 2, y + 3, ReferenceStyle.argb(240, accent));

        if (trend > 0 && w - (center - x) > 2) {
            int span = Math.max(1, x + w - center - 1);
            for (int i = 0; i < 3; i++) {
                int streak = center + 1 + Math.floorMod((int)Math.floor(time * 9.0D) + i * 11, span);
                gfx.fill(streak, y, Math.min(x + w, streak + 2), y + 1,
                        ReferenceStyle.argb(145, 0xFFF4B0));
            }
        }
    }

    private static int accentColor(float multiplier, int trend) {
        if (trend < 0 || multiplier < 0.995F) {
            return ReferenceStyle.RED;
        }
        if (trend > 0 || multiplier > 1.005F) {
            float growth = Math.min(1.0F, Math.max(0.0F, (multiplier - 1.0F) / 2.0F));
            return ReferenceStyle.blend(ReferenceStyle.GREEN, ReferenceStyle.GOLD, growth);
        }
        return ReferenceStyle.BLUE;
    }

    private void reset() {
        trackedEntityId = -1;
        displayedMultiplier = 1.0F;
        lastMultiplier = 1.0F;
        gainFlash = 0.0F;
        lossFlash = 0.0F;
        lastRenderNanos = 0L;
    }
}
