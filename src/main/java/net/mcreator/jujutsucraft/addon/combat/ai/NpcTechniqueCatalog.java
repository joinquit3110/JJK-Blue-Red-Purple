package net.mcreator.jujutsucraft.addon.combat.ai;

import java.util.Locale;

/**
 * Small, explicit catalog for original-mod NPC AI procedures that expose a reliable
 * {@code UseCursedTechnique} lever.
 *
 * <p>This is intentionally conservative. Many JJC NPCs have cursed techniques, but most of their
 * generated AI procedures do not read the shared lever, so listing them here would make the utility
 * brain commit to a cast request the base AI ignores.</p>
 */
public final class NpcTechniqueCatalog {
    public static final Profile NONE = new Profile(
            "none", "No catalogued technique", Style.NONE,
            0.0D, 0.0D, 0.0D,
            0.0D, 0.0D, 0.0D, 0.0D, 0.0D,
            0.0D, 0.0D,
            40, 24,
            false, false);

    private NpcTechniqueCatalog() {
    }

    public static Profile forEntityId(String entityId) {
        if (entityId == null || entityId.isEmpty()) {
            return NONE;
        }
        String id = entityId.toLowerCase(Locale.ROOT);
        String path = registryPath(id);
        if ("jogo".equals(path)) {
            return new Profile(
                    "jogo", "Jogo flame pressure", Style.AREA_PRESSURE,
                    4.0D, 34.0D, 12.0D,
                    38.0D, 22.0D, 12.0D, 12.0D, 10.0D,
                    8.0D, 6.0D,
                    38, 24,
                    true, true);
        }
        if ("dagon".equals(path)) {
            return new Profile(
                    "dagon", "Dagon area control", Style.AREA_CONTROL,
                    4.0D, 36.0D, 14.0D,
                    34.0D, 20.0D, 8.0D, 8.0D, 14.0D,
                    10.0D, 5.0D,
                    46, 28,
                    true, true);
        }
        if ("uraume".equals(path)) {
            return new Profile(
                    "uraume", "Uraume ice lockdown", Style.LOCKDOWN,
                    3.0D, 30.0D, 10.0D,
                    36.0D, 16.0D, 14.0D, 10.0D, 16.0D,
                    12.0D, 5.0D,
                    34, 22,
                    false, true);
        }
        return NONE;
    }

    public static boolean supportsBaseTechniqueLever(String entityId) {
        return forEntityId(entityId).supportsBaseTechniqueLever();
    }

    public enum Style {
        NONE,
        AREA_PRESSURE,
        AREA_CONTROL,
        LOCKDOWN
    }

    public record Profile(
            String key,
            String label,
            Style style,
            double minRange,
            double maxRange,
            double idealRange,
            double baseScore,
            double combatRampBonus,
            double lowTargetBonus,
            double selfLowHpBonus,
            double pressureBonus,
            double antiDefenseBonus,
            double eliteBonus,
            int normalRecheckTicks,
            int eliteRecheckTicks,
            boolean domainEscalates,
            boolean supportsBaseTechniqueLever) {

        public boolean present() {
            return supportsBaseTechniqueLever && style != Style.NONE;
        }

        public int recheckTicks(boolean elite) {
            int fallback = elite ? eliteRecheckTicks : normalRecheckTicks;
            return Math.max(1, fallback);
        }

        public double rangeFit(double distance) {
            if (!present()) {
                return 0.0D;
            }
            double falloff = Math.max(3.0D, Math.min(8.0D, (maxRange - minRange) * 0.22D));
            if (distance < minRange - falloff || distance > maxRange + falloff) {
                return 0.0D;
            }
            if (distance >= minRange && distance <= maxRange) {
                double span = Math.max(1.0D, Math.max(idealRange - minRange, maxRange - idealRange));
                return clamp01(1.0D - Math.abs(distance - idealRange) / (span * 1.65D));
            }
            if (distance < minRange) {
                return clamp01((distance - (minRange - falloff)) / falloff);
            }
            return clamp01(((maxRange + falloff) - distance) / falloff);
        }
    }

    private static double clamp01(double value) {
        if (value <= 0.0D) {
            return 0.0D;
        }
        return value >= 1.0D ? 1.0D : value;
    }

    private static String registryPath(String id) {
        int split = id.indexOf(':');
        return split >= 0 && split + 1 < id.length() ? id.substring(split + 1) : id;
    }
}
