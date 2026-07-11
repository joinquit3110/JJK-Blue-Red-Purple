package net.mcreator.jujutsucraft.addon;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

public final class TechniqueTextBoxClient {
    private static final Map<Integer, ActiveBox> ACTIVE = new HashMap<>();
    private static final List<ExitingBox> EXITING = new ArrayList<>();
    private static final Map<String, TextBoxTexture> TEXTURE_CACHE = new HashMap<>();
    private static final int KIND_LITERAL = 0;
    private static final int PADDING_X = 20;
    private static final int PADDING_Y = 13;
    private static final int LINE_GAP = 3;
    private static final int TEXT_FONT_SIZE = 15;
    private static final int RASTER_SCALE = 3;
    private static final float TEXT_STROKE = 0.0F;
    private static final int BORDER = 1;
    private static final int MAX_TEXT_WIDTH = 170;
    // Minimum box height (pre-raster px). Boxes with only 1-2 lines get the leftover
    // space split evenly into the top (header) and bottom (footer) padding so they
    // don't look cramped.
    private static final int MIN_BOX_HEIGHT = 66;
    private static final long FADE_IN_MS = 85L;
    private static final long FADE_OUT_MS = 160L;
    private static final float ENTRY_SLIDE_PX = 14.0F * RASTER_SCALE;
    private static final float EXIT_SLIDE_PX = 12.0F * RASTER_SCALE;
    private static final long SHAKE_MS = 520L;
    private static final float SHAKE_X_PX = 2.3F * RASTER_SCALE;
    private static final float SHAKE_Y_PX = 0.8F * RASTER_SCALE;
    private static final float WORLD_SCALE = 0.0093F / RASTER_SCALE;
    private static final int DEFAULT_BG = 0xFFFFFFFF;
    private static final int DEFAULT_TEXT = 0xFF090909;
    private static final int BORDER_COLOR = 0xFF090909;
    private static java.awt.Font baseFont;
    private static int textureSerial;

    private TechniqueTextBoxClient() {
    }

    public static void show(int entityId, String text, int kind, int durationTicks) {
        show(entityId, text, kind, durationTicks, DEFAULT_BG, DEFAULT_TEXT);
    }

    public static void show(int entityId, String text, int kind, int durationTicks, int bgColor, int textColor) {
        show(entityId, text, kind, durationTicks, bgColor, textColor, 0);
    }

    public static void show(int entityId, String text, int kind, int durationTicks, int bgColor, int textColor, int priority) {
        show(entityId, text, kind, durationTicks, bgColor, textColor, priority, false);
    }

    public static void show(int entityId, String text, int kind, int durationTicks, int bgColor, int textColor,
                            int priority, boolean shake) {
        if (entityId < 0 || text == null) {
            return;
        }
        long now = System.currentTimeMillis();
        ActiveBox current = ACTIVE.get(entityId);
        if (text.isBlank()) {
            if (current == null || priority >= current.priority() || now >= current.endMs()) {
                if (current != null) {
                    startExit(current, now);
                    ACTIVE.remove(entityId);
                }
            }
            return;
        }
        if (current != null && now < current.endMs() && current.priority() > priority) {
            return;
        }
        if (current != null && !sameVisual(current, text, kind, bgColor, textColor, shake)) {
            startExit(current, now);
        }
        long durationMs = Math.max(500L, (long)Math.max(1, durationTicks) * 50L);
        ACTIVE.put(entityId, new ActiveBox(entityId, text, kind, now, durationMs, bgColor, textColor, priority, shake));
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            ACTIVE.clear();
            EXITING.clear();
            return;
        }
        if (mc.options.hideGui) {
            return;
        }
        long now = System.currentTimeMillis();
        renderExiting(event, mc, level, now);
        Iterator<Map.Entry<Integer, ActiveBox>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            ActiveBox box = it.next().getValue();
            if (now >= box.endMs()) {
                it.remove();
                continue;
            }
            Entity entity = level.getEntity(box.entityId);
            if (entity == null || isHiddenFirstPersonSelf(mc, entity) || entity.distanceToSqr(mc.player) > 64.0D * 64.0D) {
                continue;
            }
            renderBox(event, mc, entity, box, now, alpha(box, now), slide(box, now), shakeX(box, now), shakeY(box, now));
        }
    }

    private static void renderExiting(RenderLevelStageEvent event, Minecraft mc, ClientLevel level, long now) {
        Iterator<ExitingBox> it = EXITING.iterator();
        while (it.hasNext()) {
            ExitingBox exiting = it.next();
            long age = now - exiting.exitStartMs();
            if (age >= FADE_OUT_MS) {
                it.remove();
                continue;
            }
            Entity entity = level.getEntity(exiting.box().entityId());
            if (entity == null || isHiddenFirstPersonSelf(mc, entity) || entity.distanceToSqr(mc.player) > 64.0D * 64.0D) {
                continue;
            }
            float progress = smoothStep(Math.min(1.0F, Math.max(0.0F, age / (float)FADE_OUT_MS)));
            float alpha = exiting.startAlpha() * (1.0F - progress);
            float slide = exiting.startSlide() + progress * EXIT_SLIDE_PX;
            ActiveBox box = exiting.box();
            renderBox(event, mc, entity, box, now, alpha, slide, shakeX(box, now), shakeY(box, now));
        }
    }

    private static boolean isHiddenFirstPersonSelf(Minecraft mc, Entity entity) {
        // Hide the local player's own box while in first-person, where the billboard
        // hovers awkwardly in view. Third-person and other entities are unaffected.
        return entity == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    private static void renderBox(RenderLevelStageEvent event, Minecraft mc, Entity entity, ActiveBox box, long now,
                                  float alpha, float slidePx, float shakeX, float shakeY) {
        String resolvedText = box.kind == KIND_LITERAL ? box.text : Component.translatable(box.text).getString();
        TextBoxTexture texture = getOrCreateTexture(resolvedText, box.bgColor(), box.textColor());
        if (texture == null) {
            return;
        }
        int boxWidth = texture.width();
        int boxHeight = texture.height();
        if (alpha <= 0.0F) {
            return;
        }

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        Vec3 pos = entity.getPosition(event.getPartialTick());
        Vec3 view = pos.subtract(camPos);
        Vec3 right = view.cross(new Vec3(0.0D, 1.0D, 0.0D));
        if (right.lengthSqr() < 1.0E-4D) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            right = right.normalize();
        }
        double scaleBias = Math.max(0.0D, entity.getBbWidth() - 0.6D) * 0.25D;
        Vec3 anchor = pos.add(right.scale(1.45D + scaleBias)).add(0.0D, entity.getBbHeight() * 0.72D, 0.0D);

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(anchor.x - camPos.x, anchor.y - camPos.y, anchor.z - camPos.z);
        pose.mulPose(camera.rotation());
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
        pose.scale(WORLD_SCALE, WORLD_SCALE, WORLD_SCALE);
        pose.translate(-boxWidth / 2.0F + shakeX, -boxHeight / 2.0F + slidePx + shakeY, 0.0F);

        Matrix4f matrix = pose.last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture.location());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        drawTexturedRect(matrix, 0, 0, boxWidth, boxHeight);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static TextBoxTexture getOrCreateTexture(String text, int bgColor, int textColor) {
        String resolved = normalizeText(text);
        if (resolved.isBlank()) {
            return null;
        }
        String key = resolved + "|" + bgColor + "|" + textColor;
        TextBoxTexture cached = TEXTURE_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        TextBoxTexture created = createTexture(resolved, bgColor, textColor);
        if (created != null) {
            TEXTURE_CACHE.put(key, created);
        }
        return created;
    }

    private static TextBoxTexture createTexture(String text, int bgColor, int textColor) {
        int paddingX = PADDING_X * RASTER_SCALE;
        int paddingY = PADDING_Y * RASTER_SCALE;
        int lineGap = LINE_GAP * RASTER_SCALE;
        int border = Math.max(1, BORDER * RASTER_SCALE);
        java.awt.Font font = getTextFont();
        BufferedImage measureImage = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D measureGraphics = measureImage.createGraphics();
        configureGraphics(measureGraphics);
        measureGraphics.setFont(font);
        FontMetrics metrics = measureGraphics.getFontMetrics();
        List<String> lines = splitWords(metrics, text);
        if (lines.isEmpty()) {
            measureGraphics.dispose();
            return null;
        }
        int textWidth = 0;
        for (String line : lines) {
            textWidth = Math.max(textWidth, metrics.stringWidth(line));
        }
        int lineHeight = metrics.getHeight();
        int textHeight = lines.size() * lineHeight + Math.max(0, lines.size() - 1) * lineGap;
        int boxWidth = textWidth + paddingX * 2;
        int minBoxHeight = MIN_BOX_HEIGHT * RASTER_SCALE;
        int boxHeight = Math.max(minBoxHeight, textHeight + paddingY * 2);
        // Distribute any leftover vertical space evenly into the header/footer so short
        // (1-2 line) boxes keep a comfortable margin instead of looking cramped.
        int topPadding = (boxHeight - textHeight) / 2;

        BufferedImage image = new BufferedImage(boxWidth, boxHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        configureGraphics(graphics);
        graphics.setFont(font);
        graphics.setColor(toAwtColor(BORDER_COLOR));
        graphics.fillRect(0, 0, boxWidth, boxHeight);
        graphics.setColor(toAwtColor(bgColor));
        graphics.fillRect(border, border, boxWidth - border * 2, boxHeight - border * 2);
        graphics.setColor(toAwtColor(textColor));
        BasicStroke stroke = new BasicStroke(TEXT_STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        FontRenderContext frc = graphics.getFontRenderContext();
        int baseline = topPadding + metrics.getAscent();
        for (String line : lines) {
            int x = (boxWidth - metrics.stringWidth(line)) / 2;
            GlyphVector glyphs = font.createGlyphVector(frc, line);
            Rectangle2D bounds = glyphs.getVisualBounds();
            graphics.translate(x - bounds.getX(), baseline);
            if (TEXT_STROKE > 0.0F) {
                graphics.setStroke(stroke);
                graphics.draw(glyphs.getOutline());
            }
            graphics.fill(glyphs.getOutline());
            graphics.translate(-(x - bounds.getX()), -baseline);
            baseline += lineHeight + lineGap;
        }
        graphics.dispose();
        measureGraphics.dispose();

        NativeImage nativeImage = new NativeImage(NativeImage.Format.RGBA, boxWidth, boxHeight, false);
        for (int y = 0; y < boxHeight; y++) {
            for (int x = 0; x < boxWidth; x++) {
                nativeImage.setPixelRGBA(x, y, packABGR(image.getRGB(x, y)));
            }
        }
        ResourceLocation location = new ResourceLocation("jjkblueredpurple", "dynamic/textbox/" + textureSerial++);
        Minecraft.getInstance().getTextureManager().register(location, (AbstractTexture)new DynamicTexture(nativeImage));
        return new TextBoxTexture(location, boxWidth, boxHeight);
    }

    private static List<String> splitWords(FontMetrics metrics, String text) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.trim().split("\\R")) {
            List<String> paragraphLines = new ArrayList<>();
            Arrays.stream(paragraph.trim().split("\\s+"))
                    .filter(word -> !word.isBlank())
                    .forEach(word -> appendWordLines(metrics, paragraphLines, word));
            lines.addAll(paragraphLines);
        }
        return lines;
    }

    private static void appendWordLines(FontMetrics metrics, List<String> lines, String word) {
        int maxTextWidth = MAX_TEXT_WIDTH * RASTER_SCALE;
        if (metrics.stringWidth(word) <= maxTextWidth) {
            lines.add(word);
            return;
        }
        StringBuilder part = new StringBuilder();
        for (int i = 0; i < word.length(); i++) {
            part.append(word.charAt(i));
            if (metrics.stringWidth(part.toString()) > maxTextWidth && part.length() > 1) {
                part.deleteCharAt(part.length() - 1);
                lines.add(part.toString());
                part.setLength(0);
                part.append(word.charAt(i));
            }
        }
        if (part.length() > 0) {
            lines.add(part.toString());
        }
    }

    private static void drawTexturedRect(Matrix4f matrix, float x1, float y1, float x2, float y2) {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        builder.vertex(matrix, x1, y2, 0.0F).uv(0.0F, 1.0F).endVertex();
        builder.vertex(matrix, x2, y2, 0.0F).uv(1.0F, 1.0F).endVertex();
        builder.vertex(matrix, x2, y1, 0.0F).uv(1.0F, 0.0F).endVertex();
        builder.vertex(matrix, x1, y1, 0.0F).uv(0.0F, 0.0F).endVertex();
        BufferUploader.drawWithShader(builder.end());
    }

    private static void configureGraphics(Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
    }

    private static java.awt.Font getTextFont() {
        if (baseFont == null) {
            try (InputStream in = TechniqueTextBoxClient.class.getClassLoader().getResourceAsStream("assets/jjkblueredpurple/font/new_font.ttf")) {
                if (in != null) {
                    baseFont = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, in);
                }
            } catch (FontFormatException | IOException ignored) {
            }
            if (baseFont == null) {
                baseFont = new java.awt.Font("SansSerif", java.awt.Font.BOLD, TEXT_FONT_SIZE);
            }
        }
        return baseFont.deriveFont(java.awt.Font.PLAIN, (float)(TEXT_FONT_SIZE * RASTER_SCALE));
    }

    private static String normalizeText(String text) {
        return text == null ? "" : text.toUpperCase(Locale.ROOT).trim();
    }

    private static Color toAwtColor(int argb) {
        return new Color(argb, true);
    }

    private static int packABGR(int argb) {
        int a = argb >>> 24 & 0xFF;
        int r = argb >>> 16 & 0xFF;
        int g = argb >>> 8 & 0xFF;
        int b = argb & 0xFF;
        return (a & 0xFF) << 24 | (b & 0xFF) << 16 | (g & 0xFF) << 8 | r & 0xFF;
    }

    private static float alpha(ActiveBox box, long now) {
        long age = now - box.startMs;
        long remaining = box.endMs() - now;
        float in = smoothStep(Math.min(1.0F, age / (float)FADE_IN_MS));
        float out = smoothStep(Math.min(1.0F, Math.max(0.0F, remaining / (float)FADE_OUT_MS)));
        return Math.max(0.0F, Math.min(in, out));
    }

    private static float slide(ActiveBox box, long now) {
        long age = now - box.startMs;
        long remaining = box.endMs() - now;
        float entryProgress = smoothStep(Math.min(1.0F, age / (float)FADE_IN_MS));
        float exitProgress = 1.0F - smoothStep(Math.min(1.0F, Math.max(0.0F, remaining / (float)FADE_OUT_MS)));
        return (1.0F - entryProgress) * ENTRY_SLIDE_PX + exitProgress * EXIT_SLIDE_PX;
    }

    private static void startExit(ActiveBox box, long now) {
        float startAlpha = alpha(box, now);
        if (startAlpha <= 0.0F) {
            return;
        }
        EXITING.add(new ExitingBox(box, now, startAlpha, slide(box, now)));
    }

    private static boolean sameVisual(ActiveBox current, String text, int kind, int bgColor, int textColor, boolean shake) {
        return current.kind() == (kind == 1 ? 1 : 0)
                && current.text().equals(text)
                && current.bgColor() == bgColor
                && current.textColor() == textColor
                && current.shake() == shake;
    }

    private static float shakeX(ActiveBox box, long now) {
        if (!box.shake()) {
            return 0.0F;
        }
        long age = now - box.startMs();
        if (age < 0L || age > SHAKE_MS) {
            return 0.0F;
        }
        float decay = 1.0F - smoothStep(age / (float)SHAKE_MS);
        return (float)Math.sin(age * 0.095D) * SHAKE_X_PX * decay;
    }

    private static float shakeY(ActiveBox box, long now) {
        if (!box.shake()) {
            return 0.0F;
        }
        long age = now - box.startMs();
        if (age < 0L || age > SHAKE_MS) {
            return 0.0F;
        }
        float decay = 1.0F - smoothStep(age / (float)SHAKE_MS);
        return (float)Math.sin(age * 0.145D + 1.6D) * SHAKE_Y_PX * decay;
    }

    private static float smoothStep(float t) {
        float x = Math.max(0.0F, Math.min(1.0F, t));
        return x * x * (3.0F - 2.0F * x);
    }

    private record ActiveBox(int entityId, String text, int kind, long startMs, long durationMs, int bgColor,
                             int textColor, int priority, boolean shake) {
        long endMs() {
            return startMs + durationMs;
        }
    }

    private record ExitingBox(ActiveBox box, long exitStartMs, float startAlpha, float startSlide) {
    }

    private record TextBoxTexture(ResourceLocation location, int width, int height) {
    }
}
