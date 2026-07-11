package net.mcreator.jujutsucraft.addon;

import com.mojang.blaze3d.platform.InputConstants;
import net.mcreator.jujutsucraft.addon.clash.client.ClashHudOverlay;
import net.mcreator.jujutsucraft.addon.clash.client.ClientClashCache;
import net.mcreator.jujutsucraft.addon.combat.ComboConstants;
import net.mcreator.jujutsucraft.addon.combat.DodgeSystem;
import net.mcreator.jujutsucraft.addon.limb.LimbEntityRegistry;
import net.mcreator.jujutsucraft.addon.limb.LimbRegrowthLayer;
import net.mcreator.jujutsucraft.addon.limb.SeveredLimbRenderer;
import net.mcreator.jujutsucraft.addon.piercingblood.BloodParticleProviders;
import net.mcreator.jujutsucraft.addon.piercingblood.BloodShardRenderer;
import net.mcreator.jujutsucraft.addon.piercingblood.PiercingBloodParticles;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.water.PiercingWaterParticleProviders;
import net.mcreator.jujutsucraft.addon.tenshadows.ability.water.PiercingWaterParticles;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = "jjkblueredpurple", value = {Dist.CLIENT}, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ClientEvents {
    private static KeyMapping SKILL_WHEEL_KEY;
    private static KeyMapping DOMAIN_MASTERY_KEY;
    private static KeyMapping ADDON_GAMERULES_KEY;
    private static KeyMapping MARTIAL_TRAINING_KEY;
    private static KeyMapping QUEST_KEY;
    private static boolean wasKeyDown;
    private static boolean wasDMKeyDown;
    private static boolean wasGameRulesKeyDown;
    private static boolean wasMartialKeyDown;
    private static boolean wasQuestKeyDown;
    private static boolean wasSneakDown;
    // Timing state for the omnidirectional-dodge double-tap Shift detector. Driven by the raw key
    // event (onKeyInput), NOT the 20Hz client tick, so a fast tap can never be missed.
    private static long lastDodgeShiftTapMs;
    // Edge state for the Beatdown_Clash skill-use-key mash detector.
    private static boolean wasClashSkillDown;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) {
            if (mc.level == null) {
                ClientClashCache.INSTANCE.clear();
            }
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            ClientEvents.tickSkillWheelMovement(mc);
            return;
        }
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ClientPacketHandler.markClientTick(mc.level != null ? mc.level.getGameTime() : 0L);
        NearDeathClientState.clientTick();
        RctAwakeningClientState.clientTick();
        PiercingBloodFovClientState.clientTick();
        BlackFlashHudOverlay.clientTick();
        if (mc.level != null) {
            ClientClashCache.INSTANCE.pruneExpired(mc.level.getGameTime());
        }
        ClientPacketHandler.ClientCooldownCache.tickDecay();
        ClientEvents.tickMartialSneakSuppression(mc);
        ClientEvents.tickGojoSneakTap(mc);
        ClientEvents.tickClashMash(mc);
        ClientEvents.tickSkillWheelMovement(mc);
    }

    private static void tickSkillWheelMovement(Minecraft mc) {
        if (mc.screen instanceof SkillWheelScreen) {
            ClientEvents.pollSkillWheelMovementKeys(mc);
            ClientEvents.applySkillWheelMovementInput(mc, mc.player != null ? mc.player.input : null);
        }
    }

    private static void tickMartialSneakSuppression(Minecraft mc) {
        if (!ClientPacketHandler.ClientMartialCache.shouldSuppressSneak()) {
            return;
        }
        if (mc.options != null && mc.options.keyShift != null) {
            mc.options.keyShift.setDown(false);
            while (mc.options.keyShift.consumeClick()) {
                // Drain queued crouch clicks so the grab/beatdown animation starts standing.
            }
        }
        if (mc.player != null) {
            if (mc.player.input != null) {
                mc.player.input.shiftKeyDown = false;
            }
            mc.player.setShiftKeyDown(false);
        }
        wasSneakDown = false;
    }

    private static void tickGojoSneakTap(Minecraft mc) {
        if (mc.screen != null || mc.options == null || mc.options.keyShift == null) {
            wasSneakDown = false;
            return;
        }
        boolean down = mc.options.keyShift.isDown();
        if (down && !wasSneakDown) {
            ModNetworking.sendGojoShiftTap();
        }
        wasSneakDown = down;
    }

    /**
     * Detects the Beatdown_Clash mash input: each press edge of the base-mod skill-use key (start
     * technique, default Z) while the local player is actively engaged in the martial system sends a
     * {@link ModNetworking.ClashMashPacket} to the server. The server is authoritative
     * ({@link net.mcreator.jujutsucraft.addon.combat.BeatdownClashSystem#recordMash}) and only counts
     * the press when it falls inside an active, unresolved clash window, so presses outside a clash
     * are harmlessly ignored. This mirrors the dodge "send input, server validates" pattern and
     * avoids needing a separate client-side clash-active sync.
     *
     * <p>Gated by the client-side Beatdown_Clash gamerule and by a fresh martial sync so ordinary
     * skill use out of combat never emits mash packets.</p>
     */
    private static void tickClashMash(Minecraft mc) {
        if (mc.screen != null || mc.options == null || mc.player == null || mc.level == null) {
            wasClashSkillDown = false;
            return;
        }
        boolean down = BlackFlashHudOverlay.isSkillUseKeyDown(mc);
        boolean pressEdge = down && !wasClashSkillDown;
        wasClashSkillDown = down;
        if (!pressEdge) {
            return;
        }
        // Beatdown_Clash gamerule disabled client-side -> do nothing (server is still authoritative).
        if (!AddonGameRules.clientEnabled(mc.level, AddonGameRules.MARTIAL_BEATDOWN_CLASH_ENABLED)) {
            return;
        }
        // Only emit while the player is actively engaged in the martial system; the server discards
        // any mash that does not land inside an active clash window.
        if (!ClientPacketHandler.ClientMartialCache.isFresh(1500L)) {
            return;
        }
        ModNetworking.sendClashMash();
    }

    /**
     * Raw-key-event omnidirectional-dodge detector. Replaces the old 20Hz {@code tickDodgeDoubleTap}
     * poll, which could miss a fast tap whose press+release both fell between two client ticks (the
     * reported "double-tap does nothing, no debug message" symptom).
     *
     * <p>Fires only on a FRESH press ({@link org.lwjgl.glfw.GLFW#GLFW_PRESS}, never REPEAT/RELEASE) of
     * the player's actually-bound sneak key ({@code mc.options.keyShift}). On every such press it emits
     * a press-level diagnostic; on a confirmed double-tap within {@link ComboConstants#DOUBLE_TAP_WINDOW_MS}
     * it gates on the dodge gamerule and the Gojo context, then sends the dodge input packet. Each gate
     * that blocks the send emits its own diagnostic so the failure point is unambiguous in-game.</p>
     */
    private static void handleDodgeKeyInput(Minecraft mc, InputEvent.Key event) {
        if (mc.screen != null || mc.player == null || mc.level == null || mc.options == null || mc.options.keyShift == null) {
            return;
        }
        // Only a fresh physical press -- not auto-repeat (2) and not release (0).
        if (event.getAction() != org.lwjgl.glfw.GLFW.GLFW_PRESS) {
            return;
        }
        // Match against the player's actual bound sneak key (default Left Shift). InputEvent.Key only
        // fires for keyboard input, so require a keyboard-bound sneak key and an exact key-code match.
        InputConstants.Key sneakKey = mc.options.keyShift.getKey();
        if (sneakKey.getType() != InputConstants.Type.KEYSYM || sneakKey.getValue() != event.getKey()) {
            return;
        }
        long nowMs = net.minecraft.Util.getMillis();
        long sinceLastMs = lastDodgeShiftTapMs == 0L ? -1L : (nowMs - lastDodgeShiftTapMs);
        boolean doubleTap = lastDodgeShiftTapMs != 0L && sinceLastMs >= 0L && sinceLastMs <= ComboConstants.DOUBLE_TAP_WINDOW_MS;
        if (!doubleTap) {
            // First tap of a potential double-tap: remember when it happened.
            lastDodgeShiftTapMs = nowMs;
            return;
        }
        // Confirmed double-tap: consume the timer so a triple-tap doesn't immediately re-fire.
        lastDodgeShiftTapMs = 0L;
        // Dodge gamerule disabled client-side -> do nothing (server is still authoritative).
        if (!AddonGameRules.clientEnabled(mc.level, AddonGameRules.MARTIAL_DODGE_ENABLED)) {
            return;
        }
        int moveMask = ClientEvents.readMoveMask(mc);
        ModNetworking.sendDodgeInput(moveMask, mc.player.tickCount);
    }

    /** Reads the currently-held movement keys into the dodge bitmask (W=1, S=2, A=4, D=8). */
    private static int readMoveMask(Minecraft mc) {
        int mask = 0;
        if (mc.options.keyUp.isDown()) {
            mask |= DodgeSystem.MOVE_FORWARD;
        }
        if (mc.options.keyDown.isDown()) {
            mask |= DodgeSystem.MOVE_BACK;
        }
        if (mc.options.keyLeft.isDown()) {
            mask |= DodgeSystem.MOVE_LEFT;
        }
        if (mc.options.keyRight.isDown()) {
            mask |= DodgeSystem.MOVE_RIGHT;
        }
        return mask;
    }

    private static void tickMovementKey(KeyMapping key, long window) {
        if (key == null) {
            return;
        }
        key.setDown(ClientEvents.isPhysicalKeyDown(key, window));
    }

    private static void pollSkillWheelMovementKeys(Minecraft mc) {
        if (mc == null || mc.getWindow() == null || mc.options == null) {
            return;
        }
        long window = mc.getWindow().getWindow();
        ClientEvents.tickMovementKey(mc.options.keyUp, window);
        ClientEvents.tickMovementKey(mc.options.keyDown, window);
        ClientEvents.tickMovementKey(mc.options.keyLeft, window);
        ClientEvents.tickMovementKey(mc.options.keyRight, window);
        ClientEvents.tickMovementKey(mc.options.keyJump, window);
        ClientEvents.tickMovementKey(mc.options.keyShift, window);
        ClientEvents.tickMovementKey(mc.options.keySprint, window);
    }

    private static void applySkillWheelMovementInput(Minecraft mc, Input input) {
        if (mc == null || mc.player == null || input == null || mc.options == null) {
            return;
        }
        long window = mc.getWindow().getWindow();
        boolean forward = ClientEvents.isPhysicalKeyDown(mc.options.keyUp, window);
        boolean back = ClientEvents.isPhysicalKeyDown(mc.options.keyDown, window);
        boolean left = ClientEvents.isPhysicalKeyDown(mc.options.keyLeft, window);
        boolean right = ClientEvents.isPhysicalKeyDown(mc.options.keyRight, window);
        input.up = forward;
        input.down = back;
        input.left = left;
        input.right = right;
        input.jumping = ClientEvents.isPhysicalKeyDown(mc.options.keyJump, window);
        input.shiftKeyDown = ClientEvents.isPhysicalKeyDown(mc.options.keyShift, window);
        input.forwardImpulse = forward == back ? 0.0f : (forward ? 1.0f : -1.0f);
        input.leftImpulse = left == right ? 0.0f : (left ? 1.0f : -1.0f);
        mc.player.xxa = input.leftImpulse;
        mc.player.zza = input.forwardImpulse;
        mc.player.setShiftKeyDown(input.shiftKeyDown);
        if (ClientEvents.isPhysicalKeyDown(mc.options.keySprint, window) && forward && !back) {
            mc.player.setSprinting(true);
        }
    }

    private static boolean isPhysicalKeyDown(KeyMapping key, long window) {
        if (key == null) {
            return false;
        }
        InputConstants.Key boundKey = key.getKey();
        if (boundKey.getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(window, boundKey.getValue());
        }
        if (boundKey.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, boundKey.getValue()) == GLFW.GLFW_PRESS;
        }
        return false;
    }

    @SubscribeEvent
    public static void onMovementInputUpdate(MovementInputUpdateEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (RctAwakeningClientState.isActiveForLocalPlayer() && mc.player != null && event.getEntity() == mc.player) {
            Input input = event.getInput();
            input.leftImpulse = 0.0f;
            input.forwardImpulse = 0.0f;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.jumping = false;
            input.shiftKeyDown = false;
            return;
        }
        if (!(mc.screen instanceof SkillWheelScreen) || mc.player == null || event.getEntity() != mc.player) {
            return;
        }
        ClientEvents.pollSkillWheelMovementKeys(mc);
        ClientEvents.applySkillWheelMovementInput(mc, event.getInput());
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        BlackFlashHudOverlay.renderWorldBillboard(event);
        TechniqueTextBoxClient.render(event);
    }

    @SubscribeEvent
    public static void onComputeFovModifier(ComputeFovModifierEvent event) {
        PiercingBloodFovClientState.onComputeFovModifier(event);
    }

    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) {
            if (mc.level == null) {
                ClientClashCache.INSTANCE.clear();
            }
            return;
        }
        BlackFlashHudOverlay.onRawKeyInput(event.getKey(), event.getAction());
        // Omnidirectional-dodge double-tap Shift detector. Driven by the RAW key event (not the 20Hz
        // tick poll) so a fast tap is never missed. Runs before the screen-open early return below; it
        // self-gates on mc.screen == null, so it simply won't fire while a GUI is open (intended).
        ClientEvents.handleDodgeKeyInput(mc, event);
        if (mc.screen != null) {
            wasKeyDown = ClientEvents.isWheelKeyDown();
            wasDMKeyDown = ClientEvents.isDomainMasteryKeyDown();
            wasGameRulesKeyDown = ClientEvents.isAddonGameRulesKeyDown();
            wasMartialKeyDown = ClientEvents.isMartialTrainingKeyDown();
            wasQuestKeyDown = ClientEvents.isQuestKeyDown();
            return;
        }
        boolean isDown = ClientEvents.isWheelKeyDown();
        if (isDown && !wasKeyDown) {
            ClientEvents.openWheel(mc);
        }
        wasKeyDown = isDown;
        boolean isDMDown = ClientEvents.isDomainMasteryKeyDown();
        if (isDMDown && !wasDMKeyDown) {
            ClientEvents.openDomainMastery(mc);
        }
        wasDMKeyDown = isDMDown;
        boolean openedGameRulesFromRawKey = ClientEvents.isAddonGameRulesKeyPress(event);
        if (openedGameRulesFromRawKey) {
            ClientEvents.openAddonGameRules(mc);
            wasGameRulesKeyDown = true;
        } else {
            boolean isGameRulesDown = ClientEvents.isAddonGameRulesKeyDown();
            if (isGameRulesDown && !wasGameRulesKeyDown) {
                ClientEvents.openAddonGameRules(mc);
            }
            wasGameRulesKeyDown = isGameRulesDown;
        }
        boolean isMartialDown = ClientEvents.isMartialTrainingKeyDown();
        if (isMartialDown && !wasMartialKeyDown) {
            ClientEvents.openMartialTraining(mc);
        }
        wasMartialKeyDown = isMartialDown;
        boolean isQuestDown = ClientEvents.isQuestKeyDown();
        if (isQuestDown && !wasQuestKeyDown) {
            ClientEvents.openQuests(mc);
        }
        wasQuestKeyDown = isQuestDown;
    }

    private static void openWheel(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null) {
            return;
        }
        if (mc.screen instanceof SkillWheelScreen || mc.screen instanceof DomainMasteryScreen || mc.screen instanceof AddonGameRulesScreen || mc.screen instanceof MartialTrainingScreen) {
            return;
        }
        ModNetworking.CHANNEL.sendToServer(new ModNetworking.RequestWheelPacket());
    }

    private static void openDomainMastery(Minecraft mc) {
        if (mc.screen != null) {
            return;
        }
        if (mc.screen instanceof DomainMasteryScreen || mc.screen instanceof SkillWheelScreen || mc.screen instanceof AddonGameRulesScreen || mc.screen instanceof MartialTrainingScreen) {
            return;
        }
        ModNetworking.CHANNEL.sendToServer(new ModNetworking.DomainMasteryOpenPacket());
    }

    private static void openMartialTraining(Minecraft mc) {
        if (mc.screen != null) {
            return;
        }
        if (mc.screen instanceof MartialTrainingScreen || mc.screen instanceof DomainMasteryScreen || mc.screen instanceof SkillWheelScreen || mc.screen instanceof AddonGameRulesScreen) {
            return;
        }
        ModNetworking.CHANNEL.sendToServer(new ModNetworking.MartialTrainingOpenPacket());
    }

    private static void openQuests(Minecraft mc) {
        if (mc.player == null || mc.screen != null || mc.level == null) {
            return;
        }
        if (mc.screen instanceof QuestScreen || mc.screen instanceof MartialTrainingScreen || mc.screen instanceof DomainMasteryScreen || mc.screen instanceof SkillWheelScreen || mc.screen instanceof AddonGameRulesScreen) {
            return;
        }
        // Quest_System gamerule disabled -> Quest_UI stays fully hidden / does not open.
        boolean questsEnabled = AddonGameRules.clientEnabled(mc.level, AddonGameRules.QUEST_SYSTEM_ENABLED);
        if (!net.mcreator.jujutsucraft.addon.ui.HudVisibility.questUiVisible(questsEnabled)) {
            return;
        }
        // UI-only open path: render directly from the already-synced ClientMartialCache.quests.
        ClientPacketHandler.openQuestScreen();
    }

    private static void openAddonGameRules(Minecraft mc) {
        if (mc.screen != null) {
            return;
        }
        if (mc.screen instanceof AddonGameRulesScreen || mc.screen instanceof DomainMasteryScreen || mc.screen instanceof SkillWheelScreen || mc.screen instanceof MartialTrainingScreen) {
            return;
        }
        ModNetworking.CHANNEL.sendToServer(new ModNetworking.RequestAddonGameRulesPacket());
    }

    private static boolean isWheelKeyDown() {
        if (SKILL_WHEEL_KEY == null || !SKILL_WHEEL_KEY.getKeyConflictContext().isActive()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return false;
        }
        long window = mc.getWindow().getWindow();
        InputConstants.Key key = SKILL_WHEEL_KEY.getKey();
        return InputConstants.isKeyDown(window, key.getValue());
    }

    public static boolean isWheelKey(int keyCode, int scanCode) {
        if (SKILL_WHEEL_KEY == null) {
            return false;
        }
        return SKILL_WHEEL_KEY.getKey().getValue() == keyCode;
    }

    private static boolean isDomainMasteryKeyDown() {
        if (DOMAIN_MASTERY_KEY == null || !DOMAIN_MASTERY_KEY.getKeyConflictContext().isActive()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return false;
        }
        long window = mc.getWindow().getWindow();
        InputConstants.Key key = DOMAIN_MASTERY_KEY.getKey();
        return InputConstants.isKeyDown(window, key.getValue());
    }

    private static boolean isAddonGameRulesKeyDown() {
        if (ADDON_GAMERULES_KEY == null || !ADDON_GAMERULES_KEY.getKeyConflictContext().isActive()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return false;
        }
        long window = mc.getWindow().getWindow();
        InputConstants.Key key = ADDON_GAMERULES_KEY.getKey();
        return InputConstants.isKeyDown(window, key.getValue());
    }

    private static boolean isAddonGameRulesKeyPress(InputEvent.Key event) {
        if (event == null || event.getAction() != GLFW.GLFW_PRESS || ADDON_GAMERULES_KEY == null
                || !ADDON_GAMERULES_KEY.getKeyConflictContext().isActive()) {
            return false;
        }
        InputConstants.Key bound = ADDON_GAMERULES_KEY.getKey();
        if (bound.getType() == InputConstants.Type.KEYSYM && bound.getValue() == event.getKey()) {
            return true;
        }
        return event.getKey() == GLFW.GLFW_KEY_PERIOD || event.getKey() == GLFW.GLFW_KEY_KP_DECIMAL;
    }

    private static boolean isMartialTrainingKeyDown() {
        if (MARTIAL_TRAINING_KEY == null || !MARTIAL_TRAINING_KEY.getKeyConflictContext().isActive()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return false;
        }
        long window = mc.getWindow().getWindow();
        InputConstants.Key key = MARTIAL_TRAINING_KEY.getKey();
        return InputConstants.isKeyDown(window, key.getValue());
    }

    private static boolean isQuestKeyDown() {
        if (QUEST_KEY == null || !QUEST_KEY.getKeyConflictContext().isActive()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return false;
        }
        long window = mc.getWindow().getWindow();
        InputConstants.Key key = QUEST_KEY.getKey();
        return InputConstants.isKeyDown(window, key.getValue());
    }

    @Mod.EventBusSubscriber(modid = "jjkblueredpurple", value = {Dist.CLIENT}, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            ClientClashCache.registerClientHandler();
            SKILL_WHEEL_KEY = new KeyMapping("key.jjkblueredpurple.skill_wheel", (IKeyConflictContext) KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, 258, "key.categories.jjkblueredpurple");
            event.register(SKILL_WHEEL_KEY);
            DOMAIN_MASTERY_KEY = new KeyMapping("key.jjkblueredpurple.domain_mastery", (IKeyConflictContext) KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, 44, "key.categories.jjkblueredpurple");
            event.register(DOMAIN_MASTERY_KEY);
            ADDON_GAMERULES_KEY = new KeyMapping("key.jjkblueredpurple.addon_gamerules", (IKeyConflictContext) KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, 46, "key.categories.jjkblueredpurple");
            event.register(ADDON_GAMERULES_KEY);
            MARTIAL_TRAINING_KEY = new KeyMapping("key.jjkblueredpurple.martial_training", (IKeyConflictContext) KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, 75, "key.categories.jjkblueredpurple");
            event.register(MARTIAL_TRAINING_KEY);
            QUEST_KEY = new KeyMapping("key.jjkblueredpurple.quest_ui", (IKeyConflictContext) KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, 74, "key.categories.jjkblueredpurple");
            event.register(QUEST_KEY);
        }

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll(ClashHudOverlay.OVERLAY_ID, ClashHudOverlay.INSTANCE);
            // Reworked Combo_HUD (task 15): thin-line indicators + pop/milestone/decay animation + the
            // Dodge_Cooldown_Line and DodgeFeedback flash. Registered here so it replaces the old
            // top-level martial_combo overlay (now removed) under the same "martial_combo" id.
            event.registerAboveAll(net.mcreator.jujutsucraft.addon.ui.ComboHudOverlay.OVERLAY_ID,
                    net.mcreator.jujutsucraft.addon.ui.ComboHudOverlay.INSTANCE);
            event.registerAboveAll(net.mcreator.jujutsucraft.addon.ui.DomainLeashHudOverlay.OVERLAY_ID,
                    net.mcreator.jujutsucraft.addon.ui.DomainLeashHudOverlay.INSTANCE);
            event.registerAboveAll(
                    net.mcreator.jujutsucraft.addon.tenshadows.client.OxMomentumHudOverlay.OVERLAY_ID,
                    net.mcreator.jujutsucraft.addon.tenshadows.client.OxMomentumHudOverlay.INSTANCE);
            event.registerAboveAll(
                    net.mcreator.jujutsucraft.addon.tenshadows.client.ElephantImpactHudOverlay.OVERLAY_ID,
                    net.mcreator.jujutsucraft.addon.tenshadows.client.ElephantImpactHudOverlay.INSTANCE);
        }

        @SubscribeEvent
        public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer((EntityType) LimbEntityRegistry.SEVERED_LIMB.get(), SeveredLimbRenderer::new);
            // The shrine collision platform is purely a physics surface; render it as nothing.
            event.registerEntityRenderer((EntityType) LimbEntityRegistry.SHRINE_PLATFORM.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
            event.registerEntityRenderer((EntityType) LimbEntityRegistry.BLOOD_SHARD.get(), BloodShardRenderer::new);
        }

        @SubscribeEvent
        public static void registerParticleProviders(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(PiercingBloodParticles.BLOOD_GLOW.get(), BloodParticleProviders.Glow::new);
            event.registerSpriteSet(PiercingBloodParticles.BLOOD_ARROW.get(), BloodParticleProviders.Arrow::new);
            event.registerSpriteSet(PiercingBloodParticles.BLOOD_IMPACT_FLASH.get(), BloodParticleProviders.ImpactFlash::new);
            event.registerSpriteSet(PiercingBloodParticles.BLOOD_ENTITY_IMPACT.get(), BloodParticleProviders.EntityImpact::new);
            event.registerSpriteSet(PiercingBloodParticles.BLOOD_BLOCK_IMPACT.get(), BloodParticleProviders.BlockImpact::new);
            event.registerSpriteSet(PiercingWaterParticles.GLOW.get(), PiercingWaterParticleProviders.Glow::new);
            event.registerSpriteSet(PiercingWaterParticles.ENTITY_IMPACT.get(), PiercingWaterParticleProviders.EntityImpact::new);
            event.registerSpriteSet(PiercingWaterParticles.BLOCK_IMPACT.get(), PiercingWaterParticleProviders.BlockImpact::new);
        }

        @SubscribeEvent
        public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
            for (String skinName : event.getSkins()) {
                LivingEntityRenderer renderer = event.getSkin(skinName);
                if (renderer == null) {
                    continue;
                }
                LivingEntityRenderer livingRenderer = renderer;
                livingRenderer.addLayer((RenderLayer) new LimbRegrowthLayer((RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>) livingRenderer));
            }
        }
    }
}
