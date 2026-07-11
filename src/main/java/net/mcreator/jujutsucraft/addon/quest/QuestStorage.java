package net.mcreator.jujutsucraft.addon.quest;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;

/**
 * Serialization for {@link QuestProgress.Progress} into PersistentData, plus a
 * clone-copy helper symmetric to
 * {@code CombatTrainingHandler.copyTrainingData}.
 *
 * <p>All quest progress is stored under the {@code jjkbrp_quest_progress} key as
 * a {@link ListTag}, where each entry is a {@link CompoundTag} carrying the
 * quest id, state, current and target values. Decoding is defensive: malformed
 * entries (missing fields or non-positive target) are skipped rather than
 * throwing, so corrupt or partial data never breaks load.</p>
 */
public final class QuestStorage {

    /** PersistentData key holding the serialized quest progress list. */
    public static final String KEY_QUEST_PROGRESS = "jjkbrp_quest_progress";

    private static final String TAG_QUEST_ID = "questId";
    private static final String TAG_STATE = "state";
    private static final String TAG_CURRENT = "current";
    private static final String TAG_TARGET = "target";

    private QuestStorage() {}

    /**
     * Encodes a list of quest progress entries into a {@link ListTag}. Null
     * entries in the input are skipped.
     */
    public static ListTag encode(List<QuestProgress.Progress> progresses) {
        ListTag list = new ListTag();
        if (progresses == null) return list;
        for (QuestProgress.Progress p : progresses) {
            if (p == null) continue;
            String questId = p.questId();
            QuestProgress.State state = p.state();
            CompoundTag tag = new CompoundTag();
            tag.putString(TAG_QUEST_ID, questId != null ? questId : "");
            tag.putString(TAG_STATE, (state != null ? state : QuestProgress.State.LOCKED).name());
            tag.putInt(TAG_CURRENT, p.current());
            tag.putInt(TAG_TARGET, p.target());
            list.add(tag);
        }
        return list;
    }

    /**
     * Decodes a {@link ListTag} back into a list of quest progress entries.
     * Invalid entries (wrong tag type, missing fields, blank quest id,
     * unrecognized state, or {@code target <= 0}) are skipped without throwing.
     */
    public static List<QuestProgress.Progress> decode(ListTag list) {
        List<QuestProgress.Progress> result = new ArrayList<>();
        if (list == null) return result;
        for (int i = 0; i < list.size(); i++) {
            Tag raw = list.get(i);
            if (!(raw instanceof CompoundTag tag)) continue;
            if (!tag.contains(TAG_QUEST_ID) || !tag.contains(TAG_STATE)
                    || !tag.contains(TAG_CURRENT) || !tag.contains(TAG_TARGET)) {
                continue;
            }
            String questId = tag.getString(TAG_QUEST_ID);
            if (questId.isEmpty()) continue;

            QuestProgress.State state = parseState(tag.getString(TAG_STATE));
            if (state == null) continue;

            int target = tag.getInt(TAG_TARGET);
            if (target <= 0) continue;

            int current = tag.getInt(TAG_CURRENT);
            result.add(new QuestProgress.Progress(questId, state, current, target));
        }
        return result;
    }

    /**
     * Copies quest progress from one entity's PersistentData to another's,
     * symmetric to {@code CombatTrainingHandler.copyTrainingData}. Used to keep
     * quest progress across clone / death / dimension change.
     */
    public static void copyQuestProgress(Entity from, Entity to) {
        if (from == null || to == null || to.level().isClientSide()) return;
        CompoundTag source = from.getPersistentData();
        CompoundTag target = to.getPersistentData();
        if (source.contains(KEY_QUEST_PROGRESS, Tag.TAG_LIST)) {
            // Re-encode the decoded list so only valid entries carry over.
            ListTag stored = source.getList(KEY_QUEST_PROGRESS, Tag.TAG_COMPOUND);
            ListTag clean = encode(decode(stored));
            target.put(KEY_QUEST_PROGRESS, clean);
        }
    }

    private static QuestProgress.State parseState(String name) {
        if (name == null || name.isEmpty()) return null;
        for (QuestProgress.State s : QuestProgress.State.values()) {
            if (s.name().equals(name)) return s;
        }
        return null;
    }
}
