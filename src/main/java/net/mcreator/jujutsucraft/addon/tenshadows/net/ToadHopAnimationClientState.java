package net.mcreator.jujutsucraft.addon.tenshadows.net;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Client phase cache that lets the original Toad walk clip pause independently of delayed ground flags. */
public final class ToadHopAnimationClientState {
    private static final Map<Integer, Boolean> AIRBORNE_BY_ENTITY = new ConcurrentHashMap<>();

    private ToadHopAnimationClientState() {
    }

    public static void accept(int entityId, boolean airborne) {
        AIRBORNE_BY_ENTITY.put(entityId, airborne);
    }

    public static Boolean phase(int entityId) {
        return AIRBORNE_BY_ENTITY.get(entityId);
    }

    public static void clear(int entityId) {
        AIRBORNE_BY_ENTITY.remove(entityId);
    }
}
