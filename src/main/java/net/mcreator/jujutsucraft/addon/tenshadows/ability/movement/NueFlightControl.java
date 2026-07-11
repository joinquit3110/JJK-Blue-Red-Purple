package net.mcreator.jujutsucraft.addon.tenshadows.ability.movement;

/** Pure input-to-motion mapping shared by server authority and client prediction. */
public final class NueFlightControl {
    private NueFlightControl() {
    }

    public record Motion(double x, double y, double z) {
    }

    public static Motion calculate(float yawDegrees, float forwardInput, float strafeInput,
                                   boolean ascend, boolean descend, double horizontalSpeed,
                                   double verticalSpeed, double previousVerticalSpeed) {
        double radians = Math.toRadians(yawDegrees);
        double forwardX = -Math.sin(radians);
        double forwardZ = Math.cos(radians);
        double rightX = -forwardZ;
        double rightZ = forwardX;
        double forward = clampInput(forwardInput);
        double strafe = clampInput(strafeInput);
        double length = Math.sqrt(forward * forward + strafe * strafe);
        if (length > 1.0D) {
            forward /= length;
            strafe /= length;
        }

        double speed = Math.max(0.0D, horizontalSpeed);
        double vertical = Math.max(0.0D, verticalSpeed);
        double x = (forwardX * forward + rightX * strafe) * speed;
        double z = (forwardZ * forward + rightZ * strafe) * speed;
        double y = ascend == descend ? finiteOrZero(previousVerticalSpeed) * 0.45D
                : (ascend ? vertical : -vertical);
        return new Motion(x, y, z);
    }

    private static double clampInput(float input) {
        if (!Float.isFinite(input)) {
            return 0.0D;
        }
        return Math.max(-1.0D, Math.min(1.0D, input));
    }

    private static double finiteOrZero(double value) {
        return Double.isFinite(value) ? value : 0.0D;
    }
}
