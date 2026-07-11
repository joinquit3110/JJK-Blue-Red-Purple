package net.mcreator.jujutsucraft.addon.tenshadows.entity.rabbit;

/** Pure layout helper that packs rendered rabbits into a load-bearing wave instead of floating rows. */
public final class RabbitWaveLayout {
    private RabbitWaveLayout() {
    }

    public static float bracedY(float x, float desiredY, float z, float scale, float groundY,
            float[] supportX, float[] supportY, float[] supportZ, float[] supportScale, int supportCount) {
        float safeScale = Math.max(0.2F, scale);
        if (desiredY <= groundY + 0.5F * safeScale || supportCount <= 0) {
            return groundY;
        }

        int best = -1;
        float bestTop = groundY;
        float bestScore = Float.MAX_VALUE;
        int count = Math.min(supportCount,
                Math.min(Math.min(supportX.length, supportY.length), Math.min(supportZ.length, supportScale.length)));
        for (int index = 0; index < count; index++) {
            float otherScale = Math.max(0.2F, supportScale[index]);
            float dx = x - supportX[index];
            float dz = z - supportZ[index];
            float horizontalDistance = (float)Math.sqrt(dx * dx + dz * dz);
            float contactReach = 0.72F * (safeScale + otherScale);
            if (horizontalDistance > contactReach) {
                continue;
            }
            float contactY = supportY[index] + 0.72F * (safeScale + otherScale) * 0.5F;
            if (contactY > desiredY + 0.48F) {
                continue;
            }
            float score = Math.abs(desiredY - contactY) + horizontalDistance * 0.18F;
            if (score < bestScore) {
                best = index;
                bestTop = contactY;
                bestScore = score;
            }
        }
        return best >= 0 ? bestTop : desiredY;
    }
}
