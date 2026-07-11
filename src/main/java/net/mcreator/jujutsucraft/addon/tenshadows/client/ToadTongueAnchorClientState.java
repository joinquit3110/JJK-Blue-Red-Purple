package net.mcreator.jujutsucraft.addon.tenshadows.client;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.mcreator.jujutsucraft.entity.ToadEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** Last rendered world position of the original animated Toad tongue bone. */
public final class ToadTongueAnchorClientState {
    private static final Map<UUID, Anchor> ANCHORS = new ConcurrentHashMap<>();

    private ToadTongueAnchorClientState() {
    }

    public static void update(ToadEntity toad, Vector3d position) {
        if (toad != null && position != null) {
            Vec3 candidate = new Vec3(position.x, position.y, position.z);
            if (finite(candidate) && candidate.distanceToSqr(toad.position()) <= 16.0D) {
                ANCHORS.put(toad.getUUID(), new Anchor(candidate, toad.tickCount));
            } else {
                ANCHORS.remove(toad.getUUID());
            }
        }
    }

    public static Vec3 resolve(ToadEntity toad, Vec3 fallback) {
        if (toad == null) {
            return fallback;
        }
        Anchor anchor = ANCHORS.get(toad.getUUID());
        if (anchor == null || toad.tickCount - anchor.tick() > 2
                || !finite(anchor.position()) || anchor.position().distanceToSqr(toad.position()) > 16.0D) {
            ANCHORS.remove(toad.getUUID());
            return fallback;
        }
        return anchor.position();
    }

    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x)
                && Double.isFinite(point.y) && Double.isFinite(point.z);
    }

    private record Anchor(Vec3 position, int tick) {
    }
}
