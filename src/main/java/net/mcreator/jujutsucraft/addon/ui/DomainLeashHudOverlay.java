package net.mcreator.jujutsucraft.addon.ui;

import java.util.Locale;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.ClientPacketHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

@OnlyIn(Dist.CLIENT)
public final class DomainLeashHudOverlay implements IGuiOverlay {
    public static final DomainLeashHudOverlay INSTANCE = new DomainLeashHudOverlay();
    public static final String OVERLAY_ID = "domain_leash";

    private static final long STALE_MS = 700L;
    private static final int BOX_W = 98;
    private static final int BOX_H = 32;
    private static final int MARGIN = 8;

    private DomainLeashHudOverlay() {
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics gfx, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }
        if (!AddonGameRules.clientEnabled(mc.level, AddonGameRules.DOMAIN_MASTERY_ENABLED,
                AddonGameRules.HUD_OVERLAYS_ENABLED, AddonGameRules.DOMAIN_LEASH_HUD_ENABLED)) {
            return;
        }
        if (!ClientPacketHandler.ClientDomainLeashCache.isFresh(STALE_MS)) {
            return;
        }
        int remaining = ClientPacketHandler.ClientDomainLeashCache.estimatedRemainingTicks();
        int max = Math.max(1, ClientPacketHandler.ClientDomainLeashCache.maxTicks);
        if (remaining <= 0) {
            return;
        }

        Font font = mc.font;
        int w = Math.min(BOX_W, Math.max(64, screenWidth - MARGIN * 2));
        int h = Math.min(BOX_H, Math.max(24, screenHeight));
        int x = Math.max(0, Math.min(MARGIN, screenWidth - w));
        int y = Math.max(0, Math.min((screenHeight - h) / 2, screenHeight - h));
        float ratio = Math.max(0.0f, Math.min(1.0f, (float)remaining / (float)max));
        float danger = 1.0f - ratio;
        long now = System.currentTimeMillis();
        float pulse = (float)(Math.sin(now * 0.018D) * 0.5D + 0.5D);
        int shake = remaining <= 20 ? Math.round((float)Math.sin(now * 0.09D) * (1.0f + danger * 2.0f)) : 0;
        x = Math.max(0, Math.min(screenWidth - w, x + shake));

        int accent = ratio > 0.5f
                ? ReferenceStyle.blend(ReferenceStyle.BLUE, ReferenceStyle.GOLD, danger * 1.4f)
                : ReferenceStyle.blend(ReferenceStyle.GOLD, ReferenceStyle.RED, danger);
        float alphaAnim = 0.82f + pulse * 0.18f;
        ReferenceStyle.panel(gfx, x, y, w, h, alphaAnim);

        String label = ClientPacketHandler.ClientDomainLeashCache.form == 2 ? "OPEN" : "INCOMPLETE";
        String time = String.format(Locale.ROOT, "%.1fs", remaining / 20.0f);
        int labelColor = ReferenceStyle.argb(180, ReferenceStyle.TEXT_MID);
        int timeColor = ReferenceStyle.argb(255, accent);
        gfx.drawString(font, ReferenceStyle.fit(font, label, w - 10), x + 6, y + 5, labelColor, false);
        gfx.drawString(font, time, x + w - 6 - font.width(time), y + 5, timeColor, false);

        int barX = x + 6;
        int barY = y + h - 9;
        int barW = Math.max(1, w - 12);
        int fillW = Math.max(1, Math.round(barW * ratio));
        gfx.fill(barX, barY, barX + barW, barY + 3, ReferenceStyle.argb(120, 0x000000));
        gfx.fill(barX, barY, barX + fillW, barY + 3, ReferenceStyle.argb(230, accent));
        gfx.fill(barX, barY, barX + fillW, barY + 1, ReferenceStyle.argb(95, 0xFFFFFF));
        if (remaining <= 20) {
            int glow = ReferenceStyle.argb(80 + (int)(pulse * 90.0f), ReferenceStyle.RED);
            gfx.fill(x - 2, y - 2, x + w + 2, y - 1, glow);
            gfx.fill(x - 2, y + h + 1, x + w + 2, y + h + 2, glow);
        }
    }
}
