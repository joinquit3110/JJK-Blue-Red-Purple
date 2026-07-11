package net.mcreator.jujutsucraft.addon.tenshadows.client;

import java.util.Comparator;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.movement.ElephantVisualState;
import net.mcreator.jujutsucraft.addon.ui.ReferenceStyle;
import net.mcreator.jujutsucraft.entity.MaxElephantEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/** Shows the height-earned damage multiplier while an owned variant Elephant is falling. */
@OnlyIn(Dist.CLIENT)
public final class ElephantImpactHudOverlay implements IGuiOverlay {
    public static final ElephantImpactHudOverlay INSTANCE = new ElephantImpactHudOverlay();
    public static final String OVERLAY_ID = "elephant_impact";

    private float displayed = 1.0F;
    private long lastRenderNanos;

    private ElephantImpactHudOverlay() {
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics gfx, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        MaxElephantEntity elephant = ownedVariant(mc);
        if (mc.player == null || mc.options.hideGui || elephant == null
                || !(elephant instanceof ElephantVisualState visual)) {
            reset();
            return;
        }

        float multiplier = Math.max(1.0F, visual.jjkbrp$getDamageMultiplier());
        smooth(multiplier);
        int percent = Math.max(100, Math.round(multiplier * 100.0F));
        String value = "IMPACT  " + percent + "%";
        Font font = mc.font;
        int width = Math.max(112, font.width(value) + 28);
        int x = (screenWidth - width) / 2;
        int y = Math.max(4, screenHeight - 99);
        int accent = ReferenceStyle.blend(ReferenceStyle.BLUE, ReferenceStyle.GOLD,
                Math.min(1.0F, (displayed - 1.0F) / 2.0F));

        ReferenceStyle.fillVerticalGradient(gfx, x, y, x + width, y + 20,
                ReferenceStyle.argb(224, ReferenceStyle.HEADER_TOP),
                ReferenceStyle.argb(218, ReferenceStyle.PANEL_BOTTOM));
        gfx.fill(x, y, x + width, y + 1, ReferenceStyle.argb(210, accent));
        gfx.fill(x, y + 19, x + width, y + 20, ReferenceStyle.argb(125, accent));
        int textX = x + (width - font.width(value)) / 2;
        gfx.drawString(font, value, textX + 1, y + 5,
                ReferenceStyle.argb(150, 0x000000), false);
        gfx.drawString(font, value, textX, y + 4,
                ReferenceStyle.argb(255, accent), false);

        int railX = x + 8;
        int railW = width - 16;
        float railProgress = 1.0F - (float)Math.exp(-Math.max(0.0F, displayed - 1.0F) / 2.0F);
        int fill = Math.round(railW * railProgress);
        gfx.fill(railX, y + 16, railX + railW, y + 18, ReferenceStyle.argb(150, 0x020409));
        if (fill > 0) {
            gfx.fill(railX, y + 16, railX + fill, y + 18, ReferenceStyle.argb(235, accent));
        }
    }

    private static MaxElephantEntity ownedVariant(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return null;
        }
        return mc.level.getEntitiesOfClass(MaxElephantEntity.class,
                        mc.player.getBoundingBox().inflate(96.0D), entity ->
                                entity instanceof ElephantVisualState visual
                                        && visual.jjkbrp$getMode() != 0
                                        && visual.jjkbrp$getOwnerEntityId() == mc.player.getId()
                                        && (!visual.jjkbrp$hasLanded() || visual.jjkbrp$getLandedAge() < 10))
                .stream().min(Comparator.comparingDouble(mc.player::distanceToSqr)).orElse(null);
    }

    private void smooth(float target) {
        long now = System.nanoTime();
        if (lastRenderNanos == 0L) {
            displayed = target;
        } else {
            float elapsed = Math.min(0.1F, (now - lastRenderNanos) / 1_000_000_000.0F);
            displayed += (target - displayed) * (1.0F - (float)Math.exp(-elapsed * 12.0F));
        }
        lastRenderNanos = now;
    }

    private void reset() {
        displayed = 1.0F;
        lastRenderNanos = 0L;
    }
}
