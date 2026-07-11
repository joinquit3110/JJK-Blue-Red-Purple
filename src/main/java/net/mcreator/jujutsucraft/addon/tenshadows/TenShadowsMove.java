package net.mcreator.jujutsucraft.addon.tenshadows;

public enum TenShadowsMove {
    SHADOW_HOUNDS("shadow_hounds", "jujutsucraft:skill_divine_dogs", 6, 200, 200),
    REVEAL("reveal", "jujutsucraft:skill_divine_dogs", -1, 100, 100),
    FALL_COVER("fall_cover", null, -1, 250, 50),
    ELEPHANT_CATCH("elephant_catch", "jujutsucraft:skill_max_elephant", 11, 750, 100),
    RABBIT_SURF("rabbit_surf", "jujutsucraft:skill_rabbit_escape", 12, 125, 120),
    ELEPHANT_STOMP("elephant_stomp", "jujutsucraft:skill_max_elephant", 11, 750, 200),
    PIERCING_WATER("piercing_water", "jujutsucraft:skill_max_elephant", 11, 750, 160),
    OROCHI_GRAB("orochi_grab", "jujutsucraft:skill_great_serpent", 9, 300, 160),
    TOAD_TRAP("toad_trap", "jujutsucraft:skill_toad", 10, 225, 200),
    OX_CHARGE("ox_charge", "jujutsucraft:skill_piercing_ox", 14, 400, 160),
    OX_RIDE("ox_ride", "jujutsucraft:skill_piercing_ox", 14, 400, 200);

    private final String id;
    private final String advancement;
    private final int selectId;
    private final int defaultCe;
    private final int defaultCooldown;

    TenShadowsMove(String id, String advancement, int selectId, int defaultCe, int defaultCooldown) {
        this.id = id;
        this.advancement = advancement;
        this.selectId = selectId;
        this.defaultCe = defaultCe;
        this.defaultCooldown = defaultCooldown;
    }

    public String id() {
        return id;
    }

    public String advancement() {
        return advancement;
    }

    public int selectId() {
        return selectId;
    }

    /** Base Fushiguro wheel slots whose original skill shares this addon's cooldown lock. */
    public boolean appliesToSelect(int selectedId) {
        return switch (this) {
            case REVEAL -> selectedId == 5 || selectedId == 6 || selectedId == 7;
            case FALL_COVER -> selectedId == 8 || selectedId == 12;
            default -> selectId >= 0 && selectedId == selectId;
        };
    }

    public boolean sharesBaseSlot(TenShadowsMove other) {
        return other != null && selectId >= 0 && selectId == other.selectId;
    }

    public int defaultCe() {
        return defaultCe;
    }

    public int defaultCooldown() {
        return defaultCooldown;
    }

    public String cooldownKey() {
        return "jjkbrp_ts_cd_" + id;
    }
}
