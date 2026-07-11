package net.mcreator.jujutsucraft.addon.yuta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class RikaStorageVisualClient {
    private static final int OPEN_TICKS = 39;
    private static final int CLOSE_TICKS = 20;
    private static final int OPEN_CONTENT_START_TICKS = 24;
    private static final int OPEN_CONTENT_END_TICKS = 34;
    private static final int CLOSE_CONTENT_END_TICKS = 10;
    private static final int PAGE_TICKS = 18;
    private static final int RETRIEVE_TICKS = 34;
    private static final Map<Integer, Entry> ACTIVE = new ConcurrentHashMap<>();

    private RikaStorageVisualClient() {
    }

    public static void show(int entityId, int mode, int pageStart, int totalTools, int selectedSlot, long seed, List<ItemStack> tools) {
        if (!enabled()) {
            ACTIVE.remove(entityId);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level != null ? mc.level.getGameTime() : 0L;
        Entry previous = ACTIVE.get(entityId);
        boolean stillOpening = previous != null
                && previous.fromClosed
                && previous.mode != RikaStorageVisualPacket.MODE_CLOSE
                && now - previous.startTick < OPEN_TICKS;
        long startTick = stillOpening ? previous.startTick : now;
        boolean fromClosed = previous == null || previous.mode == RikaStorageVisualPacket.MODE_CLOSE || stillOpening
                || openProgress(entityId, 0.0F) <= 0.05F;
        List<ItemStack> visibleTools = copyTools(tools);
        if (mode == RikaStorageVisualPacket.MODE_CLOSE && visibleTools.isEmpty() && previous != null) {
            visibleTools = previous.tools;
        }
        List<ItemStack> previousTools = previous != null && (isPageMode(mode) || mode == RikaStorageVisualPacket.MODE_RETRIEVE)
                ? previous.tools : List.of();
        ACTIVE.put(entityId, new Entry(startTick, mode, pageStart, totalTools, selectedSlot, seed, visibleTools, previousTools, fromClosed));
    }

    public static float openProgress(int entityId, float partialTick) {
        if (!enabled()) {
            ACTIVE.clear();
            return 0.0F;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return 0.0F;
        }
        Entry entry = ACTIVE.get(entityId);
        if (entry == null) {
            return 0.0F;
        }
        float age = (mc.level.getGameTime() - entry.startTick) + partialTick;
        if (entry.mode == RikaStorageVisualPacket.MODE_CLOSE) {
            if (age >= CLOSE_TICKS) {
                ACTIVE.remove(entityId);
                return 0.0F;
            }
            return smooth(1.0F - age / CLOSE_TICKS);
        }
        if (entry.fromClosed && age < OPEN_TICKS) {
            return smooth(age / OPEN_TICKS);
        }
        return 1.0F;
    }

    public static boolean active(int entityId, float partialTick) {
        return openProgress(entityId, partialTick) > 0.001F;
    }

    public static boolean holdOpenPose(int entityId, float partialTick) {
        if (!enabled()) {
            ACTIVE.clear();
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return false;
        }
        Entry entry = ACTIVE.get(entityId);
        if (entry == null || entry.mode == RikaStorageVisualPacket.MODE_CLOSE) {
            return false;
        }
        float age = (mc.level.getGameTime() - entry.startTick) + partialTick;
        return !entry.fromClosed || age >= OPEN_TICKS;
    }

    private static boolean enabled() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null || AddonGameRules.clientEnabled(mc.level,
                AddonGameRules.YUTA_COPY_SYSTEM_ENABLED,
                AddonGameRules.RIKA_CURSED_TOOL_STORAGE_ENABLED);
    }

    public static float chainSwayDegrees(int entityId, String boneName, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        long tick = mc.level != null ? mc.level.getGameTime() : 0L;
        Entry entry = ACTIVE.get(entityId);
        long seed = entry != null ? entry.seed : entityId * 31L;
        int hash = boneName != null ? boneName.hashCode() : 0;
        double t = (tick + partialTick) * 0.32D + (hash * 0.013D) + (seed & 31L);
        return (float)(Math.sin(t) * 11.0D + Math.sin(t * 0.47D + hash) * 4.0D);
    }

    public static float chainDropProgress(int entityId, float partialTick) {
        return contentProgress(entityId, partialTick);
    }

    public static float itemScale(int entityId, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Entry entry = ACTIVE.get(entityId);
        if (mc.level == null || entry == null) {
            return 0.0F;
        }
        return contentProgress(entityId, partialTick);
    }

    public static float itemLiftOffset(int entityId, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Entry entry = ACTIVE.get(entityId);
        if (mc.level == null || entry == null) {
            return 0.0F;
        }
        return 0.55F * (1.0F - contentProgress(entityId, partialTick));
    }

    public static float pageSlideOffset(int entityId, float partialTick) {
        return 0.0F;
    }

    public static boolean pageTransition(int entityId, float partialTick) {
        Entry entry = ACTIVE.get(entityId);
        return entry != null && isPageMode(entry.mode) && pageProgress(entityId, partialTick) < 0.999F;
    }

    public static int pageDirection(int entityId) {
        Entry entry = ACTIVE.get(entityId);
        if (entry == null) {
            return 0;
        }
        if (entry.mode == RikaStorageVisualPacket.MODE_PAGE_LEFT) {
            return -1;
        }
        if (entry.mode == RikaStorageVisualPacket.MODE_PAGE_RIGHT) {
            return 1;
        }
        return 0;
    }

    public static float pageProgress(int entityId, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Entry entry = ACTIVE.get(entityId);
        if (mc.level == null || entry == null) {
            return 0.0F;
        }
        if (!isPageMode(entry.mode)) {
            return 1.0F;
        }
        float age = (mc.level.getGameTime() - entry.startTick) + partialTick;
        return smooth(Math.min(1.0F, age / PAGE_TICKS));
    }

    public static float pageOutgoingProgress(int entityId, float partialTick) {
        float page = pageProgress(entityId, partialTick);
        return smooth(Math.min(1.0F, page / 0.48F));
    }

    public static float pageIncomingProgress(int entityId, float partialTick) {
        float page = pageProgress(entityId, partialTick);
        return smooth(Math.max(0.0F, Math.min(1.0F, (page - 0.52F) / 0.48F)));
    }

    public static float pageSpinDegrees(int entityId, float progress) {
        int direction = pageDirection(entityId);
        if (direction == 0) {
            direction = 1;
        }
        return direction * progress * 360.0F;
    }

    public static ItemStack tool(int entityId, int slot) {
        Entry entry = ACTIVE.get(entityId);
        if (entry == null || slot < 0 || slot >= entry.tools.size()) {
            return ItemStack.EMPTY;
        }
        if (entry.mode == RikaStorageVisualPacket.MODE_RETRIEVE && entry.selectedSlot == slot) {
            return ItemStack.EMPTY;
        }
        return entry.tools.get(slot);
    }

    public static ItemStack retrievingTool(int entityId, int slot, float partialTick) {
        Entry entry = ACTIVE.get(entityId);
        if (entry == null || entry.mode != RikaStorageVisualPacket.MODE_RETRIEVE
                || slot < 0 || entry.selectedSlot != slot || retrieveProgress(entityId, partialTick) >= 0.999F) {
            return ItemStack.EMPTY;
        }
        if (slot < entry.previousTools.size() && !entry.previousTools.get(slot).isEmpty()) {
            return entry.previousTools.get(slot);
        }
        if (slot < entry.tools.size()) {
            return entry.tools.get(slot);
        }
        return ItemStack.EMPTY;
    }

    public static ItemStack previousTool(int entityId, int slot) {
        Entry entry = ACTIVE.get(entityId);
        if (entry == null || slot < 0 || slot >= entry.previousTools.size()) {
            return ItemStack.EMPTY;
        }
        return entry.previousTools.get(slot);
    }

    public static int toolCount(int entityId) {
        Entry entry = ACTIVE.get(entityId);
        return entry == null ? 0 : entry.tools.size();
    }

    /**
     * Slot (relative to the current page) that is currently selected and should glow.
     * Returns -1 when nothing is selected or the storage is not tracked.
     */
    public static int selectedSlot(int entityId) {
        Entry entry = ACTIVE.get(entityId);
        return entry == null ? -1 : entry.selectedSlot;
    }

    public static boolean isSelected(int entityId, int slot) {
        Entry entry = ACTIVE.get(entityId);
        return entry != null && slot >= 0 && entry.selectedSlot == slot;
    }

    /**
     * Soft 0..1 pulse used to breathe the selected item's scale/glow. Independent of item shape
     * so oversized tools (katana) and tiny tools (knife) share the same highlight rhythm.
     */
    public static float selectionPulse(int entityId, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        long tick = mc.level != null ? mc.level.getGameTime() : 0L;
        double t = (tick + partialTick) * 0.22D + (entityId * 0.017D);
        return (float)(0.5D + 0.5D * Math.sin(t));
    }

    /**
     * Extra multiplicative scale applied to the currently selected tool so it visually pops
     * out from its neighbours with a gentle breathing pulse. Non-selected slots return 1.0.
     */
    public static float selectionScaleBoost(int entityId, int slot, float partialTick) {
        if (!isSelected(entityId, slot)) {
            return 1.0F;
        }
        return 1.22F + selectionPulse(entityId, partialTick) * 0.08F;
    }

    /**
     * Forward (towards the viewer / away from Rika's chest) offset in blocks for the selected
     * tool so it lifts out in front of its neighbours instead of overlapping them. Non-selected
     * slots return 0. A gentle pulse rides on top of a fixed base push.
     */
    public static float selectionForwardOffset(int entityId, int slot, float partialTick) {
        if (!isSelected(entityId, slot)) {
            return 0.0F;
        }
        return 0.14F + selectionPulse(entityId, partialTick) * 0.035F;
    }

    public static float retrieveForwardOffset(int entityId, int slot, float partialTick) {
        Entry entry = ACTIVE.get(entityId);
        if (entry == null || entry.mode != RikaStorageVisualPacket.MODE_RETRIEVE || entry.selectedSlot != slot) {
            return 0.0F;
        }
        float progress = retrieveProgress(entityId, partialTick);
        return 0.10F + progress * 0.64F;
    }

    public static float retrieveVerticalOffset(int entityId, int slot, float partialTick) {
        Entry entry = ACTIVE.get(entityId);
        if (entry == null || entry.mode != RikaStorageVisualPacket.MODE_RETRIEVE || entry.selectedSlot != slot) {
            return 0.0F;
        }
        float progress = retrieveProgress(entityId, partialTick);
        return (float)Math.sin(progress * Math.PI) * 0.10F - progress * 0.16F;
    }

    public static float retrieveScaleMultiplier(int entityId, int slot, float partialTick) {
        Entry entry = ACTIVE.get(entityId);
        if (entry == null || entry.mode != RikaStorageVisualPacket.MODE_RETRIEVE || entry.selectedSlot != slot) {
            return 1.0F;
        }
        float progress = retrieveProgress(entityId, partialTick);
        float fade = 1.0F - smooth((progress - 0.86F) / 0.14F);
        return Math.max(0.0F, fade) * (0.72F - progress * 0.12F);
    }

    /**
     * Fullbright packed light for the selected tool so it stays readable in the dark; other
     * tools fall back to the light value supplied by the renderer.
     */
    public static int itemPackedLight(int entityId, int slot, int packedLight) {
        return isSelected(entityId, slot) ? 0x00F000F0 : packedLight;
    }

    private static List<ItemStack> copyTools(List<ItemStack> tools) {
        if (tools == null || tools.isEmpty()) {
            return List.of();
        }
        // Fixed-slot model: keep empty slots as ItemStack.EMPTY placeholders so slot 0/1/2 stay
        // positionally aligned. Filtering empties here would shift the remaining tools and break
        // the glow/selection index that the server sends.
        List<ItemStack> copy = new ArrayList<>(Math.min(3, tools.size()));
        for (int i = 0; i < tools.size() && i < 3; i++) {
            ItemStack stack = tools.get(i);
            copy.add(stack == null ? ItemStack.EMPTY : stack.copy());
        }
        return List.copyOf(copy);
    }

    private static float smooth(float value) {
        float clamped = Math.max(0.0F, Math.min(1.0F, value));
        return clamped * clamped * (3.0F - 2.0F * clamped);
    }

    private static float contentProgress(int entityId, float partialTick) {
        if (!enabled()) {
            ACTIVE.clear();
            return 0.0F;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return 0.0F;
        }
        Entry entry = ACTIVE.get(entityId);
        if (entry == null) {
            return 0.0F;
        }
        float age = (mc.level.getGameTime() - entry.startTick) + partialTick;
        if (entry.mode == RikaStorageVisualPacket.MODE_CLOSE) {
            return smooth(1.0F - age / CLOSE_CONTENT_END_TICKS);
        }
        if (entry.fromClosed) {
            return smooth((age - OPEN_CONTENT_START_TICKS) / (OPEN_CONTENT_END_TICKS - OPEN_CONTENT_START_TICKS));
        }
        return openProgress(entityId, partialTick);
    }

    private static boolean isPageMode(int mode) {
        return mode == RikaStorageVisualPacket.MODE_PAGE_LEFT || mode == RikaStorageVisualPacket.MODE_PAGE_RIGHT;
    }

    private static float retrieveProgress(int entityId, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Entry entry = ACTIVE.get(entityId);
        if (mc.level == null || entry == null || entry.mode != RikaStorageVisualPacket.MODE_RETRIEVE) {
            return 1.0F;
        }
        float age = (mc.level.getGameTime() - entry.startTick) + partialTick;
        return smooth(Math.min(1.0F, age / RETRIEVE_TICKS));
    }

    private record Entry(long startTick, int mode, int pageStart, int totalTools, int selectedSlot, long seed, List<ItemStack> tools, List<ItemStack> previousTools, boolean fromClosed) {
    }
}
