package net.mcreator.jujutsucraft.addon.tenshadows;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.mcreator.jujutsucraft.addon.AddonGlowManager;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class TenShadowsTargeting {
    public static final String KEY_REVEAL = "jjkbrp_ts_reveal";
    public static final String KEY_REVEALED = "jjkbrp_ts_revealed_entities";
    public static final String KEY_REVEAL_SELECTION = "jjkbrp_ts_reveal_selection";
    private static final String KEY_GREEN_CANDIDATES = "jjkbrp_ts_green_candidates";
    public static final String KEY_TARGET = "jjkbrp_ts_target";
    public static final String KEY_ALLY = "jjkbrp_ts_ally";
    public static final String KEY_AIM_MODE = "jjkbrp_ts_aim_mode";
    public static final String KEY_AIM_CONFIRM_TICK = "jjkbrp_ts_aim_confirm_tick";
    public static final String KEY_STANCE = "jjkbrp_ts_stance";
    private static final String KEY_ANCHOR_TECHNIQUE = "jjkbrp_ts_anchor_technique";
    public static final int AIM_NONE = 0;
    public static final int AIM_SELECT = 1;
    public static final int AIM_HOSTILE = AIM_SELECT;
    public static final int AIM_ALLY = AIM_SELECT;
    private static final double ATTACK_ANCHOR_SELECT = 0.0D;

    private TenShadowsTargeting() {
    }

    /** Captures one hostile snapshot without changing the selected move. */
    public static boolean activateReveal(LivingEntity owner) {
        if (owner == null || !TenShadowsRules.enabled(owner, TenShadowsRules.DOG_REVEAL)
                || !TenShadowsCosts.tryStart(owner, TenShadowsMove.REVEAL)
                || !(owner.level() instanceof ServerLevel level)) {
            return false;
        }
        int range = TenShadowsRules.value(owner, TenShadowsRules.AIM_RANGE, 100);
        Set<UUID> revealed = new LinkedHashSet<>();
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class,
                owner.getBoundingBox().inflate(range), entity -> TenShadowsData.isHostile(owner, entity));
        for (LivingEntity hostile : nearby) {
            revealed.add(hostile.getUUID());
            AddonGlowManager.applyTacticalGlow(hostile, ChatFormatting.RED, 10);
        }
        writeRevealed(owner, revealed);
        if (revealed.isEmpty()) {
            owner.getPersistentData().remove(KEY_REVEAL);
        } else {
            owner.getPersistentData().putBoolean(KEY_REVEAL, true);
        }
        if (nearby.isEmpty()) {
            TenShadowsMessages.warning(owner, "No hostile presence answered the dogs' call");
        } else {
            TenShadowsMessages.success(owner, "Divine Dogs revealed " + nearby.size() + " hostile"
                    + (nearby.size() == 1 ? "" : "s"));
        }
        return true;
    }

    public static void tick(LivingEntity owner) {
        if (owner == null || !(owner.level() instanceof ServerLevel level)) {
            return;
        }
        CompoundTag data = owner.getPersistentData();
        if (!owner.isAlive()) {
            clearAll(owner, false);
            return;
        }

        if (data.getInt(KEY_AIM_MODE) != AIM_NONE && !validAttackAnchor(owner)) {
            cancelAimForSelectionChange(owner, true);
        }

        boolean revealActive = data.getBoolean(KEY_REVEAL);
        Set<UUID> revealed = revealedIds(owner);
        if (!revealed.isEmpty()) {
            int breakRange = TenShadowsRules.value(owner, TenShadowsRules.LOCK_BREAK_RANGE, 128);
            double breakRangeSqr = breakRange * (double)breakRange;
            UUID selectedTarget = TenShadowsData.uuid(data, KEY_TARGET);
            boolean selectedExpired = false;
            revealed.removeIf(id -> {
                Entity entity = level.getEntity(id);
                boolean expired = !(entity instanceof LivingEntity living) || !living.isAlive()
                        || living.level() != owner.level()
                        || living.distanceToSqr(owner) > breakRangeSqr;
                if (!expired && entity instanceof LivingEntity living) {
                    AddonGlowManager.applyTacticalGlow(living, ChatFormatting.RED, 8);
                }
                return expired;
            });
            if (selectedTarget != null && !revealed.contains(selectedTarget)) {
                data.remove(KEY_TARGET);
                selectedExpired = true;
            }
            writeRevealed(owner, revealed);
            if (revealed.isEmpty()) {
                data.remove(KEY_REVEAL);
                data.remove(KEY_REVEALED);
            }
            if (selectedExpired) {
                TenShadowsMessages.warning(owner, "Target lost");
            }
        } else {
            data.remove(KEY_REVEAL);
            data.remove(KEY_REVEALED);
            if (revealActive && data.hasUUID(KEY_TARGET)) {
                data.remove(KEY_TARGET);
                TenShadowsMessages.warning(owner, "Target lost");
            }
        }

        LivingEntity ally = protectedAlly(owner);
        if (data.hasUUID(KEY_ALLY) && (ally == null || !ally.isAlive())) {
            data.remove(KEY_ALLY);
            TenShadowsMessages.warning(owner, "Ally lost");
        }

        if (data.getInt(KEY_AIM_MODE) != AIM_NONE) {
            for (UUID id : revealed) {
                Entity entity = level.getEntity(id);
                if (entity instanceof LivingEntity living && living.isAlive()) {
                    AddonGlowManager.applyTacticalGlow(living, ChatFormatting.RED, 8);
                }
            }
            int allyRange = TenShadowsRules.value(owner, TenShadowsRules.ALLY_RANGE, 100);
            Set<UUID> greenCandidates = new LinkedHashSet<>();
            for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class,
                    owner.getBoundingBox().inflate(allyRange), e -> TenShadowsData.isAllyCandidate(owner, e))) {
                greenCandidates.add(candidate.getUUID());
                AddonGlowManager.applyTacticalGlow(candidate, ChatFormatting.GREEN, 8);
            }
            replaceGreenCandidates(owner, greenCandidates);
        }
    }

    public static void clearReveal(LivingEntity owner, boolean notify) {
        if (owner == null) {
            return;
        }
        CompoundTag data = owner.getPersistentData();
        data.remove(KEY_REVEAL);
        data.remove(KEY_REVEALED);
        data.remove(KEY_TARGET);
        if (notify) {
            TenShadowsMessages.warning(owner, "Divine Dog reveal cleared");
        }
    }

    @Nullable
    public static LivingEntity lockedTarget(LivingEntity owner) {
        if (owner == null) {
            return null;
        }
        double range = TenShadowsRules.value(owner, TenShadowsRules.AIM_RANGE, 100);
        return lockedTarget(owner, range);
    }

    @Nullable
    private static LivingEntity lockedTarget(LivingEntity owner, double maxRange) {
        LivingEntity target = resolve(owner, KEY_TARGET);
        return validCastTarget(owner, target, maxRange) ? target : null;
    }

    /** Locked RED wins; otherwise choose the revealed hostile closest to the owner's aim line. */
    @Nullable
    public static LivingEntity autoAimRevealedHostile(LivingEntity owner) {
        if (owner == null) {
            return null;
        }
        double range = TenShadowsRules.value(owner, TenShadowsRules.AIM_RANGE, 100);
        return autoAimRevealedHostile(owner, range);
    }

    @Nullable
    private static LivingEntity autoAimRevealedHostile(LivingEntity owner, double range) {
        LivingEntity locked = lockedTarget(owner, range);
        if (locked != null) {
            return locked;
        }
        if (owner == null || !(owner.level() instanceof ServerLevel level)) {
            return null;
        }
        Vec3 eye = owner.getEyePosition();
        Vec3 look = owner.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(range));
        return revealedIds(owner).stream().map(level::getEntity)
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(candidate -> validCastTarget(owner, candidate, range))
                .filter(candidate -> Double.isFinite(rayDistance(eye, end, candidate)))
                .min(Comparator.comparingDouble(candidate -> rayDistance(eye, end, candidate)))
                .orElse(null);
    }

    @Nullable
    public static LivingEntity protectedAlly(LivingEntity owner) {
        return resolve(owner, KEY_ALLY);
    }

    /** Target/ally command state only; dog reveal does not turn the wheel entry into Cancel. */
    public static boolean hasSelection(LivingEntity owner) {
        if (owner == null) {
            return false;
        }
        CompoundTag data = owner.getPersistentData();
        return data.hasUUID(KEY_TARGET) || data.hasUUID(KEY_ALLY);
    }

    public static boolean isAiming(LivingEntity owner) {
        return owner != null && owner.getPersistentData().getInt(KEY_AIM_MODE) != AIM_NONE;
    }

    public static Vec3 aimPoint(LivingEntity owner, double fallbackRange) {
        return resolveCastAim(owner, fallbackRange).point();
    }

    /** Resolves one coherent target/point pair for a cast so homing and fallback direction cannot disagree. */
    public static CastAim resolveCastAim(LivingEntity owner, double fallbackRange) {
        double range = Math.max(1.0D, fallbackRange);
        LivingEntity target = autoAimRevealedHostile(owner, range);
        Vec3 point = target != null ? target.getBoundingBox().getCenter() : fallbackAimPoint(owner, range);
        return new CastAim(target, point);
    }

    public static void toggleStance(LivingEntity owner) {
        if (owner == null || !TenShadowsRules.enabled(owner, TenShadowsRules.STANCE)) {
            return;
        }
        CompoundTag data = owner.getPersistentData();
        boolean offensive = data.getInt(KEY_STANCE) == 0;
        data.putInt(KEY_STANCE, offensive ? 1 : 0);
        TenShadowsMessages.stance(owner, offensive);
    }

    public static boolean offensive(LivingEntity owner) {
        return owner != null && owner.getPersistentData().getInt(KEY_STANCE) == 1;
    }

    public static void beginAim(LivingEntity owner, int mode) {
        if (owner == null || !TenShadowsRules.enabled(owner, TenShadowsRules.TARGETING)) {
            return;
        }
        if (owner instanceof ServerPlayer player && !selectAttackAnchor(player)) {
            TenShadowsMessages.error(owner, "Attack move is unavailable");
            return;
        }
        CompoundTag data = owner.getPersistentData();
        data.putInt(KEY_AIM_MODE, AIM_SELECT);
        rememberAttackAnchor(owner);
        TenShadowsMessages.info(owner, "Aim RED or GREEN. Attack to select");
    }

    /** Confirms Target from the actual Attack move fallback, matching Yuta's anchored selection flow. */
    public static void confirmAim(LivingEntity owner) {
        if (owner == null || owner.getPersistentData().getInt(KEY_AIM_MODE) == AIM_NONE) {
            return;
        }
        if (!validAttackAnchor(owner)) {
            cancelAimForSelectionChange(owner, true);
            return;
        }
        CompoundTag data = owner.getPersistentData();
        data.putLong(KEY_AIM_CONFIRM_TICK, owner.level().getGameTime());
        LivingEntity selected = bestLookedAtCandidate(owner);
        if (selected != null && isRevealed(owner, selected) && TenShadowsData.isHostile(owner, selected)) {
            data.remove(KEY_ALLY);
            data.putUUID(KEY_TARGET, selected.getUUID());
            TenShadowsMessages.success(owner, "Target selected");
        } else if (selected != null && TenShadowsData.isAllyCandidate(owner, selected)) {
            data.remove(KEY_TARGET);
            data.putUUID(KEY_ALLY, selected.getUUID());
            TenShadowsMessages.success(owner, "Ally selected");
        } else {
            TenShadowsMessages.warning(owner, "No target");
        }
        finishAim(owner);
    }

    /** Clears only the active Target command; the reveal scan remains independent. */
    public static void clearSelection(LivingEntity owner, boolean notify) {
        if (owner == null) {
            return;
        }
        CompoundTag data = owner.getPersistentData();
        data.remove(KEY_TARGET);
        data.remove(KEY_ALLY);
        finishAim(owner);
        if (notify) {
            TenShadowsMessages.warning(owner, "Target cleared");
        }
    }

    public static void cancelAim(LivingEntity owner, boolean notify) {
        if (owner == null || !isAiming(owner)) {
            return;
        }
        finishAim(owner);
        if (notify) {
            TenShadowsMessages.warning(owner, "Target cancelled");
        }
    }

    public static void clearAll(LivingEntity owner, boolean notify) {
        clearSelection(owner, false);
        clearReveal(owner, false);
        if (notify) {
            TenShadowsMessages.warning(owner, "Ten Shadows targeting cleared");
        }
    }

    public static boolean isRevealed(LivingEntity owner, Entity candidate) {
        return owner != null && candidate != null && revealedIds(owner).contains(candidate.getUUID());
    }

    @Nullable
    private static LivingEntity resolve(LivingEntity owner, String key) {
        if (owner == null || !(owner.level() instanceof ServerLevel level)) {
            return null;
        }
        UUID id = TenShadowsData.uuid(owner.getPersistentData(), key);
        Entity entity = id == null ? null : level.getEntity(id);
        return entity instanceof LivingEntity living ? living : null;
    }

    @Nullable
    private static LivingEntity bestLookedAtCandidate(LivingEntity owner) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return null;
        }
        double hostileRange = TenShadowsRules.value(owner, TenShadowsRules.AIM_RANGE, 100);
        double allyRange = TenShadowsRules.value(owner, TenShadowsRules.ALLY_RANGE, 100);
        double range = Math.max(hostileRange, allyRange);
        Vec3 eye = owner.getEyePosition();
        Vec3 look = owner.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(range));
        return level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(range), candidate -> {
                    boolean hostile = isRevealed(owner, candidate) && TenShadowsData.isHostile(owner, candidate)
                            && candidate.distanceToSqr(owner) <= hostileRange * hostileRange;
                    boolean ally = TenShadowsData.isAllyCandidate(owner, candidate)
                            && candidate.distanceToSqr(owner) <= allyRange * allyRange;
                    if (!hostile && !ally) {
                        return false;
                    }
                    return Double.isFinite(rayDistance(eye, end, candidate));
                }).stream().min(Comparator.comparingDouble(candidate -> rayDistance(eye, end, candidate)))
                .orElse(null);
    }

    private static Set<UUID> revealedIds(LivingEntity owner) {
        return storedIds(owner, KEY_REVEALED);
    }

    private static double rayDistance(Vec3 eye, Vec3 end, LivingEntity candidate) {
        return candidate.getBoundingBox().inflate(0.65D).clip(eye, end)
                .map(eye::distanceTo).orElse(Double.POSITIVE_INFINITY);
    }

    private static boolean validCastTarget(LivingEntity owner, @Nullable LivingEntity target, double maxRange) {
        return owner != null && target != null && target.isAlive() && !target.isRemoved()
                && target.level() == owner.level() && isRevealed(owner, target)
                && TenShadowsData.isHostile(owner, target)
                && target.distanceToSqr(owner) <= maxRange * maxRange;
    }

    private static Vec3 fallbackAimPoint(LivingEntity owner, double range) {
        if (owner == null) {
            return Vec3.ZERO;
        }
        Vec3 eye = owner.getEyePosition();
        Vec3 end = eye.add(owner.getLookAngle().normalize().scale(range));
        HitResult hit = owner.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : end;
    }

    private static Set<UUID> storedIds(LivingEntity owner, String key) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (owner == null) {
            return ids;
        }
        ListTag list = owner.getPersistentData().getList(key, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            try {
                ids.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return ids;
    }

    private static void writeRevealed(LivingEntity owner, Set<UUID> ids) {
        writeIds(owner, KEY_REVEALED, ids);
    }

    private static void writeIds(LivingEntity owner, String key, Set<UUID> ids) {
        ListTag list = new ListTag();
        for (UUID id : ids) {
            list.add(StringTag.valueOf(id.toString()));
        }
        owner.getPersistentData().put(key, list);
    }

    private static void replaceGreenCandidates(LivingEntity owner, Set<UUID> current) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return;
        }
        Set<UUID> previous = storedIds(owner, KEY_GREEN_CANDIDATES);
        previous.removeAll(current);
        for (UUID id : previous) {
            Entity entity = level.getEntity(id);
            if (entity instanceof LivingEntity living && !isRevealed(owner, living)) {
                AddonGlowManager.clearTacticalGlow(living);
            }
        }
        if (current.isEmpty()) {
            owner.getPersistentData().remove(KEY_GREEN_CANDIDATES);
        } else {
            writeIds(owner, KEY_GREEN_CANDIDATES, current);
        }
    }

    private static void clearGreenCandidates(LivingEntity owner) {
        if (owner == null) {
            return;
        }
        if (owner.level() instanceof ServerLevel level) {
            for (UUID id : storedIds(owner, KEY_GREEN_CANDIDATES)) {
                Entity entity = level.getEntity(id);
                if (entity instanceof LivingEntity living && !isRevealed(owner, living)) {
                    AddonGlowManager.clearTacticalGlow(living);
                }
            }
        }
        owner.getPersistentData().remove(KEY_GREEN_CANDIDATES);
    }

    private static void cancelAimForSelectionChange(LivingEntity owner, boolean notify) {
        finishAim(owner);
        if (notify) {
            TenShadowsMessages.warning(owner, "Target cancelled: skill changed");
        }
    }

    private static void finishAim(LivingEntity owner) {
        clearGreenCandidates(owner);
        CompoundTag data = owner.getPersistentData();
        data.putInt(KEY_AIM_MODE, AIM_NONE);
        data.remove(KEY_REVEAL_SELECTION);
        data.remove(KEY_ANCHOR_TECHNIQUE);
    }

    private static boolean selectAttackAnchor(ServerPlayer player) {
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(vars -> {
            boolean previousNoChange = vars.noChangeTechnique;
            vars.noChangeTechnique = true;
            vars.PlayerSelectCurseTechnique = ATTACK_ANCHOR_SELECT;
            vars.syncPlayerVariables(player);
            KeyChangeTechniqueOnKeyPressedProcedure.execute(player.level(), player.getX(), player.getY(),
                    player.getZ(), player);
            vars.noChangeTechnique = previousNoChange;
            vars.syncPlayerVariables(player);
        });
        return isAttackAnchorSelected(player);
    }

    private static boolean isAttackAnchorSelected(LivingEntity owner) {
        if (owner instanceof ServerPlayer player) {
            JujutsucraftModVariables.PlayerVariables vars = player
                    .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
            return vars != null && Math.round(vars.PlayerSelectCurseTechnique) == 0L && vars.PhysicalAttack;
        }
        return Math.round(owner.getPersistentData().getDouble("PlayerSelectCurseTechnique")) == 0L;
    }

    private static void rememberAttackAnchor(LivingEntity owner) {
        CompoundTag data = owner.getPersistentData();
        data.putDouble(KEY_REVEAL_SELECTION, ATTACK_ANCHOR_SELECT);
        data.putDouble(KEY_ANCHOR_TECHNIQUE, activeTechnique(owner));
    }

    private static boolean validAttackAnchor(LivingEntity owner) {
        CompoundTag data = owner.getPersistentData();
        return isAttackAnchorSelected(owner)
                && Double.compare(data.getDouble(KEY_REVEAL_SELECTION), ATTACK_ANCHOR_SELECT) == 0
                && Double.compare(data.getDouble(KEY_ANCHOR_TECHNIQUE), activeTechnique(owner)) == 0;
    }

    private static double activeTechnique(Entity owner) {
        if (owner instanceof ServerPlayer player) {
            JujutsucraftModVariables.PlayerVariables vars = player
                    .getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
            if (vars == null) {
                return 0.0D;
            }
            return vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        }
        return owner.getPersistentData().getDouble("PlayerCurseTechnique");
    }

    public record CastAim(@Nullable LivingEntity target, Vec3 point) {
    }
}
