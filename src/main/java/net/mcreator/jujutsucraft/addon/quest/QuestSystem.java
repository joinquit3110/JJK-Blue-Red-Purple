package net.mcreator.jujutsucraft.addon.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.mcreator.jujutsucraft.addon.AddonGameRules;
import net.mcreator.jujutsucraft.addon.combat.CombatTrainingHandler;
import net.mcreator.jujutsucraft.addon.combat.MartialSkills;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import static net.mcreator.jujutsucraft.addon.combat.ComboConstants.KEY_TRAINING_POINTS;

/**
 *
 * <p>The system owns three layers, all server-authoritative:</p>
 * <ul>
 *   <li>a static registry of {@link QuestDefinition} entries (rejecting duplicate ids) that the
 *       UI (spec #3) can browse through {@link #definitions()};</li>
 *   <li>{@link #onTrigger(ServerPlayer, TriggerType, String, int)} which advances the matching
 *       quests for a player via {@link QuestProgress} and persists the result through
 *       {@link QuestStorage}; and</li>
 *   <li>{@link #grantReward(ServerPlayer, QuestDefinition)} which pays out the configured reward
 *       once a quest first completes.</li>
 * </ul>
 *
 * <p>Implemented entirely inside the addon with no external quest-mod dependency. Supports
 * martial-training and power-progression definitions plus {@link QuestType#BUILDING_OBJECTIVE}
 * objectives that reference a {@code ResourceLocation} building id stored as the {@code targetRef}
 * string. When {@link AddonGameRules#QUEST_SYSTEM_ENABLED} is off, {@link #onTrigger}
 * is a no-op.</p>
 */
public final class QuestSystem {

    private QuestSystem() {}

    /** Broad category of a quest definition. */
    public enum QuestType {
        MARTIAL_TRAINING,
        POWER_PROGRESSION,
        BUILDING_OBJECTIVE
    }

    /** Kind of gameplay event that advances a quest. */
    public enum TriggerType {
        COMBO_REACHED,
        SKILL_LEVEL_UP,
        XP_EARNED,
        DOMAIN_MASTERY_LEVEL,
        VISIT_BUILDING,
        CLEAR_BUILDING,
        INTERACT_BUILDING
    }

    /** Kind of reward paid out when a quest completes. */
    public enum RewardKind {
        TRAINING_POINTS,
        COMBAT_XP,
        SKILL_UNLOCK
    }

    /**
     * Immutable quest definition.
     *
     * @param id          stable unique identifier
     * @param type        quest category
     * @param trigger     trigger that advances the quest
     * @param targetRef   target reference - building/structure {@code ResourceLocation} id or skill
     *                    id, matched against the trigger's {@code targetRef}
     * @param targetCount progress amount required to complete
     * @param rewardKind  kind of reward to grant on completion
     * @param rewardAmount reward magnitude (training points / combat XP / skill levels)
     */
    public record QuestDefinition(String id, QuestType type, TriggerType trigger,
                                  String targetRef, int targetCount,
                                  RewardKind rewardKind, double rewardAmount) {}

    /** Registry of quest definitions keyed by id; insertion order preserved for the UI. */
    private static final Map<String, QuestDefinition> DEFINITIONS = new LinkedHashMap<>();

    /**
     * Registers a quest definition. A definition whose {@code id} is already registered is rejected
     * (ignored) without throwing, so the first registration of an id wins. {@code null} definitions
     * and definitions with a blank id are ignored.
     */
    public static synchronized void register(QuestDefinition def) {
        if (def == null || def.id() == null || def.id().isEmpty()) {
            return;
        }
        // Reject duplicate ids: first registration wins, later ones are ignored.
        DEFINITIONS.putIfAbsent(def.id(), def);
    }

    /** Returns an immutable snapshot of the registered definitions for the UI to browse. */
    public static synchronized List<QuestDefinition> definitions() {
        return Collections.unmodifiableList(new ArrayList<>(DEFINITIONS.values()));
    }

    /** Clears the registry. Intended for tests. */
    static synchronized void clearDefinitions() {
        DEFINITIONS.clear();
    }

    /**
     * Dispatches a gameplay trigger to every matching quest for {@code player}.
     *
     * <p>No-op when the quest system gamerule is disabled. For each registered definition
     * whose {@code trigger} and {@code targetRef} match, the player's stored progress is advanced
     * by {@code amount}; if that advance first completes the quest, the reward is granted and the
     * player notified. Updated progress is persisted back to the player's PersistentData.
     * A {@code targetRef} that matches no definition produces no progress and no error.</p>
     *
     * @param player    the player whose quests advance (server side)
     * @param trigger   the trigger kind
     * @param amount    the trigger amount applied to progress
     */
    public static void onTrigger(ServerPlayer player, TriggerType trigger, String targetRef, int amount) {
        if (player == null || trigger == null || player.level().isClientSide()) {
            return;
        }
        // quest system disabled -> no progression, no error.
        if (!AddonGameRules.enabled(player, AddonGameRules.QUEST_SYSTEM_ENABLED)) {
            return;
        }

        List<QuestDefinition> matching = new ArrayList<>();
        synchronized (QuestSystem.class) {
            for (QuestDefinition def : DEFINITIONS.values()) {
                if (def.trigger() == trigger && targetRefMatches(def.targetRef(), targetRef)) {
                    matching.add(def);
                }
            }
        }
        if (matching.isEmpty()) {
            return;
        }

        CompoundTag data = player.getPersistentData();
        List<QuestProgress.Progress> progresses = loadProgress(data);
        boolean changed = false;

        for (QuestDefinition def : matching) {
            QuestProgress.Progress before = findOrCreate(progresses, def);
            QuestProgress.Progress after = QuestProgress.advance(before, amount);
            if (after.equals(before)) {
                continue;
            }
            replaceProgress(progresses, after);
            changed = true;

            if (QuestProgress.justCompleted(before, after)) {
                grantReward(player, def);
                notifyCompleted(player, def);
            }
        }

        if (changed) {
            saveProgress(data, progresses);
        }
    }

    /**
     * Grants the reward defined by {@code def} to {@code player} and notifies them.
     *
     * <ul>
     *   <li>{@link RewardKind#TRAINING_POINTS} - adds training points to PersistentData.</li>
     *   <li>{@link RewardKind#COMBAT_XP} - routes through
     *       {@link CombatTrainingHandler#grantXp(net.minecraft.world.entity.Entity, double)}.</li>
     *   <li>{@link RewardKind#SKILL_UNLOCK} - raises the {@link MartialSkills.Skill} named by
     *       {@code targetRef} by the reward amount of levels (clamped to {@code MAX_LEVEL}).</li>
     * </ul>
     */
    static void grantReward(ServerPlayer player, QuestDefinition def) {
        if (player == null || def == null || player.level().isClientSide()) {
            return;
        }
        switch (def.rewardKind()) {
            case TRAINING_POINTS -> {
                int add = (int) Math.max(0, Math.round(def.rewardAmount()));
                if (add > 0) {
                    CompoundTag data = player.getPersistentData();
                    data.putInt(KEY_TRAINING_POINTS, data.getInt(KEY_TRAINING_POINTS) + add);
                }
            }
            case COMBAT_XP -> {
                if (def.rewardAmount() > 0) {
                    CombatTrainingHandler.grantXp(player, def.rewardAmount());
                }
            }
            case SKILL_UNLOCK -> grantSkillUnlock(player, def);
        }
    }

    /** Raises the named skill by the reward amount of levels (at least 1), clamped to MAX_LEVEL. */
    private static void grantSkillUnlock(ServerPlayer player, QuestDefinition def) {
        MartialSkills.Skill skill = MartialSkills.Skill.byId(def.targetRef());
        if (skill == null) {
            return;
        }
        int levels = (int) Math.max(1, Math.round(def.rewardAmount()));
        CompoundTag data = player.getPersistentData();
        int current = MartialSkills.getLevel(player, skill);
        int next = Math.min(MartialSkills.MAX_LEVEL, current + levels);
        data.putInt(skill.nbtKey(), next);
    }

    private static void notifyCompleted(ServerPlayer player, QuestDefinition def) {
        player.displayClientMessage(
                Component.literal("\u00a76\u2714 \u00a7eQuest complete: \u00a7f" + def.id()),
                false);
    }

    
    //  Internal helpers
    

    /**
     * Returns {@code true} when the definition's target reference matches the trigger's. A
     * definition with a {@code null}/blank target matches any trigger target (untargeted quest);
     * otherwise the references must be equal. A mismatch yields no progression and no error.
     */
    private static boolean targetRefMatches(String definitionRef, String triggerRef) {
        if (definitionRef == null || definitionRef.isEmpty()) {
            return true;
        }
        return definitionRef.equals(triggerRef);
    }

    private static List<QuestProgress.Progress> loadProgress(CompoundTag data) {
        if (data.contains(QuestStorage.KEY_QUEST_PROGRESS, Tag.TAG_LIST)) {
            ListTag list = data.getList(QuestStorage.KEY_QUEST_PROGRESS, Tag.TAG_COMPOUND);
            return QuestStorage.decode(list);
        }
        return new ArrayList<>();
    }

    private static void saveProgress(CompoundTag data, List<QuestProgress.Progress> progresses) {
        data.put(QuestStorage.KEY_QUEST_PROGRESS, QuestStorage.encode(progresses));
    }

    /**
     * Finds the existing progress for {@code def}, or creates a fresh {@link QuestProgress.State#ACTIVE}
     * entry at zero progress against the definition's target count.
     */
    private static QuestProgress.Progress findOrCreate(List<QuestProgress.Progress> progresses, QuestDefinition def) {
        for (QuestProgress.Progress p : progresses) {
            if (def.id().equals(p.questId())) {
                return p;
            }
        }
        int target = Math.max(1, def.targetCount());
        return new QuestProgress.Progress(def.id(), QuestProgress.State.ACTIVE, 0, target);
    }

    /** Replaces (or appends) the progress entry for the same quest id. */
    private static void replaceProgress(List<QuestProgress.Progress> progresses, QuestProgress.Progress updated) {
        for (int i = 0; i < progresses.size(); i++) {
            if (progresses.get(i).questId().equals(updated.questId())) {
                progresses.set(i, updated);
                return;
            }
        }
        progresses.add(updated);
    }
}
