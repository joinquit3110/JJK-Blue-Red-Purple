package net.mcreator.jujutsucraft.addon.limb;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.mcreator.jujutsucraft.client.model.Modelsukuna_body;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.util.RenderUtils;

/**
 * Client renderer for {@link net.mcreator.jujutsucraft.addon.limb.SeveredLimbEntity}.
 *
 * <p>Player limbs use the real client skin/slim model when available. NPC limbs first try to reuse
 * the source entity's current renderer/model so the detached piece keeps the mob's texture and shape;
 * default Steve/Alex rendering is kept only as the last fallback.</p>
 */
public class SeveredLimbRenderer
extends EntityRenderer<SeveredLimbEntity> {
    private static final int OWNER_RENDER_CACHE_TICKS = 240;
    private static final ResourceLocation SUKUNA_PERFECT_TEXTURE = new ResourceLocation("jujutsucraft", "textures/entities/sukuna_perfect.png");
    private static final Map<UUID, CachedOwner> OWNER_RENDER_CACHE = new ConcurrentHashMap<UUID, CachedOwner>();
    private static volatile Field modelPartChildrenField;
    /** Standard-width player model used for player fallback detached limbs. */
    private final PlayerModel<Player> wideModel;
    /** Slim player model used when the source player uses the slim arm layout. */
    private final PlayerModel<Player> slimModel;
    /** Sukuna Perfect's extra arm pair is part of the chest armor model, not human.geo. */
    private final Modelsukuna_body<Entity> sukunaPerfectBodyModel;

    public SeveredLimbRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.wideModel = new PlayerModel<Player>(ctx.getModelSet().bakeLayer(ModelLayers.PLAYER), false);
        this.slimModel = new PlayerModel<Player>(ctx.getModelSet().bakeLayer(ModelLayers.PLAYER_SLIM), true);
        this.sukunaPerfectBodyModel = new Modelsukuna_body<Entity>(ctx.getModelSet().bakeLayer(Modelsukuna_body.LAYER_LOCATION));
    }

    public void render(SeveredLimbEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        LimbType limbType = entity.getLimbType();
        if (limbType == null) {
            return;
        }
        LivingEntity owner = this.resolveRenderableOwner(entity);
        if (this.isKnownNonPlayerOwner(entity, owner)) {
            if (owner != null && this.renderOwnerModelLimb(entity, limbType, owner, partialTick, poseStack, bufferSource, packedLight)) {
                super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
            }
            return;
        }
        this.renderPlayerModelLimb(entity, limbType, owner, partialTick, poseStack, bufferSource, packedLight);
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private void renderPlayerModelLimb(SeveredLimbEntity entity, LimbType limbType, LivingEntity owner, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        PlayerModel<Player> model = this.isSlimPlayerModel(entity, owner) ? this.slimModel : this.wideModel;
        this.hideAllParts(model);
        ModelPart mainPart = this.getPartForType(model, limbType);
        ModelPart overlayPart = this.getOverlayForType(model, limbType);
        if (mainPart == null) {
            return;
        }
        ResourceLocation skin = this.getPlayerSkinTexture(entity, owner);
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(skin));
        ModelPartState mainState = ModelPartState.capture(mainPart);
        ModelPartState overlayState = overlayPart != null ? ModelPartState.capture(overlayPart) : null;
        poseStack.pushPose();
        this.applyDetachedTransform(entity, poseStack, 0.9375f, partialTick);
        this.prepareDetachedPart(mainPart);
        mainPart.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
        if (overlayPart != null) {
            this.prepareDetachedPart(overlayPart);
            overlayPart.xRot = mainPart.xRot;
            overlayPart.yRot = mainPart.yRot;
            overlayPart.zRot = mainPart.zRot;
            overlayPart.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
        }
        poseStack.popPose();
        mainState.restore(mainPart);
        if (overlayPart != null && overlayState != null) {
            overlayState.restore(overlayPart);
        }
    }

    private boolean renderOwnerModelLimb(SeveredLimbEntity entity, LimbType limbType, LivingEntity owner, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        EntityRenderer<?> renderer = this.getOwnerRenderer(owner);
        if (renderer == null) {
            return false;
        }
        if (this.renderSukunaPerfectArmorLimb(entity, limbType, owner, partialTick, poseStack, bufferSource, packedLight)) {
            return true;
        }
        if (owner instanceof GeoAnimatable && renderer instanceof GeoRenderer<?> geoRenderer) {
            if (this.renderGeoOwnerLimb(entity, limbType, (GeoAnimatable)owner, geoRenderer, partialTick, poseStack, bufferSource, packedLight)) {
                return true;
            }
        }
        if (renderer instanceof LivingEntityRenderer<?, ?> livingRenderer) {
            return this.renderModelPartOwnerLimb(entity, limbType, owner, livingRenderer, partialTick, poseStack, bufferSource, packedLight);
        }
        return false;
    }

    private boolean renderSukunaPerfectArmorLimb(SeveredLimbEntity entity, LimbType limbType, LivingEntity owner, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        if (!"jujutsucraft:sukuna_perfect".equals(this.ownerTypeId(entity, owner))) {
            return false;
        }
        ModelPart part = switch (limbType) {
            case LEFT_ARM -> this.sukunaPerfectBodyModel.armorLeftArm;
            case RIGHT_ARM -> this.sukunaPerfectBodyModel.armorRightArm;
            case BODY -> this.sukunaPerfectBodyModel.armorBody;
            default -> null;
        };
        if (part == null) {
            return false;
        }
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(SUKUNA_PERFECT_TEXTURE));
        List<ModelPart> roots = Collections.singletonList(part);
        List<ModelPart> stateParts = this.collectModelPartSubtrees(roots);
        List<ModelPartState> states = new ArrayList<ModelPartState>(stateParts.size());
        for (ModelPart statePart : stateParts) {
            states.add(ModelPartState.capture(statePart));
        }
        poseStack.pushPose();
        try {
            this.applyDetachedTransform(entity, poseStack, 0.9375f, partialTick);
            this.unhideModelPartTree(part);
            this.prepareDetachedPart(part);
            part.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
            return true;
        } catch (RuntimeException ex) {
            return false;
        } finally {
            poseStack.popPose();
            for (int i = 0; i < stateParts.size(); ++i) {
                states.get(i).restore(stateParts.get(i));
            }
        }
    }

    private String ownerTypeId(SeveredLimbEntity entity, LivingEntity owner) {
        String stored = entity.getOwnerTypeId();
        if (stored != null && !stored.isEmpty()) {
            return stored;
        }
        ResourceLocation ownerId = JjcNpcLimbAllowlist.getEntityTypeId(owner);
        return ownerId != null ? ownerId.toString() : "";
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private boolean renderModelPartOwnerLimb(SeveredLimbEntity entity, LimbType limbType, LivingEntity owner, LivingEntityRenderer<?, ?> renderer, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        EntityModel<?> model = renderer.getModel();
        if (model == null) {
            return false;
        }
        List<ModelPart> parts = this.collectModelParts(model, limbType);
        if (parts.isEmpty()) {
            return false;
        }
        try {
            EntityModel rawModel = (EntityModel)model;
            rawModel.prepareMobModel(owner, 0.0f, 0.0f, partialTick);
            rawModel.setupAnim(owner, 0.0f, 0.0f, owner.tickCount + partialTick, 0.0f, 0.0f);
        } catch (RuntimeException ignored) {
            // Some custom renderers use non-standard animation assumptions; the last valid pose is fine.
        }
        ResourceLocation texture = this.getRendererTexture(renderer, owner);
        if (texture == null) {
            return false;
        }
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(texture));
        List<ModelPart> stateParts = this.collectModelPartSubtrees(parts);
        List<ModelPartState> states = new ArrayList<ModelPartState>(stateParts.size());
        for (ModelPart part : stateParts) {
            states.add(ModelPartState.capture(part));
        }
        poseStack.pushPose();
        try {
            this.applyDetachedTransform(entity, poseStack, 0.9375f, partialTick);
            for (ModelPart part : parts) {
                this.unhideModelPartTree(part);
                this.prepareDetachedPart(part);
                part.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
            }
            return true;
        } catch (RuntimeException ex) {
            return false;
        } finally {
            poseStack.popPose();
            for (int i = 0; i < stateParts.size(); ++i) {
                states.get(i).restore(stateParts.get(i));
            }
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private boolean renderGeoOwnerLimb(SeveredLimbEntity entity, LimbType limbType, GeoAnimatable animatable, GeoRenderer<?> renderer, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        GeoRenderer rawRenderer = (GeoRenderer)renderer;
        GeoModel rawModel = rawRenderer.getGeoModel();
        if (rawModel == null) {
            return false;
        }
        BakedGeoModel bakedModel;
        try {
            ResourceLocation modelResource = rawModel.getModelResource(animatable);
            bakedModel = rawModel.getBakedModel(modelResource);
        } catch (RuntimeException ex) {
            return false;
        }
        if (bakedModel == null) {
            return false;
        }
        List<GeoBone> bones = this.collectGeoBones(bakedModel, limbType);
        if (bones.isEmpty()) {
            return false;
        }
        ResourceLocation texture;
        try {
            texture = rawRenderer.getTextureLocation(animatable);
        } catch (RuntimeException ex) {
            texture = null;
        }
        if (texture == null) {
            try {
                texture = rawModel.getTextureResource(animatable);
            } catch (RuntimeException ignored) {
                return false;
            }
        }
        RenderType renderType = RenderType.entityCutoutNoCull(texture);
        int overlay;
        try {
            overlay = rawRenderer.getPackedOverlay(animatable, partialTick);
        } catch (RuntimeException ex) {
            overlay = OverlayTexture.NO_OVERLAY;
        }
        VertexConsumer vc = bufferSource.getBuffer(renderType);
        List<GeoBone> stateBones = this.collectGeoBoneSubtrees(bones);
        List<GeoBoneState> states = new ArrayList<GeoBoneState>(stateBones.size());
        for (GeoBone bone : stateBones) {
            states.add(GeoBoneState.capture(bone));
        }
        poseStack.pushPose();
        try {
            this.applyDetachedTransform(entity, poseStack, 0.9375f, partialTick);
            for (GeoBone bone : bones) {
                this.prepareDetachedGeoBoneTree(bone);
                this.renderGeoDetachedBoneTree(rawRenderer, poseStack, bone, vc, packedLight, overlay);
            }
            return true;
        } catch (RuntimeException ex) {
            return false;
        } finally {
            poseStack.popPose();
            for (int i = 0; i < stateBones.size(); ++i) {
                states.get(i).restore(stateBones.get(i));
            }
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void renderGeoDetachedBoneTree(GeoRenderer renderer, PoseStack poseStack, GeoBone bone, VertexConsumer vc, int packedLight, int overlay) {
        if (bone == null || Boolean.TRUE.equals(bone.shouldNeverRender())) {
            return;
        }
        poseStack.pushPose();
        RenderUtils.prepMatrixForBone(poseStack, bone);
        renderer.renderCubesOfBone(poseStack, bone, vc, packedLight, overlay, 1.0f, 1.0f, 1.0f, 1.0f);
        if (!bone.isHidingChildren()) {
            for (GeoBone child : bone.getChildBones()) {
                this.renderGeoDetachedBoneTree(renderer, poseStack, child, vc, packedLight, overlay);
            }
        }
        poseStack.popPose();
    }

    private void applyDetachedTransform(SeveredLimbEntity entity, PoseStack poseStack, float scale, float partialTick) {
        poseStack.scale(-1.0f, -1.0f, 1.0f);
        poseStack.scale(scale, scale, scale);
        poseStack.mulPose(Axis.XP.rotationDegrees(entity.getLimbRotX(partialTick)));
        poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getLimbRotZ(partialTick)));
    }

    private void prepareDetachedPart(ModelPart part) {
        part.visible = true;
        part.skipDraw = false;
        part.x = 0.0f;
        part.y = 0.0f;
        part.z = 0.0f;
    }

    private void unhideModelPartTree(ModelPart part) {
        if (part == null) {
            return;
        }
        part.visible = true;
        part.skipDraw = false;
        for (ModelPart child : this.getModelPartChildren(part).values()) {
            this.unhideModelPartTree(child);
        }
    }

    private void prepareDetachedGeoBoneTree(GeoBone bone) {
        if (bone == null) {
            return;
        }
        if (!Boolean.TRUE.equals(bone.shouldNeverRender())) {
            bone.setHidden(false);
        }
        bone.setChildrenHidden(false);
        bone.setScaleX(1.0f);
        bone.setScaleY(1.0f);
        bone.setScaleZ(1.0f);
        bone.markScaleAsChanged();
        for (GeoBone child : bone.getChildBones()) {
            this.prepareDetachedGeoBoneTree(child);
        }
    }

    private LivingEntity resolveRenderableOwner(SeveredLimbEntity entity) {
        Optional<UUID> ownerUUID = entity.getOwnerUUID();
        if (ownerUUID.isEmpty()) {
            return null;
        }
        UUID uuid = ownerUUID.get();
        LivingEntity liveOwner = this.findLiveOwner(uuid);
        if (liveOwner != null) {
            OWNER_RENDER_CACHE.put(uuid, new CachedOwner(liveOwner, entity.tickCount));
            return liveOwner;
        }
        CachedOwner cached = OWNER_RENDER_CACHE.get(uuid);
        if (cached == null) {
            return null;
        }
        if (entity.tickCount - cached.limbTick > OWNER_RENDER_CACHE_TICKS) {
            OWNER_RENDER_CACHE.remove(uuid);
            return null;
        }
        return cached.owner;
    }

    private LivingEntity findLiveOwner(UUID uuid) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return null;
        }
        Player player = level.getPlayerByUUID(uuid);
        if (player != null) {
            return (LivingEntity)player;
        }
        for (Entity candidate : level.entitiesForRendering()) {
            if (candidate instanceof LivingEntity living && uuid.equals(candidate.getUUID())) {
                return living;
            }
        }
        return null;
    }

    private EntityRenderer<?> getOwnerRenderer(LivingEntity owner) {
        try {
            return Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(owner);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private ResourceLocation getRendererTexture(EntityRenderer<?> renderer, LivingEntity owner) {
        try {
            return ((EntityRenderer)renderer).getTextureLocation(owner);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private boolean isSlimPlayerModel(SeveredLimbEntity entity, LivingEntity owner) {
        if (owner instanceof AbstractClientPlayer clientPlayer) {
            return "slim".equals(clientPlayer.getModelName());
        }
        Optional<UUID> ownerUUID = entity.getOwnerUUID();
        if (ownerUUID.isPresent()) {
            PlayerInfo info = this.getPlayerInfo(ownerUUID.get());
            if (info != null) {
                return "slim".equals(info.getModelName());
            }
        }
        return entity.isSlimModel();
    }

    private ResourceLocation getPlayerSkinTexture(SeveredLimbEntity entity, LivingEntity owner) {
        if (owner instanceof AbstractClientPlayer clientPlayer) {
            return clientPlayer.getSkinTextureLocation();
        }
        Optional<UUID> ownerUUID = entity.getOwnerUUID();
        if (ownerUUID.isPresent()) {
            PlayerInfo info = this.getPlayerInfo(ownerUUID.get());
            if (info != null) {
                return info.getSkinLocation();
            }
            return DefaultPlayerSkin.getDefaultSkin(ownerUUID.get());
        }
        return DefaultPlayerSkin.getDefaultSkin(UUID.nameUUIDFromBytes(new byte[0]));
    }

    private PlayerInfo getPlayerInfo(UUID uuid) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) {
            return null;
        }
        return mc.getConnection().getPlayerInfo(uuid);
    }

    private boolean isKnownNonPlayerOwner(SeveredLimbEntity entity, LivingEntity owner) {
        if (owner != null) {
            return !(owner instanceof Player);
        }
        String ownerTypeId = entity.getOwnerTypeId();
        return ownerTypeId != null && !ownerTypeId.isEmpty() && !"minecraft:player".equals(ownerTypeId);
    }

    private void hideAllParts(PlayerModel<Player> model) {
        model.head.visible = false;
        model.hat.visible = false;
        model.body.visible = false;
        model.leftPants.visible = false;
        model.leftArm.visible = false;
        model.leftSleeve.visible = false;
        model.rightArm.visible = false;
        model.rightSleeve.visible = false;
        model.leftLeg.visible = false;
        model.rightLeg.visible = false;
        model.rightPants.visible = false;
        model.jacket.visible = false;
    }

    private ModelPart getPartForType(PlayerModel<Player> model, LimbType type) {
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

    private ModelPart getOverlayForType(PlayerModel<Player> model, LimbType type) {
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

    private List<ModelPart> collectModelParts(EntityModel<?> model, LimbType limbType) {
        if (model instanceof HumanoidModel<?> humanoid) {
            ModelPart part = switch (limbType) {
                default -> throw new IncompatibleClassChangeError();
                case LEFT_ARM -> humanoid.leftArm;
                case RIGHT_ARM -> humanoid.rightArm;
                case LEFT_LEG -> humanoid.leftLeg;
                case RIGHT_LEG -> humanoid.rightLeg;
                case HEAD -> humanoid.head;
                case BODY -> humanoid.body;
            };
            return part == null ? Collections.emptyList() : Collections.singletonList(part);
        }
        ArrayList<ModelPart> result = new ArrayList<ModelPart>();
        Set<ModelPart> added = Collections.newSetFromMap(new IdentityHashMap<ModelPart, Boolean>());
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
                        this.collectModelPartRecursive(part, field.getName(), limbType, result, added, new IdentityHashMap<ModelPart, Boolean>());
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // Generated model fields can differ by mappings/mod version.
                }
            }
            current = current.getSuperclass();
        }
        return result;
    }

    private List<ModelPart> collectModelPartSubtrees(List<ModelPart> roots) {
        ArrayList<ModelPart> result = new ArrayList<ModelPart>();
        Set<ModelPart> added = Collections.newSetFromMap(new IdentityHashMap<ModelPart, Boolean>());
        for (ModelPart root : roots) {
            this.collectModelPartSubtreeRecursive(root, result, added);
        }
        return result;
    }

    private void collectModelPartSubtreeRecursive(ModelPart part, List<ModelPart> result, Set<ModelPart> added) {
        if (part == null || !added.add(part)) {
            return;
        }
        result.add(part);
        for (ModelPart child : this.getModelPartChildren(part).values()) {
            this.collectModelPartSubtreeRecursive(child, result, added);
        }
    }

    private void collectModelPartRecursive(ModelPart part, String name, LimbType limbType, List<ModelPart> result, Set<ModelPart> added, IdentityHashMap<ModelPart, Boolean> visited) {
        if (part == null || visited.put(part, Boolean.TRUE) != null) {
            return;
        }
        if (SeveredLimbRenderer.nameMatchesLimb(name, limbType)) {
            if (added.add(part)) {
                result.add(part);
            }
            return;
        }
        for (Map.Entry<String, ModelPart> child : this.getModelPartChildren(part).entrySet()) {
            this.collectModelPartRecursive(child.getValue(), child.getKey(), limbType, result, added, visited);
        }
    }

    private Map<String, ModelPart> getModelPartChildren(ModelPart part) {
        Field field = modelPartChildrenField;
        if (field == null) {
            field = SeveredLimbRenderer.findModelPartChildrenField();
            modelPartChildrenField = field;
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

    private List<GeoBone> collectGeoBones(BakedGeoModel model, LimbType limbType) {
        ArrayList<GeoBone> result = new ArrayList<GeoBone>();
        Set<GeoBone> added = Collections.newSetFromMap(new IdentityHashMap<GeoBone, Boolean>());
        for (GeoBone bone : model.topLevelBones()) {
            this.collectGeoBoneRecursive(bone, limbType, result, added);
        }
        return result;
    }

    private List<GeoBone> collectGeoBoneSubtrees(List<GeoBone> roots) {
        ArrayList<GeoBone> result = new ArrayList<GeoBone>();
        Set<GeoBone> added = Collections.newSetFromMap(new IdentityHashMap<GeoBone, Boolean>());
        for (GeoBone root : roots) {
            this.collectGeoBoneSubtreeRecursive(root, result, added);
        }
        return result;
    }

    private void collectGeoBoneSubtreeRecursive(GeoBone bone, List<GeoBone> result, Set<GeoBone> added) {
        if (bone == null || !added.add(bone)) {
            return;
        }
        result.add(bone);
        for (GeoBone child : bone.getChildBones()) {
            this.collectGeoBoneSubtreeRecursive(child, result, added);
        }
    }

    private void collectGeoBoneRecursive(GeoBone bone, LimbType limbType, List<GeoBone> result, Set<GeoBone> added) {
        if (bone == null) {
            return;
        }
        if (limbType == LimbType.BODY && SeveredLimbRenderer.isGeoRootBodyBone(bone)) {
            for (GeoBone child : bone.getChildBones()) {
                this.collectGeoBoneRecursive(child, limbType, result, added);
            }
            return;
        }
        if (SeveredLimbRenderer.nameMatchesLimb(bone.getName(), limbType)) {
            if (added.add(bone)) {
                result.add(bone);
            }
            return;
        }
        for (GeoBone child : bone.getChildBones()) {
            this.collectGeoBoneRecursive(child, limbType, result, added);
        }
    }

    private static boolean isGeoRootBodyBone(GeoBone bone) {
        if (bone == null || bone.getName() == null || !"body".equals(bone.getName().toLowerCase(Locale.ROOT))) {
            return false;
        }
        for (GeoBone child : bone.getChildBones()) {
            String childName = child.getName();
            if (childName == null) {
                continue;
            }
            String lower = childName.toLowerCase(Locale.ROOT);
            if (lower.contains("torso") || lower.contains("head") || lower.contains("arm") || lower.contains("leg")) {
                return true;
            }
        }
        return false;
    }

    private static boolean nameMatchesLimb(String name, LimbType type) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        boolean left = lower.contains("left") || lower.endsWith("_l") || lower.endsWith("left");
        boolean right = lower.contains("right") || lower.endsWith("_r") || lower.endsWith("right");
        boolean sideSpecific = left || right;
        boolean sideLimb = containsAny(lower, "arm", "hand", "finger", "wing", "feather", "tentacle", "pincer", "fin", "leg", "foot", "boot", "claw");
        boolean headPart = containsAny(lower, "head", "face", "hair", "eye", "jaw", "mouth", "tooth", "teeth", "horn", "beak", "skull");
        return switch (type) {
            case LEFT_ARM -> left && containsAny(lower, "arm", "hand", "finger", "wing", "feather", "tentacle", "pincer", "fin");
            case RIGHT_ARM -> right && containsAny(lower, "arm", "hand", "finger", "wing", "feather", "tentacle", "pincer", "fin");
            case LEFT_LEG -> left && containsAny(lower, "leg", "foot", "boot", "claw");
            case RIGHT_LEG -> right && containsAny(lower, "leg", "foot", "boot", "claw");
            case HEAD -> headPart;
            case BODY -> !headPart && !(sideSpecific && sideLimb) && (lower.equals("body") || lower.equals("allbody") || containsAny(lower, "body", "torso", "chest", "abdomen", "tail", "fin", "tentacle", "feather"));
        };
    }

    private static boolean containsAny(String lower, String ... tokens) {
        for (String token : tokens) {
            if (lower.contains(token)) {
                return true;
            }
        }
        return false;
    }

    public ResourceLocation getTextureLocation(SeveredLimbEntity entity) {
        LivingEntity owner = this.resolveRenderableOwner(entity);
        if (owner != null && !(owner instanceof Player)) {
            EntityRenderer<?> renderer = this.getOwnerRenderer(owner);
            ResourceLocation texture = renderer != null ? this.getRendererTexture(renderer, owner) : null;
            if (texture != null) {
                return texture;
            }
        }
        return this.getPlayerSkinTexture(entity, owner);
    }

    private record CachedOwner(LivingEntity owner, int limbTick) {
    }

    private record ModelPartState(float x, float y, float z, float xRot, float yRot, float zRot, float xScale, float yScale, float zScale, boolean visible, boolean skipDraw) {
        static ModelPartState capture(ModelPart part) {
            return new ModelPartState(part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.xScale, part.yScale, part.zScale, part.visible, part.skipDraw);
        }

        void restore(ModelPart part) {
            part.x = this.x;
            part.y = this.y;
            part.z = this.z;
            part.xRot = this.xRot;
            part.yRot = this.yRot;
            part.zRot = this.zRot;
            part.xScale = this.xScale;
            part.yScale = this.yScale;
            part.zScale = this.zScale;
            part.visible = this.visible;
            part.skipDraw = this.skipDraw;
        }
    }

    private record GeoBoneState(boolean hidden, boolean childrenHidden, float scaleX, float scaleY, float scaleZ) {
        static GeoBoneState capture(GeoBone bone) {
            return new GeoBoneState(bone.isHidden(), bone.isHidingChildren(), bone.getScaleX(), bone.getScaleY(), bone.getScaleZ());
        }

        void restore(GeoBone bone) {
            bone.setHidden(this.hidden);
            bone.setChildrenHidden(this.childrenHidden);
            bone.setScaleX(this.scaleX);
            bone.setScaleY(this.scaleY);
            bone.setScaleZ(this.scaleZ);
            bone.markScaleAsChanged();
        }
    }
}
