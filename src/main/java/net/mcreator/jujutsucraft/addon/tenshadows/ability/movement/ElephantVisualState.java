package net.mcreator.jujutsucraft.addon.tenshadows.ability.movement;

/** Synced presentation state for addon-controlled original Max Elephant entities. */
public interface ElephantVisualState {
    int jjkbrp$getMode();

    boolean jjkbrp$hasLanded();

    int jjkbrp$getLandedAge();

    int jjkbrp$getOwnerEntityId();

    float jjkbrp$getDamageMultiplier();

    void jjkbrp$setVisualState(int mode, boolean landed, int landedAge,
            int ownerEntityId, float damageMultiplier);
}
