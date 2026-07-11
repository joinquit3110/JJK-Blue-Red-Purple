package net.mcreator.jujutsucraft.addon.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.limb.ClientLimbCache;
import net.mcreator.jujutsucraft.addon.limb.JjcNpcLimbAllowlist;
import net.mcreator.jujutsucraft.addon.limb.LimbRegrowthClientState;
import net.mcreator.jujutsucraft.addon.limb.LimbState;
import net.mcreator.jujutsucraft.addon.limb.LimbType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Applies addon limb visibility to GeckoLib entity models used by JJC NPCs.
 */
@Mixin(value = GeoEntityRenderer.class, remap = false)
public abstract class GeoEntityRendererLimbMixin {
    @Unique
    private static final Set<GeoBone> jjkbrp$hiddenByLimbSystem = Collections.newSetFromMap(new WeakHashMap<GeoBone, Boolean>());
    @Unique
    private static final Set<GeoBone> jjkbrp$scaledByLimbSystem = Collections.newSetFromMap(new WeakHashMap<GeoBone, Boolean>());
    @Unique
    private static final Map<LimbType, String[]> jjkbrp$baseBones = new EnumMap<LimbType, String[]>(LimbType.class);
    @Unique
    private static final Map<LimbType, String[]> jjkbrp$attachmentBones = new EnumMap<LimbType, String[]>(LimbType.class);
    @Unique
    private static final LimbType[] jjkbrp$renderOrder = new LimbType[]{
            LimbType.HEAD, LimbType.BODY,
            LimbType.LEFT_ARM, LimbType.RIGHT_ARM,
            LimbType.LEFT_LEG, LimbType.RIGHT_LEG
    };

    static {
        jjkbrp$baseBones.put(LimbType.LEFT_ARM, new String[]{"left_arm", "leftArm", "LeftArm", "left_arm2", "left_arm3", "left_arm4", "LeftArm2"});
        jjkbrp$baseBones.put(LimbType.RIGHT_ARM, new String[]{"right_arm", "rightArm", "RightArm", "right_arm2", "right_arm3", "right_arm4", "RightArm2"});
        jjkbrp$baseBones.put(LimbType.LEFT_LEG, new String[]{"left_leg", "leftLeg", "LeftLeg", "LeftLeg2"});
        jjkbrp$baseBones.put(LimbType.RIGHT_LEG, new String[]{"right_leg", "rightLeg", "RightLeg", "RightLeg2"});
        jjkbrp$baseBones.put(LimbType.HEAD, new String[]{"head", "Head", "head1", "head2", "head2_", "face", "eye"});
        jjkbrp$baseBones.put(LimbType.BODY, new String[]{"torso", "Torso", "Body", "body", "AllBody"});

        jjkbrp$attachmentBones.put(LimbType.LEFT_ARM, new String[]{"armorLeftArm", "armorArmLeft", "armor_left_arm", "armor_arm_left", "itemOffHand", "itemOffHand2", "itemOffHand3", "itembone2"});
        jjkbrp$attachmentBones.put(LimbType.RIGHT_ARM, new String[]{"armorRightArm", "armorArmRight", "armor_right_arm", "armor_arm_right", "itemMainHand", "itemMainHand2", "itemMainHand3", "itembone"});
        jjkbrp$attachmentBones.put(LimbType.LEFT_LEG, new String[]{"armorLeftLeg", "armorLeftBoot", "armorLeftFoot", "armor_left_leg", "armor_left_boot", "armor_left_foot"});
        jjkbrp$attachmentBones.put(LimbType.RIGHT_LEG, new String[]{"armorRightLeg", "armorRightBoot", "armorRightFoot", "armor_right_leg", "armor_right_boot", "armor_right_foot"});
        jjkbrp$attachmentBones.put(LimbType.HEAD, new String[]{"armorHead", "armor_head", "hat", "Hat", "hair", "hair1", "hair2", "hair3", "hair4", "hair5", "hair6", "hair7", "hair8", "right_eye", "left_eye"});
        jjkbrp$attachmentBones.put(LimbType.BODY, new String[]{"armorBody", "armor_body", "torso1", "torso2", "torso3", "torso4"});
    }

    @Inject(method = "preRender(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/Entity;Lsoftware/bernie/geckolib/cache/object/BakedGeoModel;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZFIIFFFF)V", at = @At("TAIL"), remap = false, require = 0)
    private void jjkbrp$applyLimbVisibility(PoseStack poseStack, Entity animatable, BakedGeoModel model, MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, CallbackInfo ci) {
        if (model == null || !(animatable instanceof LivingEntity living)) {
            return;
        }
        if (!AddonGameRules.limbGeoRendering(living.level())) {
            GeoEntityRendererLimbMixin.jjkbrp$resetKnownBones(model);
            return;
        }
        if (!(living instanceof Player) && !JjcNpcLimbAllowlist.isAllowedNpc(living)) {
            GeoEntityRendererLimbMixin.jjkbrp$resetKnownBones(model);
            return;
        }
        ClientLimbCache.EntityLimbSnapshot snapshot = ClientLimbCache.get(living.getId());
        boolean supportsBareSkinDelay = living instanceof Player;
        boolean anyDelay = supportsBareSkinDelay && LimbRegrowthClientState.hasAnyDelay(living.getId());
        if (snapshot == null && !anyDelay) {
            GeoEntityRendererLimbMixin.jjkbrp$resetKnownBones(model);
            return;
        }
        for (LimbType type : jjkbrp$renderOrder) {
            LimbState state = snapshot != null ? snapshot.getState(type) : LimbState.INTACT;
            boolean severed = state == LimbState.SEVERED;
            boolean reversing = state == LimbState.REVERSING;
            boolean clothingDelay = supportsBareSkinDelay && LimbRegrowthClientState.isInClothingDelay(living.getId(), type);
            float scale = reversing ? GeoEntityRendererLimbMixin.jjkbrp$regrowthScale(snapshot.getRegenProgress(type)) : 1.0f;
            GeoEntityRendererLimbMixin.jjkbrp$setBonesHidden(model, jjkbrp$baseBones.get(type), severed,
                    GeoEntityRendererLimbMixin.jjkbrp$hidesDescendantBones(type));
            GeoEntityRendererLimbMixin.jjkbrp$setMatchingBaseBonesHidden(model, type, severed);
            GeoEntityRendererLimbMixin.jjkbrp$setBonesScale(model, jjkbrp$baseBones.get(type), scale);
            GeoEntityRendererLimbMixin.jjkbrp$setMatchingBaseBonesScale(model, type, scale);
            GeoEntityRendererLimbMixin.jjkbrp$setBonesHidden(model, jjkbrp$attachmentBones.get(type), severed || reversing || clothingDelay);
        }
    }

    @Unique
    private static void jjkbrp$resetKnownBones(BakedGeoModel model) {
        for (LimbType type : jjkbrp$renderOrder) {
            GeoEntityRendererLimbMixin.jjkbrp$setBonesHidden(model, jjkbrp$baseBones.get(type), false,
                    GeoEntityRendererLimbMixin.jjkbrp$hidesDescendantBones(type));
            GeoEntityRendererLimbMixin.jjkbrp$setMatchingBaseBonesHidden(model, type, false);
            GeoEntityRendererLimbMixin.jjkbrp$setBonesScale(model, jjkbrp$baseBones.get(type), 1.0f);
            GeoEntityRendererLimbMixin.jjkbrp$setMatchingBaseBonesScale(model, type, 1.0f);
            GeoEntityRendererLimbMixin.jjkbrp$setBonesHidden(model, jjkbrp$attachmentBones.get(type), false);
        }
    }

    @Unique
    private static void jjkbrp$setBonesHidden(BakedGeoModel model, String[] names, boolean hidden) {
        GeoEntityRendererLimbMixin.jjkbrp$setBonesHidden(model, names, hidden, true);
    }

    @Unique
    private static void jjkbrp$setBonesHidden(BakedGeoModel model, String[] names, boolean hidden,
                                              boolean includeChildren) {
        if (model == null || names == null) {
            return;
        }
        for (String name : names) {
            model.getBone(name).ifPresent(bone -> {
                if (includeChildren) {
                    GeoEntityRendererLimbMixin.jjkbrp$setBoneTreeHidden(bone, hidden);
                } else {
                    GeoEntityRendererLimbMixin.jjkbrp$setBoneHidden(bone, hidden);
                }
            });
        }
    }

    @Unique
    private static void jjkbrp$setMatchingBaseBonesHidden(BakedGeoModel model, LimbType type, boolean hidden) {
        if (model == null || type == null) {
            return;
        }
        for (GeoBone bone : model.topLevelBones()) {
            GeoEntityRendererLimbMixin.jjkbrp$setMatchingBaseBoneRecursive(bone, type, hidden);
        }
    }

    @Unique
    private static void jjkbrp$setBonesScale(BakedGeoModel model, String[] names, float scale) {
        if (model == null || names == null) {
            return;
        }
        for (String name : names) {
            model.getBone(name).ifPresent(bone -> GeoEntityRendererLimbMixin.jjkbrp$setBoneScale(bone, scale));
        }
    }

    @Unique
    private static void jjkbrp$setMatchingBaseBonesScale(BakedGeoModel model, LimbType type, float scale) {
        if (model == null || type == null) {
            return;
        }
        for (GeoBone bone : model.topLevelBones()) {
            GeoEntityRendererLimbMixin.jjkbrp$setMatchingBaseBoneScaleRecursive(bone, type, scale);
        }
    }

    @Unique
    private static void jjkbrp$setMatchingBaseBoneScaleRecursive(GeoBone bone, LimbType type, float scale) {
        if (bone == null) {
            return;
        }
        if (GeoEntityRendererLimbMixin.jjkbrp$ownsBoneTreeForLimb(bone, type)) {
            GeoEntityRendererLimbMixin.jjkbrp$setBoneScale(bone, scale);
            return;
        }
        for (GeoBone child : bone.getChildBones()) {
            GeoEntityRendererLimbMixin.jjkbrp$setMatchingBaseBoneScaleRecursive(child, type, scale);
        }
    }

    @Unique
    private static float jjkbrp$regrowthScale(float progress) {
        float clamped = Math.max(0.0f, Math.min(1.0f, progress));
        return 0.08f + 0.92f * clamped;
    }

    @Unique
    private static void jjkbrp$setMatchingBaseBoneRecursive(GeoBone bone, LimbType type, boolean hidden) {
        if (bone == null) {
            return;
        }
        if (GeoEntityRendererLimbMixin.jjkbrp$ownsBoneTreeForLimb(bone, type)) {
            if (GeoEntityRendererLimbMixin.jjkbrp$hidesDescendantBones(type)) {
                GeoEntityRendererLimbMixin.jjkbrp$setBoneTreeHidden(bone, hidden);
            } else {
                GeoEntityRendererLimbMixin.jjkbrp$setBoneHidden(bone, hidden);
            }
            return;
        }
        for (GeoBone child : bone.getChildBones()) {
            GeoEntityRendererLimbMixin.jjkbrp$setMatchingBaseBoneRecursive(child, type, hidden);
        }
    }

    @Unique
    private static boolean jjkbrp$hasOtherAppendageDescendant(GeoBone bone, LimbType type) {
        if (bone == null || type == null || (!type.isArm() && !type.isLeg())) {
            return false;
        }
        for (GeoBone child : bone.getChildBones()) {
            LimbType childType = GeoEntityRendererLimbMixin.jjkbrp$appendageTypeFromName(child.getName());
            if (childType != null && childType != type) {
                return true;
            }
            if (GeoEntityRendererLimbMixin.jjkbrp$hasOtherAppendageDescendant(child, type)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private static boolean jjkbrp$ownsBoneTreeForLimb(GeoBone bone, LimbType type) {
        if (bone == null || type == null) {
            return false;
        }
        if (GeoEntityRendererLimbMixin.jjkbrp$boneNameMatchesLimb(bone.getName(), type)
                && !GeoEntityRendererLimbMixin.jjkbrp$hasOtherAppendageDescendant(bone, type)) {
            return true;
        }
        return (type.isArm() || type.isLeg())
                && GeoEntityRendererLimbMixin.jjkbrp$hasAttachmentDescendantForLimb(bone, type)
                && !GeoEntityRendererLimbMixin.jjkbrp$hasOtherAppendageMarkerDescendant(bone, type);
    }

    @Unique
    private static boolean jjkbrp$hasAttachmentDescendantForLimb(GeoBone bone, LimbType type) {
        if (bone == null || type == null) {
            return false;
        }
        if (GeoEntityRendererLimbMixin.jjkbrp$boneNameInList(bone.getName(), jjkbrp$attachmentBones.get(type))) {
            return true;
        }
        for (GeoBone child : bone.getChildBones()) {
            if (GeoEntityRendererLimbMixin.jjkbrp$hasAttachmentDescendantForLimb(child, type)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private static boolean jjkbrp$hasOtherAppendageMarkerDescendant(GeoBone bone, LimbType type) {
        if (bone == null || type == null) {
            return false;
        }
        for (LimbType other : new LimbType[]{LimbType.LEFT_ARM, LimbType.RIGHT_ARM, LimbType.LEFT_LEG, LimbType.RIGHT_LEG}) {
            if (other == type) {
                continue;
            }
            if (GeoEntityRendererLimbMixin.jjkbrp$boneNameMatchesLimb(bone.getName(), other)
                    || GeoEntityRendererLimbMixin.jjkbrp$boneNameInList(bone.getName(), jjkbrp$baseBones.get(other))
                    || GeoEntityRendererLimbMixin.jjkbrp$boneNameInList(bone.getName(), jjkbrp$attachmentBones.get(other))) {
                return true;
            }
        }
        for (GeoBone child : bone.getChildBones()) {
            if (GeoEntityRendererLimbMixin.jjkbrp$hasOtherAppendageMarkerDescendant(child, type)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private static boolean jjkbrp$boneNameInList(String name, String[] names) {
        if (name == null || names == null) {
            return false;
        }
        for (String candidate : names) {
            if (name.equals(candidate) || name.equalsIgnoreCase(candidate)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private static LimbType jjkbrp$appendageTypeFromName(String name) {
        if (GeoEntityRendererLimbMixin.jjkbrp$boneNameMatchesLimb(name, LimbType.LEFT_ARM)) {
            return LimbType.LEFT_ARM;
        }
        if (GeoEntityRendererLimbMixin.jjkbrp$boneNameMatchesLimb(name, LimbType.RIGHT_ARM)) {
            return LimbType.RIGHT_ARM;
        }
        if (GeoEntityRendererLimbMixin.jjkbrp$boneNameMatchesLimb(name, LimbType.LEFT_LEG)) {
            return LimbType.LEFT_LEG;
        }
        if (GeoEntityRendererLimbMixin.jjkbrp$boneNameMatchesLimb(name, LimbType.RIGHT_LEG)) {
            return LimbType.RIGHT_LEG;
        }
        return null;
    }

    @Unique
    private static boolean jjkbrp$boneNameMatchesLimb(String name, LimbType type) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        boolean sideSpecific = lower.contains("left") || lower.contains("right");
        boolean sideLimb = lower.contains("arm") || lower.contains("hand") || lower.contains("finger")
                || lower.contains("wing") || lower.contains("feather") || lower.contains("tentacle")
                || lower.contains("pincer") || lower.contains("fin") || lower.contains("leg")
                || lower.contains("foot") || lower.contains("boot") || lower.contains("claw");
        boolean headPart = lower.contains("head") || lower.contains("face") || lower.contains("hair")
                || lower.contains("eye") || lower.contains("jaw") || lower.contains("mouth")
                || lower.contains("tooth") || lower.contains("teeth") || lower.contains("horn")
                || lower.contains("beak") || lower.contains("skull");
        return switch (type) {
            case LEFT_ARM -> lower.contains("left") && (lower.contains("arm") || lower.contains("hand") || lower.contains("finger") || lower.contains("wing") || lower.contains("feather") || lower.contains("tentacle") || lower.contains("pincer") || lower.contains("fin"));
            case RIGHT_ARM -> lower.contains("right") && (lower.contains("arm") || lower.contains("hand") || lower.contains("finger") || lower.contains("wing") || lower.contains("feather") || lower.contains("tentacle") || lower.contains("pincer") || lower.contains("fin"));
            case LEFT_LEG -> lower.contains("left") && (lower.contains("leg") || lower.contains("foot") || lower.contains("boot") || lower.contains("claw"));
            case RIGHT_LEG -> lower.contains("right") && (lower.contains("leg") || lower.contains("foot") || lower.contains("boot") || lower.contains("claw"));
            case HEAD -> headPart;
            case BODY -> !headPart && !(sideSpecific && sideLimb) && (lower.equals("body") || lower.equals("allbody") || lower.contains("body") || lower.contains("torso") || lower.contains("chest") || lower.contains("abdomen") || lower.contains("tail") || lower.contains("fin") || lower.contains("tentacle") || lower.contains("feather"));
        };
    }

    @Unique
    private static boolean jjkbrp$hidesDescendantBones(LimbType type) {
        return type != LimbType.BODY;
    }

    @Unique
    private static void jjkbrp$setBoneTreeHidden(GeoBone bone, boolean hidden) {
        if (bone == null) {
            return;
        }
        GeoEntityRendererLimbMixin.jjkbrp$setBoneHidden(bone, hidden);
        for (GeoBone child : bone.getChildBones()) {
            GeoEntityRendererLimbMixin.jjkbrp$setBoneTreeHidden(child, hidden);
        }
    }

    @Unique
    private static void jjkbrp$setBoneHidden(GeoBone bone, boolean hidden) {
        if (hidden) {
            bone.setHidden(true);
            bone.setChildrenHidden(true);
            jjkbrp$hiddenByLimbSystem.add(bone);
            return;
        }
        if (!jjkbrp$hiddenByLimbSystem.remove(bone)) {
            return;
        }
        if (Boolean.TRUE.equals(bone.shouldNeverRender())) {
            return;
        }
        bone.setHidden(false);
        bone.setChildrenHidden(false);
    }

    @Unique
    private static void jjkbrp$setBoneScale(GeoBone bone, float scale) {
        if (bone == null) {
            return;
        }
        float clamped = Math.max(0.08f, Math.min(1.0f, scale));
        if (Math.abs(clamped - 1.0f) > 0.001f) {
            bone.setScaleX(clamped);
            bone.setScaleY(clamped);
            bone.setScaleZ(clamped);
            bone.markScaleAsChanged();
            jjkbrp$scaledByLimbSystem.add(bone);
            return;
        }
        if (!jjkbrp$scaledByLimbSystem.remove(bone)) {
            return;
        }
        bone.setScaleX(1.0f);
        bone.setScaleY(1.0f);
        bone.setScaleZ(1.0f);
        bone.markScaleAsChanged();
    }
}
