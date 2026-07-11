package net.mcreator.jujutsucraft.addon.yuta;

import java.util.Locale;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.entity.Rika2Entity;
import net.mcreator.jujutsucraft.procedures.PlayAnimationEntity2Procedure;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.registries.ForgeRegistries;

public final class RikaCursedToolStorage {
    private static final String KEY_TOOLS = "jjkbrp_rika_cursed_tool_storage";
    private static final String KEY_OPEN = "jjkbrp_rika_cursed_tool_storage_open";
    private static final String KEY_PAGE = "jjkbrp_rika_cursed_tool_storage_page";
    private static final String KEY_SELECTED = "jjkbrp_rika_cursed_tool_storage_selected";
    private static final String KEY_SELECT_TICK = "jjkbrp_rika_cursed_tool_storage_select_tick";
    private static final String KEY_SNEAK_PREV = "jjkbrp_rika_cursed_tool_storage_sneak_prev";
    private static final String KEY_LAST_ACTION_TICK = "jjkbrp_rika_cursed_tool_storage_last_action_tick";
    private static final String KEY_LAST_ACTION_TARGET = "jjkbrp_rika_cursed_tool_storage_last_action_target";
    private static final String KEY_LAST_TOGGLE_TICK = "jjkbrp_rika_cursed_tool_storage_last_toggle_tick";
    private static final String KEY_RIKA_STORAGE_FROZEN = "jjkbrp_rika_cursed_tool_storage_frozen";
    private static final String KEY_RIKA_STORAGE_NPC_FREEZE_UNTIL = "jjkbrp_rika_cursed_tool_storage_npc_freeze_until";
    private static final int TOGGLE_DEBOUNCE_TICKS = 6;
    private static final int TAG_COMPOUND = 10;
    private static final int VISIBLE_TOOLS = 3;
    /** No tool is highlighted. Selection starts here and returns here after the timeout. */
    private static final int NO_SELECTION = -1;
    /** Selection auto-clears after this many ticks (5 seconds) with no fresh pick/retrieve. */
    private static final int SELECT_TIMEOUT_TICKS = 100;
    /** Max distance (blocks) between Yuta and Rika for the sneak-to-cycle selection to work. */
    private static final double SELECT_RANGE = 5.0D;
    private static final double SELECT_RANGE_SQR = SELECT_RANGE * SELECT_RANGE;
    private static final double STORAGE_CHEST_HITBOX_HALF_WIDTH = 6.0D / 16.0D;
    private static final double STORAGE_CHEST_HITBOX_HALF_HEIGHT = 9.0D / 16.0D;
    private static final double STORAGE_CONTENT_HITBOX_HALF_WIDTH = 4.0D / 16.0D;
    private static final double STORAGE_CONTENT_MIN_Y = -11.0D / 16.0D;
    private static final double STORAGE_CONTENT_MAX_Y = 8.0D / 16.0D;
    private static final double STORAGE_PAGE_TURN_MIN_X = 4.5D / 16.0D;
    private static final Set<String> KNOWN_CURSED_TOOL_IDS = Set.of(
            "jujutsucraft:slaughter_demon",
            "jujutsucraft:inverted_spear_of_heaven",
            "jujutsucraft:sword_okkotsu_yuta",
            "jujutsucraft:sword_black",
            "jujutsucraft:sword_of_extermination",
            "jujutsucraft:naginata",
            "jujutsucraft:weapon_nanami",
            "jujutsucraft:nyoi_staff",
            "jujutsucraft:mei_mei_axe",
            "jujutsucraft:split_soul_katana",
            "jujutsucraft:sword_ogi",
            "jujutsucraft:sword_miwa_kasumi",
            "jujutsucraft:supreme_martial_solution",
            "jujutsucraft:hiten",
            "jujutsucraft:fester_life_blade",
            "jujutsucraft:executioners_sword",
            "jujutsucraft:knife",
            "jujutsucraft:sword_shigemo",
            "jujutsucraft:hammer",
            "jujutsucraft:sword_kusakabe",
            "jujutsucraft:sword_option",
            "jujutsucraft:g_staff",
            "jujutsucraft:playful_cloud",
            "jujutsucraft:black_rope",
            "jujutsucraft:kitchen_knife",
            "jujutsucraft:loudspeaker",
            "jujutsucraft:harisen",
            "jujutsucraft:dragon_bone",
            "jujutsucraft:sickle",
            "jujutsucraft:claws",
            "jujutsucraft:scissors",
            "jujutsucraft:gavel",
            "jujutsucraft:school_bell",
            "jujutsucraft:cursedtool_fan_of_daitengu"
    );

    private RikaCursedToolStorage() {
    }

    public static boolean tryHandleInteract(PlayerInteractEvent.EntityInteract event, ServerPlayer player, Entity target, InteractionHand hand, ItemStack held) {
        return tryHandleInteract(event, player, target, hand, held, null);
    }

    public static boolean tryHandleInteract(PlayerInteractEvent.EntityInteractSpecific event, ServerPlayer player, Entity target, InteractionHand hand, ItemStack held) {
        return tryHandleInteract(event, player, target, hand, held, event != null ? event.getLocalPos() : null);
    }

    private static boolean tryHandleInteract(PlayerInteractEvent event, ServerPlayer player, Entity target, InteractionHand hand, ItemStack held, Vec3 localHit) {
        if (event == null || player == null || target == null || hand == null || !(target instanceof Rika2Entity)) {
            return false;
        }
        if (!YutaCopyStore.isYuta(player) || !YutaCopyStore.isValidCopyStoreRika(player, target)) {
            return false;
        }
        if (!AddonGameRules.rikaCursedToolStorage(player)) {
            return false;
        }
        if (alreadyHandledThisTick(player, target)) {
            cancel(event, InteractionResult.SUCCESS);
            return true;
        }
        if (player.isShiftKeyDown()) {
            markHandledThisTick(player, target);
            if (toggleDebounced(player)) {
                cancel(event, InteractionResult.SUCCESS);
                return true;
            }
            markToggle(player);
            touchStorageInteraction(player);
            toggleInventory(player, target);
            cancel(event, InteractionResult.SUCCESS);
            return true;
        }
        if (held != null && !held.isEmpty() && isCursedTool(held)) {
            markHandledThisTick(player, target);
            storeHeldTool(player, target, hand, held);
            cancel(event, InteractionResult.SUCCESS);
            return true;
        }
        if (isInventoryOpen(player)) {
            markHandledThisTick(player, target);
            touchStorageInteraction(player);
            int totalTools = storedTools(player).size();
            int pageStart = normalizedPageStart(player, totalTools);

            int selected = activeSelectedSlot(player, pageStart);
            int retrieveSlot = targetedRetrieveSlot(player, target, localHit, pageStart, selected);
            if (retrieveSlot != NO_SELECTION) {
                if (retrieveToolAt(player, target, pageStart + retrieveSlot)) {
                    cancel(event, InteractionResult.SUCCESS);
                    return true;
                }
            }

            // Page turning: aim outside the middle content/retrieve area toward Rika's left/right arm.
            int cycleDirection = targetedCycleDirection(player, target, localHit);
            if (cycleDirection != 0 && totalTools > VISIBLE_TOOLS) {
                cyclePage(player, target, cycleDirection);
                cancel(event, InteractionResult.SUCCESS);
                return true;
            }

            if (selected != NO_SELECTION && isAimingAtStorageChest(player, target, localHit)) {
                if (retrieveToolAt(player, target, pageStart + selected)) {
                    cancel(event, InteractionResult.SUCCESS);
                    return true;
                }
            }

            // A click inside Rika's storage surface but without a resolvable tool still counts as
            // interaction and refreshes the visual instead of falling through to vanilla Rika logic.
            if (isAimingAtStorageChest(player, target, localHit)) {
                sendInventoryVisual(player, target, RikaStorageVisualPacket.MODE_REFRESH);
                cancel(event, InteractionResult.SUCCESS);
                return true;
            }

            if (isAimingAtStorageContent(player, target, localHit)) {
                sendInventoryVisual(player, target, RikaStorageVisualPacket.MODE_REFRESH);
                cancel(event, InteractionResult.SUCCESS);
                return true;
            }

            sendInventoryVisual(player, target, RikaStorageVisualPacket.MODE_REFRESH);
            cancel(event, InteractionResult.SUCCESS);
            return true;
        }
        return false;
    }

    public static boolean isCursedTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.is(ItemTags.create(new ResourceLocation("forge:cursed_tool")))) {
            return true;
        }
        if (stack.is(ItemTags.create(new ResourceLocation("jujutsucraft:cursed_tool_grade0")))
                || stack.is(ItemTags.create(new ResourceLocation("jujutsucraft:cursed_tool_grade1")))
                || stack.is(ItemTags.create(new ResourceLocation("jujutsucraft:cursed_tool_grade2")))
                || stack.is(ItemTags.create(new ResourceLocation("jujutsucraft:cursed_tool_grade3")))
                || stack.is(ItemTags.create(new ResourceLocation("jujutsucraft:cursed_tool_grade4")))) {
            return true;
        }
        if (stack.hasTag() && stack.getOrCreateTag().getDouble("CursePower") != 0.0D) {
            return true;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) {
            return false;
        }
        String fullId = id.toString();
        if (KNOWN_CURSED_TOOL_IDS.contains(fullId)) {
            return true;
        }
        if (!"jujutsucraft".equals(id.getNamespace()) && !"jujutsucrafts".equals(id.getNamespace())) {
            return false;
        }
        String path = id.getPath().toLowerCase(Locale.ROOT);
        if (path.contains("spawn_egg") || path.contains("uniform") || path.contains("clothes") || path.contains("helmet")
                || path.contains("chestplate") || path.contains("leggings") || path.contains("boots")) {
            return false;
        }
        return path.contains("sword") || path.contains("katana") || path.contains("spear") || path.contains("naginata")
                || path.contains("knife") || path.contains("blade") || path.contains("staff") || path.contains("hammer")
                || path.contains("axe") || path.contains("playful_cloud") || path.contains("black_rope")
                || path.contains("cursedtool") || path.contains("cursed_tool") || path.contains("harisen")
                || path.contains("dragon_bone") || path.contains("sickle") || path.contains("claws")
                || path.contains("scissors") || path.contains("gavel") || path.contains("loudspeaker");
    }

    private static void storeHeldTool(ServerPlayer player, Entity rika, InteractionHand hand, ItemStack held) {
        ListTag tools = storedTools(player);
        boolean wasOpen = isInventoryOpen(player);
        ItemStack stored = held.copy();
        CompoundTag entry = new CompoundTag();
        entry.put("stack", stored.save(new CompoundTag()));

        int pageStart = normalizedPageStart(player, tools.size());
        int placed = -1;
        // Prefer a free (empty) slot on the page the player is currently viewing so the tool lands
        // where they are looking; existing tools never shift. Fall back to appending a fresh slot
        // (new page) only when the current page is full.
        for (int i = pageStart; i < pageStart + VISIBLE_TOOLS; i++) {
            if (i < tools.size()) {
                if (isEmptyEntry(tools.getCompound(i))) {
                    tools.set(i, entry);
                    placed = i;
                    break;
                }
            } else {
                while (tools.size() < i) {
                    tools.add(emptyEntry());
                }
                tools.add(entry);
                placed = i;
                break;
            }
        }
        if (placed < 0) {
            placed = tools.size();
            tools.add(entry);
        }

        player.getPersistentData().put(KEY_TOOLS, tools);
        player.getPersistentData().putBoolean(KEY_OPEN, true);
        setPageStart(player, pageForIndex(placed));
        setSelectedSlot(player, placed % VISIBLE_TOOLS);
        player.setItemInHand(hand, ItemStack.EMPTY);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        setRikaStorageFrozen(rika, true);
        if (!wasOpen) {
            playStorageAnimation(rika, true);
        }
        sendInventoryVisual(player, rika, RikaStorageVisualPacket.MODE_STORE);
        playStorageSound(rika, false);
        player.displayClientMessage(Component.literal("Rika stored " + stored.getHoverName().getString() + ".").withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    private static boolean retrieveToolAt(ServerPlayer player, Entity rika, int slot) {
        ListTag tools = storedTools(player);
        if (slot < 0 || slot >= tools.size()) {
            return false;
        }
        int oldPageStart = normalizedPageStart(player, tools.size());
        int relativeSlot = slot - oldPageStart;
        CompoundTag entry = tools.getCompound(slot);
        ItemStack stack = ItemStack.of(entry.getCompound("stack"));
        if (isEmptyEntry(entry) || stack.isEmpty()) {
            return false;
        }
        // Fixed-slot model: leave a gap instead of shifting the tools that follow, so a tool always
        // keeps the same page/slot until the player moves it. Only trailing gaps are trimmed away.
        tools.set(slot, emptyEntry());
        trimTrailingEmpty(tools);
        player.getPersistentData().put(KEY_TOOLS, tools);
        ItemHandlerHelper.giveItemToPlayer(player, stack);
        setPageStart(player, normalizedPageStart(player, tools.size()));
        clearSelection(player);
        sendRetrieveVisual(player, rika, oldPageStart, relativeSlot, stack);
        playStorageSound(rika, false);
        player.displayClientMessage(Component.literal("Rika returned " + stack.getHoverName().getString() + ".").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    private static ListTag storedTools(ServerPlayer player) {
        return player.getPersistentData().getList(KEY_TOOLS, TAG_COMPOUND);
    }

    private static CompoundTag emptyEntry() {
        return new CompoundTag();
    }

    private static boolean isEmptyEntry(CompoundTag entry) {
        if (entry == null || entry.isEmpty() || !entry.contains("stack")) {
            return true;
        }
        return ItemStack.of(entry.getCompound("stack")).isEmpty();
    }

    private static boolean slotOccupied(ListTag tools, int absSlot) {
        return absSlot >= 0 && absSlot < tools.size() && !isEmptyEntry(tools.getCompound(absSlot));
    }

    private static void trimTrailingEmpty(ListTag tools) {
        for (int i = tools.size() - 1; i >= 0; i--) {
            if (isEmptyEntry(tools.getCompound(i))) {
                tools.remove(i);
            } else {
                break;
            }
        }
    }

    /** Relative slots (0..VISIBLE_TOOLS-1) on the given page that currently hold a tool. */
    private static List<Integer> occupiedRelativeSlots(ListTag tools, int pageStart) {
        List<Integer> occ = new ArrayList<>(VISIBLE_TOOLS);
        for (int rel = 0; rel < VISIBLE_TOOLS; rel++) {
            if (slotOccupied(tools, pageStart + rel)) {
                occ.add(rel);
            }
        }
        return occ;
    }

    private static List<ItemStack> visibleToolStacks(ServerPlayer player, int pageStart) {
        ListTag tools = storedTools(player);
        // Always emit exactly VISIBLE_TOOLS entries so slot 0/1/2 stay aligned client-side; empty
        // slots send ItemStack.EMPTY as a placeholder and simply render nothing.
        List<ItemStack> stacks = new ArrayList<>(VISIBLE_TOOLS);
        for (int i = pageStart; i < pageStart + VISIBLE_TOOLS; i++) {
            if (i < tools.size()) {
                stacks.add(ItemStack.of(tools.getCompound(i).getCompound("stack")));
            } else {
                stacks.add(ItemStack.EMPTY);
            }
        }
        return stacks;
    }

    private static void sendInventoryVisual(ServerPlayer player, Entity rika, int mode) {
        if (rika == null) {
            return;
        }
        int totalTools = storedTools(player).size();
        int pageStart = normalizedPageStart(player, totalTools);
        int selected = activeSelectedSlot(player, pageStart);
        RikaStorageVisualPacket.send(rika, mode, pageStart, totalTools, selected, visibleToolStacks(player, pageStart));
    }

    private static void sendRetrieveVisual(ServerPlayer player, Entity rika, int pageStart, int selectedSlot, ItemStack retrieved) {
        if (player == null || rika == null || retrieved == null || retrieved.isEmpty()) {
            return;
        }
        int safePageStart = Math.max(0, pageStart);
        int safeSlot = selectedSlot < 0 || selectedSlot >= VISIBLE_TOOLS ? NO_SELECTION : selectedSlot;
        List<ItemStack> stacks = visibleToolStacks(player, safePageStart);
        if (safeSlot != NO_SELECTION) {
            stacks.set(safeSlot, retrieved.copy());
        }
        RikaStorageVisualPacket.send(rika, RikaStorageVisualPacket.MODE_RETRIEVE, safePageStart,
                storedTools(player).size(), safeSlot, stacks);
    }

    public static void showNpcCursedToolSelection(Entity rika, LivingEntity owner, ItemStack selected) {
        if (!(rika instanceof Rika2Entity) || owner == null || selected == null || selected.isEmpty()
                || rika.level() == null || rika.level().isClientSide) {
            return;
        }
        faceStorageUser(rika, owner);
        long now = rika.level().getGameTime();
        rika.getPersistentData().putLong(KEY_RIKA_STORAGE_NPC_FREEZE_UNTIL, now + 70L);
        setRikaStorageFrozen(rika, true);
        playStorageAnimation(rika, true);
        RikaStorageVisualPacket.send(rika, RikaStorageVisualPacket.MODE_OPEN, 0, npcCursedToolTotal(),
                0, npcVisibleCursedToolPage(selected));
        playStorageSound(rika, false);
    }

    public static void showNpcCursedToolSelectionStage(Entity rika, LivingEntity owner, ItemStack selected,
            int mode, int pageStart, int toolSlot, int selectedSlot, long freezeTicks) {
        if (!(rika instanceof Rika2Entity) || owner == null || selected == null || selected.isEmpty()
                || rika.level() == null || rika.level().isClientSide) {
            return;
        }
        faceStorageUser(rika, owner);
        long now = rika.level().getGameTime();
        rika.getPersistentData().putLong(KEY_RIKA_STORAGE_NPC_FREEZE_UNTIL, now + Math.max(20L, freezeTicks));
        setRikaStorageFrozen(rika, true);
        if (mode == RikaStorageVisualPacket.MODE_OPEN) {
            playStorageAnimation(rika, true);
        } else if (mode == RikaStorageVisualPacket.MODE_CLOSE) {
            playStorageAnimation(rika, false);
        }
        int safeSlot = selectedSlot < 0 || selectedSlot >= VISIBLE_TOOLS ? NO_SELECTION : selectedSlot;
        int safePageStart = Math.max(0, pageStart);
        int safeToolSlot = toolSlot < 0 || toolSlot >= VISIBLE_TOOLS ? NO_SELECTION : toolSlot;
        RikaStorageVisualPacket.send(rika, mode, safePageStart,
                npcCursedToolTotal(), safeSlot, npcVisibleCursedToolPage(selected, safePageStart, safeToolSlot));
        playStorageSound(rika, mode == RikaStorageVisualPacket.MODE_CLOSE);
    }

    private static List<ItemStack> npcVisibleCursedToolPage(ItemStack selected) {
        return npcVisibleCursedToolPage(selected, 0);
    }

    private static List<ItemStack> npcVisibleCursedToolPage(ItemStack selected, int selectedSlot) {
        return npcVisibleCursedToolPage(selected, 0, selectedSlot);
    }

    private static List<ItemStack> npcVisibleCursedToolPage(ItemStack selected, int pageStart, int toolSlot) {
        List<ItemStack> stacks = new ArrayList<>(VISIBLE_TOOLS);
        Item selectedItem = selected.getItem();
        int safeSlot = toolSlot < 0 || toolSlot >= VISIBLE_TOOLS ? NO_SELECTION : toolSlot;
        for (int i = 0; i < VISIBLE_TOOLS; i++) {
            stacks.add(ItemStack.EMPTY);
        }
        if (safeSlot != NO_SELECTION) {
            stacks.set(safeSlot, selected.copy());
        }
        List<ItemStack> filler = new ArrayList<>();
        for (String id : KNOWN_CURSED_TOOL_IDS) {
            Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
            if (item != null && item != selectedItem) {
                filler.add(new ItemStack(item));
            }
        }
        int fill = 0;
        int offset = Math.max(0, pageStart);
        for (int i = 0; i < filler.size() && fill < VISIBLE_TOOLS; i++) {
            ItemStack stack = filler.get((offset + i) % filler.size());
            while (fill < VISIBLE_TOOLS && !stacks.get(fill).isEmpty()) {
                fill++;
            }
            if (fill < VISIBLE_TOOLS) {
                stacks.set(fill, stack);
                fill++;
            }
        }
        return stacks;
    }

    private static int npcCursedToolTotal() {
        int total = 0;
        for (String id : KNOWN_CURSED_TOOL_IDS) {
            if (ForgeRegistries.ITEMS.getValue(new ResourceLocation(id)) != null) {
                total++;
            }
        }
        return Math.max(VISIBLE_TOOLS, total);
    }

    private static void toggleInventory(ServerPlayer player, Entity rika) {
        boolean open = !isInventoryOpen(player);
        player.getPersistentData().putBoolean(KEY_OPEN, open);
        int totalTools = storedTools(player).size();
        setPageStart(player, normalizedPageStart(player, totalTools));
        setRikaStorageFrozen(rika, open);
        if (open) {
            faceStorageUser(rika, player);
        }
        playStorageAnimation(rika, open);
        sendInventoryVisual(player, rika, open ? RikaStorageVisualPacket.MODE_OPEN : RikaStorageVisualPacket.MODE_CLOSE);
        playStorageSound(rika, !open);
        player.displayClientMessage(Component.literal(open ? "Rika opened her storage." : "Rika closed her storage.")
                .withStyle(open ? ChatFormatting.DARK_PURPLE : ChatFormatting.GRAY), true);
    }

    private static void playStorageAnimation(Entity rika, boolean open) {
        if (rika instanceof Rika2Entity) {
            PlayAnimationEntity2Procedure.execute(rika, open ? "InventoryOpen" : "InventoryClose2");
        }
    }

    private static void faceStorageUser(Entity rika, LivingEntity player) {
        if (!(rika instanceof LivingEntity living) || player == null) {
            return;
        }
        double dx = player.getX() - rika.getX();
        double dz = player.getZ() - rika.getZ();
        if (dx * dx + dz * dz < 0.0001D) {
            return;
        }
        float yaw = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        living.setYRot(yaw);
        living.setYBodyRot(yaw);
        living.setYHeadRot(yaw);
        living.yBodyRotO = yaw;
        living.yHeadRotO = yaw;
        rika.yRotO = yaw;
        rika.hurtMarked = true;
    }

    public static boolean freezeOpenStorageRika(Entity rika) {
        if (!(rika instanceof Rika2Entity) || !shouldKeepStorageFreeze(rika)) {
            return false;
        }
        if (rika instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
            mob.setAggressive(false);
        }
        rika.getPersistentData().putString("TARGET_UUID", "");
        rika.getPersistentData().putDouble("cnt_target", 0.0D);
        rika.getPersistentData().putBoolean("flag_attack", false);
        rika.getPersistentData().putDouble("skill", 0.0D);
        rika.getPersistentData().putDouble("cnt_x", 0.0D);
        rika.getPersistentData().putBoolean("canFly", false);
        rika.getPersistentData().putDouble("x_power", 0.0D);
        rika.getPersistentData().putDouble("y_power", 0.0D);
        rika.getPersistentData().putDouble("z_power", 0.0D);
        rika.setNoGravity(false);
        Vec3 motion = rika.getDeltaMovement();
        if (rika.onGround()) {
            rika.setDeltaMovement(Vec3.ZERO);
        } else {
            rika.setDeltaMovement(0.0D, Math.min(motion.y, -0.18D), 0.0D);
        }
        rika.fallDistance = 0.0F;
        rika.hurtMarked = true;
        return true;
    }

    public static boolean shouldFreezeStorageAi(Entity rika) {
        return shouldKeepStorageFreeze(rika);
    }

    private static void setRikaStorageFrozen(Entity rika, boolean frozen) {
        if (!(rika instanceof Rika2Entity)) {
            return;
        }
        rika.getPersistentData().putBoolean(KEY_RIKA_STORAGE_FROZEN, frozen);
        if (frozen) {
            freezeOpenStorageRika(rika);
        }
    }

    private static boolean shouldKeepStorageFreeze(Entity rika) {
        if (!(rika instanceof Rika2Entity)) {
            return false;
        }
        CompoundTag rikaData = rika.getPersistentData();
        if (!rikaData.getBoolean(KEY_RIKA_STORAGE_FROZEN)) {
            return false;
        }
        if (!(rika.level() instanceof ServerLevel level)) {
            return true;
        }
        long npcFreezeUntil = rikaData.getLong(KEY_RIKA_STORAGE_NPC_FREEZE_UNTIL);
        if (npcFreezeUntil > level.getGameTime()) {
            return true;
        }
        if (npcFreezeUntil > 0L) {
            rikaData.remove(KEY_RIKA_STORAGE_NPC_FREEZE_UNTIL);
        }
        String rikaUuid = rika.getUUID().toString();
        String ownerUuid = rikaData.getString("OWNER_UUID");
        for (ServerPlayer player : level.players()) {
            CompoundTag playerData = player.getPersistentData();
            if (!playerData.getBoolean(KEY_OPEN)) {
                continue;
            }
            if (rikaUuid.equals(playerData.getString("RIKA_UUID"))
                    || (!ownerUuid.isBlank() && ownerUuid.equals(player.getUUID().toString()))) {
                return true;
            }
        }
        rikaData.putBoolean(KEY_RIKA_STORAGE_FROZEN, false);
        return false;
    }

    private static void cyclePage(ServerPlayer player, Entity rika, int direction) {
        int totalTools = storedTools(player).size();
        if (totalTools <= VISIBLE_TOOLS) {
            touchStorageInteraction(player);
            sendInventoryVisual(player, rika, RikaStorageVisualPacket.MODE_REFRESH);
            return;
        }
        touchStorageInteraction(player);
        int lastPageStart = pageForIndex(totalTools - 1);
        int pageStart = normalizedPageStart(player, totalTools);
        pageStart += direction > 0 ? VISIBLE_TOOLS : -VISIBLE_TOOLS;
        if (pageStart < 0) {
            pageStart = lastPageStart;
        } else if (pageStart > lastPageStart) {
            pageStart = 0;
        }
        setPageStart(player, pageStart);
        sendInventoryVisual(player, rika, direction > 0 ? RikaStorageVisualPacket.MODE_PAGE_RIGHT : RikaStorageVisualPacket.MODE_PAGE_LEFT);
        playStorageSound(rika, false);
    }

    private static boolean isInventoryOpen(ServerPlayer player) {
        return player != null && player.getPersistentData().getBoolean(KEY_OPEN);
    }

    private static int normalizedPageStart(ServerPlayer player, int totalTools) {
        int pageStart = Math.max(0, player.getPersistentData().getInt(KEY_PAGE));
        int lastPageStart = totalTools <= 0 ? 0 : pageForIndex(totalTools - 1);
        if (pageStart > lastPageStart) {
            pageStart = lastPageStart;
        }
        pageStart -= pageStart % VISIBLE_TOOLS;
        setPageStart(player, pageStart);
        return pageStart;
    }

    private static int pageForIndex(int index) {
        if (index <= 0) {
            return 0;
        }
        return (index / VISIBLE_TOOLS) * VISIBLE_TOOLS;
    }

    private static void setPageStart(ServerPlayer player, int pageStart) {
        player.getPersistentData().putInt(KEY_PAGE, Math.max(0, pageStart));
    }

    private static void playStorageSound(Entity rika, boolean closing) {
        if (rika == null) {
            return;
        }
        Level level = rika.level();
        if (level != null && !level.isClientSide) {
            BlockPos pos = rika.blockPosition();
            level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 0.75F, 0.72F);
            level.playSound(null, pos, closing ? SoundEvents.CHEST_CLOSE : SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 0.55F, closing ? 0.55F : 0.6F);
        }
    }

    private static void cancel(PlayerInteractEvent event, InteractionResult result) {
        event.setCancellationResult(result);
        event.setCanceled(true);
    }

    private static boolean alreadyHandledThisTick(ServerPlayer player, Entity rika) {
        if (player == null || rika == null) {
            return false;
        }
        CompoundTag data = player.getPersistentData();
        return data.getLong(KEY_LAST_ACTION_TICK) == player.level().getGameTime()
                && data.getInt(KEY_LAST_ACTION_TARGET) == rika.getId();
    }

    private static void markHandledThisTick(ServerPlayer player, Entity rika) {
        if (player == null || rika == null) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        data.putLong(KEY_LAST_ACTION_TICK, player.level().getGameTime());
        data.putInt(KEY_LAST_ACTION_TARGET, rika.getId());
    }

    private static boolean toggleDebounced(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        long now = player.level().getGameTime();
        long lastToggle = player.getPersistentData().getLong(KEY_LAST_TOGGLE_TICK);
        return lastToggle > 0L && now - lastToggle < TOGGLE_DEBOUNCE_TICKS;
    }

    private static void markToggle(ServerPlayer player) {
        if (player != null) {
            player.getPersistentData().putLong(KEY_LAST_TOGGLE_TICK, player.level().getGameTime());
        }
    }

    // ===== Selection (sneak-to-cycle within range) =====

    /**
     * Server-tick entry point. When the storage is open and Yuta stands within
     * {@link #SELECT_RANGE} blocks of his valid Rika, each fresh sneak press advances the
     * selected (glowing) tool by one slot on the current page. Uses rising-edge detection so a
     * held sneak only advances once.
     */
    public static void tickSelection(ServerPlayer player) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        if (!AddonGameRules.rikaCursedToolStorage(player)) {
            if (isInventoryOpen(player)) {
                YutaCopyStore.resolveValidRika(player).ifPresent(rika -> {
                    if (rika instanceof Rika2Entity) {
                        setRikaStorageFrozen(rika, false);
                        playStorageAnimation(rika, false);
                        sendInventoryVisual(player, rika, RikaStorageVisualPacket.MODE_CLOSE);
                    }
                });
                closeStorageState(player, "Rika storage is disabled by gamerule.");
            }
            return;
        }
        CompoundTag data = player.getPersistentData();
        boolean sneaking = player.isShiftKeyDown();
        boolean prevSneaking = data.getBoolean(KEY_SNEAK_PREV);
        data.putBoolean(KEY_SNEAK_PREV, sneaking);
        if (!isInventoryOpen(player)) {
            return;
        }
        Entity rika = YutaCopyStore.resolveValidRika(player).orElse(null);
        // Rika died / despawned / became invalid: auto-close the storage state. The stored tools
        // (KEY_TOOLS) are never touched here, so the bag survives Rika's death and curse lifts.
        if (!(rika instanceof Rika2Entity)) {
            closeStorageState(player);
            return;
        }
        setRikaStorageFrozen(rika, true);
        freezeOpenStorageRika(rika);
        // Auto-clear the selection after SELECT_TIMEOUT_TICKS with no fresh pick/retrieve, even
        // while the player is not sneaking. The item then drops back to its normal (unselected)
        // position/scale on the next visual refresh.
        if (selectionExpired(player)) {
            clearSelection(player);
            sendInventoryVisual(player, rika, RikaStorageVisualPacket.MODE_REFRESH);
        }
        if (!sneaking || prevSneaking) {
            return;
        }
        if (player.distanceToSqr(rika) > SELECT_RANGE_SQR) {
            return;
        }
        ListTag tools = storedTools(player);
        int pageStart = normalizedPageStart(player, tools.size());
        // Fixed-slot model: a page can have gaps, so cycle only across relative slots that hold a
        // tool and skip empty ones entirely.
        List<Integer> occ = occupiedRelativeSlots(tools, pageStart);
        if (occ.isEmpty()) {
            return;
        }
        int current = rawSelectedSlot(player);
        int next;
        if (current == NO_SELECTION || !occ.contains(current)) {
            // Nothing selected yet (or the old pick expired): the first sneak press selects the
            // first tool on the page rather than jumping straight to the second.
            next = occ.get(0);
        } else {
            int idx = occ.indexOf(current);
            next = occ.get((idx + 1) % occ.size());
        }
        setSelectedSlot(player, next);
        sendInventoryVisual(player, rika, RikaStorageVisualPacket.MODE_REFRESH);
        Level level = rika.level();
        if (level != null && !level.isClientSide) {
            BlockPos pos = rika.blockPosition();
            // Pitch climbs with the selected slot so cycling feels like stepping up a scale.
            float pitch = 1.15F + next * 0.12F;
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, pitch);
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.get(), SoundSource.PLAYERS, 0.35F, pitch);
        }
    }

    /**
     * Resets the open/selection UI state without touching the stored tools ({@link #KEY_TOOLS}).
     * Called when Rika dies, despawns, or otherwise stops resolving so the storage does not stay
     * "open" against a missing entity. The bag itself persists across Rika's death and curse lifts.
     */
    private static void closeStorageState(ServerPlayer player) {
        closeStorageState(player, "Rika faded away. Her storage closed.");
    }

    private static void closeStorageState(ServerPlayer player, String message) {
        if (player == null) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        if (data.getBoolean(KEY_OPEN)) {
            data.putBoolean(KEY_OPEN, false);
            if (message != null && !message.isBlank()) {
                player.displayClientMessage(Component.literal(message).withStyle(ChatFormatting.GRAY), true);
            }
        }
        clearSelection(player);
    }

    /** Raw stored selection (relative slot 0..VISIBLE_TOOLS-1) or {@link #NO_SELECTION}. */
    private static int rawSelectedSlot(ServerPlayer player) {
        if (!player.getPersistentData().contains(KEY_SELECTED)) {
            return NO_SELECTION;
        }
        return player.getPersistentData().getInt(KEY_SELECTED);
    }

    /**
     * Selection slot to actually use for retrieval. Returns {@link #NO_SELECTION} when nothing is
     * selected, the pick has expired, or the selected relative slot no longer holds a tool.
     */
    private static int activeSelectedSlot(ServerPlayer player, int pageStart) {
        if (selectionExpired(player)) {
            return NO_SELECTION;
        }
        int selected = rawSelectedSlot(player);
        if (selected == NO_SELECTION) {
            return NO_SELECTION;
        }
        return slotOccupied(storedTools(player), pageStart + selected) ? selected : NO_SELECTION;
    }

    /** Clicking the rendered selected item or its chain should retrieve the selected tool. */
    private static int targetedRetrieveSlot(ServerPlayer player, Entity rika, Vec3 localHit, int pageStart, int selected) {
        if (player == null || rika == null) {
            return NO_SELECTION;
        }
        if (selected == NO_SELECTION || !slotOccupied(storedTools(player), pageStart + selected)) {
            return NO_SELECTION;
        }
        double[] hit = localAim(rika, localHit, player);
        if (!isStorageContentHit(hit)) {
            return NO_SELECTION;
        }
        return selected;
    }

    private static void setSelectedSlot(ServerPlayer player, int slot) {
        player.getPersistentData().putInt(KEY_SELECTED, Math.max(0, slot));
        player.getPersistentData().putLong(KEY_SELECT_TICK, player.level().getGameTime());
    }

    private static void clearSelection(ServerPlayer player) {
        player.getPersistentData().remove(KEY_SELECTED);
        player.getPersistentData().remove(KEY_SELECT_TICK);
    }

    private static void touchStorageInteraction(ServerPlayer player) {
        if (player == null || rawSelectedSlot(player) == NO_SELECTION) {
            return;
        }
        if (selectionExpired(player)) {
            clearSelection(player);
            return;
        }
        player.getPersistentData().putLong(KEY_SELECT_TICK, player.level().getGameTime());
    }

    /** True when a selection exists but its 5-second window has elapsed. */
    private static boolean selectionExpired(ServerPlayer player) {
        if (rawSelectedSlot(player) == NO_SELECTION) {
            return false;
        }
        long picked = player.getPersistentData().getLong(KEY_SELECT_TICK);
        return player.level().getGameTime() - picked >= SELECT_TIMEOUT_TICKS;
    }

    /**
     * True when the player is looking into Rika2's opened middle chest. Retrieval uses this fixed box
     * instead of the selected item model so oversized and tiny tools share the same pickup target.
     */
    private static boolean isAimingAtStorageChest(ServerPlayer player, Entity rika, Vec3 localHit) {
        if (player == null || rika == null) {
            return false;
        }
        double[] hit = localAim(rika, localHit, player);
        if (hit == null) {
            return false;
        }
        double localX = hit[0];
        double localY = hit[1];
        return Math.abs(localX) <= STORAGE_CHEST_HITBOX_HALF_WIDTH && Math.abs(localY) <= STORAGE_CHEST_HITBOX_HALF_HEIGHT;
    }

    private static boolean isAimingAtStorageContent(ServerPlayer player, Entity rika, Vec3 localHit) {
        if (player == null || rika == null) {
            return false;
        }
        return isStorageContentHit(localAim(rika, localHit, player));
    }

    private static boolean isStorageContentHit(double[] hit) {
        if (hit == null) {
            return false;
        }
        double localX = hit[0];
        double localY = hit[1];
        return Math.abs(localX) <= STORAGE_CONTENT_HITBOX_HALF_WIDTH
                && localY >= STORAGE_CONTENT_MIN_Y
                && localY <= STORAGE_CONTENT_MAX_Y;
    }

    /**
     * Page turning by aiming at the chest toward Rika's left/right arm. Returns -1 (previous
     * page), +1 (next page) or 0 when the aim is in the central retrieve zone / out of bounds.
     */
    private static int targetedCycleDirection(ServerPlayer player, Entity rika, Vec3 localHit) {
        if (player == null || rika == null) {
            return 0;
        }
        double[] hit = localAim(rika, localHit, player);
        if (hit == null) {
            return 0;
        }
        double localX = hit[0];
        double localY = hit[1];
        if (localY < -0.72D || localY > 0.42D) {
            return 0;
        }
        double centreHalf = Math.max(STORAGE_PAGE_TURN_MIN_X, Math.min(0.33D, rika.getBbWidth() * 0.40D));
        double armReach = Math.max(1.10D, rika.getBbWidth() * 0.95D);
        if (localX <= -centreHalf && localX >= -armReach) {
            return -1;
        }
        if (localX >= centreHalf && localX <= armReach) {
            return 1;
        }
        return 0;
    }

    /**
     * Resolves the aim point in Rika-local space (X = right axis, Y = height above chest anchor).
     * Prefers the precise hit position from EntityInteractSpecific, falling back to a look-ray
     * projection onto the chest plane. Returns {@code null} when the player is not aiming at Rika.
     */
    private static double[] localAim(Entity rika, Vec3 localHit, ServerPlayer player) {
        Vec3 chest = rika.position().add(0.0D, rika.getBbHeight() * 0.62D, 0.0D);
        double yaw = Math.toRadians(rika.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw)).normalize();
        Vec3 right = new Vec3(forward.z, 0.0D, -forward.x).normalize();
        Vec3 local;
        if (localHit != null) {
            local = rika.position().add(localHit).subtract(chest);
        } else {
            Vec3 eye = player.getEyePosition(1.0F);
            Vec3 look = player.getLookAngle().normalize();
            double projected = chest.subtract(eye).dot(look);
            if (projected < 0.0D || projected > 6.0D) {
                return null;
            }
            local = eye.add(look.scale(projected)).subtract(chest);
        }
        return new double[] {local.dot(right), local.y};
    }
}
