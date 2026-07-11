package net.mcreator.jujutsucraft.addon.tenshadows.client;

import net.mcreator.jujutsucraft.addon.tenshadows.net.ToadJumpChargeClientState;
import net.mcreator.jujutsucraft.addon.ui.ReferenceStyle;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Compact horse-style power rail shown only while Space is charging a ridden Toad leap. */
@Mod.EventBusSubscriber(modid = "jjkblueredpurple", value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ToadJumpChargeHudOverlay implements IGuiOverlay {
    public static final ToadJumpChargeHudOverlay INSTANCE = new ToadJumpChargeHudOverlay();
    public static final String OVERLAY_ID = "toad_jump_charge";
    private static final int WIDTH = 92;
    private static final int HEIGHT = 14;

    private ToadJumpChargeHudOverlay() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll(OVERLAY_ID, INSTANCE);
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick,
                       int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui
                || !(minecraft.player.getVehicle() instanceof ToadEntity)) {
            ToadJumpChargeClientState.reset();
            return;
        }
        int percent = ToadJumpChargeClientState.percent();
        if (percent <= 0) {
            return;
        }

        int x = (screenWidth - WIDTH) / 2;
        int y = Math.max(4, screenHeight - 71);
        int accent = ReferenceStyle.blend(ReferenceStyle.BLUE, ReferenceStyle.GOLD,
                percent / 100.0F);
        ReferenceStyle.fillVerticalGradient(graphics, x, y, x + WIDTH, y + HEIGHT,
                ReferenceStyle.argb(218, ReferenceStyle.HEADER_TOP),
                ReferenceStyle.argb(210, ReferenceStyle.PANEL_BOTTOM));
        graphics.fill(x, y, x + WIDTH, y + 1, ReferenceStyle.argb(190, accent));

        Font font = minecraft.font;
        String label = ToadJumpChargeDisplay.label(percent);
        graphics.drawString(font, label, x + (WIDTH - font.width(label)) / 2, y + 2,
                ReferenceStyle.argb(245, ReferenceStyle.TEXT), false);

        int railX = x + 4;
        int railY = y + HEIGHT - 4;
        int railWidth = WIDTH - 8;
        graphics.fill(railX, railY, railX + railWidth, railY + 2,
                ReferenceStyle.argb(170, 0x03070D));
        int fill = ToadJumpChargeDisplay.filledWidth(railWidth, percent);
        graphics.fill(railX, railY, railX + fill, railY + 2,
                ReferenceStyle.argb(235, accent));
        if (percent == 100) {
            graphics.fill(railX, railY - 1, railX + railWidth, railY,
                    ReferenceStyle.argb(150, ReferenceStyle.GOLD));
        }
    }
}
