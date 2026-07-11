package net.mcreator.jujutsucraft.addon.tenshadows;

import net.minecraft.nbt.CompoundTag;

/** Pure-NBT faction identity shared by targeting, constructs and regression tests. */
final class TenShadowsFaction {
    enum Alignment {
        SORCERER,
        CURSE,
        NEUTRAL
    }

    private TenShadowsFaction() {
    }

    static boolean sharesFriendIdentity(CompoundTag first, CompoundTag second) {
        return matchingNonZero(first, second, "friend_num")
                || matchingNonZero(first, second, "friend_num2")
                || matchingNonZero(first, second, "friend_num_worker");
    }

    static Alignment alignment(CompoundTag data) {
        if (data != null && data.getBoolean("JujutsuSorcerer")) {
            return Alignment.SORCERER;
        }
        if (data != null && (data.getBoolean("CurseUser") || data.getBoolean("CursedSpirit"))) {
            return Alignment.CURSE;
        }
        return Alignment.NEUTRAL;
    }

    static boolean sameCombatFaction(CompoundTag first, CompoundTag second) {
        Alignment a = alignment(first);
        return a != Alignment.NEUTRAL && a == alignment(second);
    }

    static boolean opposingCombatFactions(CompoundTag first, CompoundTag second) {
        Alignment a = alignment(first);
        Alignment b = alignment(second);
        return a != Alignment.NEUTRAL && b != Alignment.NEUTRAL && a != b;
    }

    private static boolean matchingNonZero(CompoundTag first, CompoundTag second, String key) {
        double a = first.getDouble(key);
        double b = second.getDouble(key);
        return a != 0.0D && b != 0.0D && Double.compare(a, b) == 0;
    }
}
