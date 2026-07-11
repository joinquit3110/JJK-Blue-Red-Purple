package net.mcreator.jujutsucraft.addon.piercingblood;

import java.util.Comparator;
import java.util.List;

import net.mcreator.jujutsucraft.entity.BloodBallEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Addon-side bridge for Blood Manipulation Convergence.
 *
 * <p>The base Piercing Blood consumed BloodBall by forcing the old charged {@code cnt6} path.
 * The rework no longer uses that charge model, so this helper consumes a bounded number of matching
 * BloodBall entities as "compressed blood focus" without writing {@code cnt6}.</p>
 */
final class ConvergenceFocus {

    private static final double SEARCH_RADIUS = 25.0D;

    private ConvergenceFocus() {
    }

    static int consume(ServerLevel level, Entity caster, Vec3 effectAt, int limit) {
        if (level == null || caster == null || limit <= 0) {
            return 0;
        }

        double nameRanged = caster.getPersistentData().getDouble("NameRanged");
        if (nameRanged == 0.0D) {
            return 0;
        }

        AABB search = new AABB(caster.position(), caster.position()).inflate(SEARCH_RADIUS);
        List<BloodBallEntity> balls = level.getEntitiesOfClass(BloodBallEntity.class, search,
                ball -> isMatchingBloodBall(caster, nameRanged, ball));
        if (balls.isEmpty()) {
            return 0;
        }

        balls.sort(Comparator.comparingDouble(ball -> ball.distanceToSqr(caster)));
        int consumed = 0;
        for (BloodBallEntity ball : balls) {
            if (consumed >= limit) {
                break;
            }
            Vec3 pos = ball.position();
            ball.discard();
            Vec3 fx = effectAt != null ? effectAt : pos;
            VfxSystem.get().hit(level, fx, caster.getLookAngle());
            SoundRouter.shardHit(level, fx);
            consumed++;
        }
        return consumed;
    }

    private static boolean isMatchingBloodBall(Entity caster, double nameRanged, BloodBallEntity ball) {
        if (ball == null || !ball.isAlive() || ball.isRemoved() || ball == caster) {
            return false;
        }
        CompoundTag data = ball.getPersistentData();
        if (data.getDouble("NameRanged_ranged") != nameRanged) {
            return false;
        }
        String owner = data.getString("OWNER_UUID");
        return owner == null || owner.isEmpty() || owner.equals(caster.getStringUUID());
    }
}
