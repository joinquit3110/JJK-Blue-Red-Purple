package net.mcreator.jujutsucraft.addon.combat;

import net.mcreator.jujutsucraft.addon.AddonGlowManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

/**
 * Clears short-lived martial runtime state when debug/admin actions lower or reset martial training.
 */
public final class MartialTransientState {
    private MartialTransientState() {
    }

    public static boolean clearForSkillLevel(LivingEntity entity, MartialSkills.Skill skill, int level) {
        if (entity == null || skill == null) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        boolean changed = false;
        if (skill == MartialSkills.Skill.DODGE_REFLEX && level <= 0) {
            changed |= clearDodgeReflexTransient(entity, data);
        }
        if (skill == MartialSkills.Skill.GUARD_REFINEMENT && level < MartialSkills.PARRY_UNLOCK_LEVEL) {
            changed |= clearGuardRefinementTransient(entity, data);
        }
        if (skill == MartialSkills.Skill.GRAPPLER && level <= 0) {
            ComboState state = ComboHandler.getState(data);
            if (state == ComboState.GRAB_STARTUP || state == ComboState.GRAB_HOLD
                    || state == ComboState.GRAB_THROW || state == ComboState.BEATDOWN
                    || state == ComboState.BEATDOWN_FINISHER) {
                ComboHandler.resetComboPreservingHits(entity);
                changed = true;
            }
        }
        if (skill == MartialSkills.Skill.BEATDOWN && level <= 0) {
            ComboState state = ComboHandler.getState(data);
            if (state == ComboState.BEATDOWN || state == ComboState.BEATDOWN_FINISHER) {
                ComboHandler.resetComboPreservingHits(entity);
                changed = true;
            }
        }
        return changed;
    }

    public static boolean clearAfterTrainingReset(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        CompoundTag data = entity.getPersistentData();
        boolean changed = false;
        changed |= clearDodgeReflexTransient(entity, data);
        changed |= clearGuardRefinementTransient(entity, data);
        if (ComboHandler.getState(data) != ComboState.IDLE || data.getInt(ComboConstants.KEY_HIT_COUNT) > 0
                || data.getInt(ComboConstants.KEY_COMBO_COUNT) > 0) {
            ComboHandler.resetCombo(entity);
            changed = true;
        }
        return changed;
    }

    private static boolean clearDodgeReflexTransient(LivingEntity entity, CompoundTag data) {
        boolean changed = false;
        changed |= removeIfPresent(data, ComboConstants.KEY_DODGE_IFRAME_UNTIL);
        changed |= removeIfPresent(data, ComboConstants.KEY_PERFECT_DEFENSE_HANDLED_TICK);
        if (entity != null && entity.invulnerableTime > 0) {
            entity.invulnerableTime = 0;
            changed = true;
        }
        AddonGlowManager.clearIframeGlow(entity);
        return changed;
    }

    private static boolean clearGuardRefinementTransient(LivingEntity entity, CompoundTag data) {
        boolean changed = false;
        changed |= removeIfPresent(data, ComboConstants.KEY_PERFECT_DEFENSE_HANDLED_TICK);
        changed |= removeIfPresent(data, ComboConstants.KEY_SUPPRESS_BASE_GUARD_ANIM_UNTIL);
        changed |= removeIfPresent(data, ComboConstants.KEY_GUARD_QUEUED);
        changed |= removeIfPresent(data, ComboConstants.KEY_GUARD_QUEUED_UNTIL);
        changed |= removeIfPresent(data, ComboConstants.KEY_AUTO_COUNTER_ACTIVE);
        changed |= removeIfPresent(data, ComboConstants.KEY_AUTO_COUNTER_LEFT);
        changed |= removeIfPresent(data, ComboConstants.KEY_AUTO_COUNTER_TIMER);
        if (ComboHandler.getState(data) == ComboState.COUNTER_BEATDOWN) {
            ComboHandler.resetComboPreservingHits(entity);
            changed = true;
        }
        return changed;
    }

    private static boolean removeIfPresent(CompoundTag data, String key) {
        if (data == null || key == null) {
            return false;
        }
        boolean present = data.contains(key);
        data.remove(key);
        return present;
    }
}
