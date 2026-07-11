package net.mcreator.jujutsucraft.addon.limb;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.mcreator.jujutsucraft.addon.limb.ClientLimbCache;
import net.mcreator.jujutsucraft.addon.limb.LimbState;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-side render hook that hides severed or still-regenerating model parts.
 *
 * <p>The handler reads cached limb snapshots sent from the server and updates player/humanoid model
 * visibility just before rendering, allowing the limb system to affect first- and third-person visuals.</p>
 */
@Mod.EventBusSubscriber(modid="jjkblueredpurple", value={Dist.CLIENT})
public class LimbRenderHandler {
    private static final Set<ModelPart> HIDDEN_NAMED_PARTS = Collections.newSetFromMap(new WeakHashMap<ModelPart, Boolean>());
    private static volatile Field modelPartChildrenField;

    /**
     * Clears cached limb snapshots when the local player respawns.
     *
     * @param event Forge respawn event
     */
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        ClientLimbCache.clear();
    }

    /**
     * Applies limb visibility changes before a living entity is rendered.
     *
     * @param event pre-render hook for living entities
     */
    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        EntityModel model = event.getRenderer().getModel();
        if (!(entity instanceof Player) && !JjcNpcLimbAllowlist.isAllowedNpc(entity)) {
            LimbRenderHandler.resetUnsupportedModelVisibility(model);
            return;
        }
        ClientLimbCache.EntityLimbSnapshot snapshot = ClientLimbCache.get(entity.getId());
        boolean supportsBareSkinDelay = entity instanceof Player;
        boolean anyDelay = supportsBareSkinDelay && LimbRegrowthClientState.hasAnyDelay(entity.getId());
        if (snapshot == null && !anyDelay) {
            LimbRenderHandler.resetUnsupportedModelVisibility(model);
            return;
        }
        if (model instanceof PlayerModel) {
            PlayerModel pm = (PlayerModel)model;
            LimbRenderHandler.applyPreVisibility(pm, snapshot, entity.getId(), supportsBareSkinDelay);
        } else if (model instanceof HumanoidModel && snapshot != null) {
            HumanoidModel hm = (HumanoidModel)model;
            LimbRenderHandler.applyHumanoidModelVisibility(hm, snapshot);
        } else if (snapshot != null) {
            LimbRenderHandler.applyNamedModelPartVisibility(model, snapshot);
        }
    }

    private static void resetUnsupportedModelVisibility(EntityModel<?> model) {
        if (model instanceof HumanoidModel<?> humanoid) {
            LimbRenderHandler.resetModelPart(humanoid.leftArm);
            LimbRenderHandler.resetModelPart(humanoid.rightArm);
            LimbRenderHandler.resetModelPart(humanoid.leftLeg);
            LimbRenderHandler.resetModelPart(humanoid.rightLeg);
            LimbRenderHandler.resetModelPart(humanoid.head);
            LimbRenderHandler.resetModelPart(humanoid.body);
        }
        LimbRenderHandler.resetNamedModelPartVisibility(model);
    }

    /**
     * Applies visibility and scale changes to player models, including overlay layers.
     *
     * @param model player model about to render
     * @param snapshot cached limb state for the rendered entity, may be {@code null} during the
     *        post-regrowth bare-skin delay
     * @param entityId rendered entity id, used to query the clothing-delay window
     * @param supportsBareSkinDelay whether the regrowth skin layer exists for this entity
     */
    private static void applyPreVisibility(PlayerModel<?> model, ClientLimbCache.EntityLimbSnapshot snapshot, int entityId, boolean supportsBareSkinDelay) {
        for (LimbType type : LimbType.values()) {
            ModelPart part = LimbRenderHandler.getModelPart(model, type);
            ModelPart overlay = LimbRenderHandler.getOverlayPart(model, type);
            LimbState state = snapshot != null ? snapshot.getState(type) : LimbState.INTACT;
            if (state == LimbState.SEVERED || state == LimbState.REVERSING) {
                // Severed and reversing limbs are owned entirely by the regrowth layer; hide the base
                // skin and its clothing/overlay so they never show through the regrowing tissue.
                part.visible = false;
                if (overlay == null) continue;
                overlay.visible = false;
                continue;
            }
            if (supportsBareSkinDelay && LimbRegrowthClientState.isInClothingDelay(entityId, type)) {
                // The limb has finished regrowing but is still bare skin: keep clothing hidden while
                // the regrowth layer draws the fresh skin, until the delay window elapses.
                part.visible = false;
                if (overlay == null) continue;
                overlay.visible = false;
                continue;
            }
            // Intact limbs (and limbs past their bare-skin delay) render normally at full scale.
            part.visible = true;
            part.xScale = 1.0f;
            part.yScale = 1.0f;
            part.zScale = 1.0f;
            if (overlay == null) continue;
            overlay.visible = true;
            overlay.xScale = 1.0f;
            overlay.yScale = 1.0f;
            overlay.zScale = 1.0f;
        }
    }

    /**
     * Applies simple limb visibility to generic humanoid models that do not expose overlay parts.
     *
     * @param model humanoid model about to render
     * @param snapshot cached limb state for the rendered entity
     */
    private static void applyHumanoidModelVisibility(HumanoidModel<?> model, ClientLimbCache.EntityLimbSnapshot snapshot) {
        LimbRenderHandler.applyNpcModelPartState(model.leftArm, snapshot, LimbType.LEFT_ARM);
        LimbRenderHandler.applyNpcModelPartState(model.rightArm, snapshot, LimbType.RIGHT_ARM);
        LimbRenderHandler.applyNpcModelPartState(model.leftLeg, snapshot, LimbType.LEFT_LEG);
        LimbRenderHandler.applyNpcModelPartState(model.rightLeg, snapshot, LimbType.RIGHT_LEG);
        LimbRenderHandler.applyNpcModelPartState(model.head, snapshot, LimbType.HEAD);
        LimbRenderHandler.applyNpcModelPartState(model.body, snapshot, LimbType.BODY);
    }

    private static void applyNpcModelPartState(ModelPart part, ClientLimbCache.EntityLimbSnapshot snapshot, LimbType type) {
        if (part == null || snapshot == null || type == null) {
            return;
        }
        LimbState state = snapshot.getState(type);
        if (state == LimbState.SEVERED) {
            part.visible = false;
            LimbRenderHandler.setPartScale(part, 1.0f);
            return;
        }
        if (state == LimbState.REVERSING) {
            part.visible = true;
            LimbRenderHandler.setPartScale(part, LimbRenderHandler.regrowthScale(snapshot.getRegenProgress(type)));
            return;
        }
        part.visible = true;
        LimbRenderHandler.setPartScale(part, 1.0f);
    }

    private static float regrowthScale(float progress) {
        float clamped = Math.max(0.0f, Math.min(1.0f, progress));
        return 0.08f + 0.92f * clamped;
    }

    private static void setPartScale(ModelPart part, float scale) {
        part.xScale = scale;
        part.yScale = scale;
        part.zScale = scale;
    }

    private static void resetModelPart(ModelPart part) {
        if (part == null) {
            return;
        }
        part.visible = true;
        LimbRenderHandler.setPartScale(part, 1.0f);
    }

    private static void applyNamedModelPartVisibility(EntityModel<?> model, ClientLimbCache.EntityLimbSnapshot snapshot) {
        IdentityHashMap<ModelPart, Boolean> visited = new IdentityHashMap<ModelPart, Boolean>();
        Class<?> current = model.getClass();
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (!ModelPart.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(model);
                    if (value instanceof ModelPart part) {
                        LimbRenderHandler.applyNamedPartRecursive(part, field.getName(), snapshot, visited);
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // Some generated model fields may be inaccessible under a different runtime mapper.
                }
            }
            current = current.getSuperclass();
        }
    }

    private static void resetNamedModelPartVisibility(EntityModel<?> model) {
        if (model == null) {
            return;
        }
        IdentityHashMap<ModelPart, Boolean> visited = new IdentityHashMap<ModelPart, Boolean>();
        Class<?> current = model.getClass();
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (!ModelPart.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(model);
                    if (value instanceof ModelPart part) {
                        LimbRenderHandler.resetNamedPartRecursive(part, visited);
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
            }
            current = current.getSuperclass();
        }
    }

    private static void resetNamedPartRecursive(ModelPart part, IdentityHashMap<ModelPart, Boolean> visited) {
        if (part == null || visited.put(part, Boolean.TRUE) != null) {
            return;
        }
        if (HIDDEN_NAMED_PARTS.remove(part)) {
            part.visible = true;
        }
        LimbRenderHandler.setPartScale(part, 1.0f);
        for (ModelPart child : LimbRenderHandler.getModelPartChildren(part).values()) {
            LimbRenderHandler.resetNamedPartRecursive(child, visited);
        }
    }

    private static void applyNamedPartRecursive(ModelPart part, String name, ClientLimbCache.EntityLimbSnapshot snapshot, IdentityHashMap<ModelPart, Boolean> visited) {
        if (part == null || visited.put(part, Boolean.TRUE) != null) {
            return;
        }
        LimbType matched = LimbRenderHandler.matchNamedPartToLimb(name);
        if (matched != null) {
            LimbRenderHandler.setNamedPartState(part, snapshot, matched);
        }
        for (Map.Entry<String, ModelPart> child : LimbRenderHandler.getModelPartChildren(part).entrySet()) {
            LimbRenderHandler.applyNamedPartRecursive(child.getValue(), child.getKey(), snapshot, visited);
        }
    }

    private static LimbType matchNamedPartToLimb(String name) {
        if (name == null) {
            return null;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        boolean left = lower.contains("left") || lower.endsWith("_l") || lower.endsWith("left");
        boolean right = lower.contains("right") || lower.endsWith("_r") || lower.endsWith("right");
        if (left && LimbRenderHandler.nameContainsAny(lower, "arm", "hand", "finger", "wing", "feather", "tentacle", "pincer", "fin")) {
            return LimbType.LEFT_ARM;
        }
        if (right && LimbRenderHandler.nameContainsAny(lower, "arm", "hand", "finger", "wing", "feather", "tentacle", "pincer", "fin")) {
            return LimbType.RIGHT_ARM;
        }
        if (left && LimbRenderHandler.nameContainsAny(lower, "leg", "foot", "boot", "claw")) {
            return LimbType.LEFT_LEG;
        }
        if (right && LimbRenderHandler.nameContainsAny(lower, "leg", "foot", "boot", "claw")) {
            return LimbType.RIGHT_LEG;
        }
        if (LimbRenderHandler.nameContainsAny(lower, "head", "face", "hair", "eye", "jaw", "mouth", "tooth", "teeth", "horn", "beak", "skull")) {
            return LimbType.HEAD;
        }
        if (lower.equals("body") || lower.equals("allbody") || lower.contains("body") || lower.contains("torso")
                || lower.contains("chest") || lower.contains("abdomen") || lower.contains("tail")
                || lower.contains("fin") || lower.contains("tentacle") || lower.contains("feather")) {
            return LimbType.BODY;
        }
        return null;
    }

    private static boolean nameContainsAny(String lower, String ... tokens) {
        for (String token : tokens) {
            if (lower.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, ModelPart> getModelPartChildren(ModelPart part) {
        Field field = LimbRenderHandler.modelPartChildrenField;
        if (field == null) {
            field = LimbRenderHandler.findModelPartChildrenField();
            LimbRenderHandler.modelPartChildrenField = field;
        }
        if (field == null) {
            return Collections.emptyMap();
        }
        try {
            Object value = field.get(part);
            if (value instanceof Map<?, ?> raw) {
                IdentityHashMap<String, ModelPart> children = new IdentityHashMap<String, ModelPart>();
                for (Map.Entry<?, ?> entry : raw.entrySet()) {
                    if (entry.getKey() instanceof String key && entry.getValue() instanceof ModelPart child) {
                        children.put(key, child);
                    }
                }
                return children;
            }
        } catch (IllegalAccessException | RuntimeException ignored) {
        }
        return Collections.emptyMap();
    }

    private static Field findModelPartChildrenField() {
        for (Field field : ModelPart.class.getDeclaredFields()) {
            if (!Map.class.isAssignableFrom(field.getType())) {
                continue;
            }
            try {
                field.setAccessible(true);
                return field;
            } catch (RuntimeException ignored) {
            }
        }
        return null;
    }

    private static void setNamedPartHidden(ModelPart part, boolean hidden) {
        if (hidden) {
            part.visible = false;
            HIDDEN_NAMED_PARTS.add(part);
            return;
        }
        if (HIDDEN_NAMED_PARTS.remove(part)) {
            part.visible = true;
        }
    }

    private static void setNamedPartState(ModelPart part, ClientLimbCache.EntityLimbSnapshot snapshot, LimbType type) {
        LimbState state = snapshot.getState(type);
        if (state == LimbState.SEVERED) {
            LimbRenderHandler.setNamedPartHidden(part, true);
            LimbRenderHandler.setPartScale(part, 1.0f);
            return;
        }
        LimbRenderHandler.setNamedPartHidden(part, false);
        LimbRenderHandler.setPartScale(part, state == LimbState.REVERSING ? LimbRenderHandler.regrowthScale(snapshot.getRegenProgress(type)) : 1.0f);
    }

    /**
     * Maps a tracked limb type to its matching player model part.
     *
     * @param model player model being queried
     * @param type limb type to resolve
     * @return matching base model part
     */
    private static ModelPart getModelPart(PlayerModel<?> model, LimbType type) {
        return switch (type) {
            default -> throw new IncompatibleClassChangeError();
            case LEFT_ARM -> model.leftArm;
            case RIGHT_ARM -> model.rightArm;
            case LEFT_LEG -> model.leftLeg;
            case RIGHT_LEG -> model.rightLeg;
            case HEAD -> model.head;
            case BODY -> model.body;
        };
    }

    /**
     * Maps a tracked limb type to its matching outerwear overlay part.
     *
     * @param model player model being queried
     * @param type limb type to resolve
     * @return matching overlay part, or the head hat layer for the head
     */
    private static ModelPart getOverlayPart(PlayerModel<?> model, LimbType type) {
        return switch (type) {
            default -> throw new IncompatibleClassChangeError();
            case LEFT_ARM -> model.leftSleeve;
            case RIGHT_ARM -> model.rightSleeve;
            case LEFT_LEG -> model.leftPants;
            case RIGHT_LEG -> model.rightPants;
            case HEAD -> model.hat;
            case BODY -> model.jacket;
        };
    }
}
