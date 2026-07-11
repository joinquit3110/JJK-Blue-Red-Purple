package net.mcreator.jujutsucraft.addon.piercingblood;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.phys.Vec3;

/**
 * Pure math module: samples the Normal_Variant blood beam path as a Catmull-Rom
 * poly-curve. This class has no Minecraft-runtime dependency beyond {@link Vec3}
 * and is therefore unit- and property-testable in isolation.
 *
 * <p>Guarantees (see design Correctness Properties 5, 6, 7):
 * <ul>
 *   <li><b>Positional continuity</b> — consecutive samples along a strand are
 *       spaced no farther apart than {@link #SAMPLE_STEP} (no gaps).</li>
 *   <li><b>C1 tangent continuity</b> — the underlying Catmull-Rom curve is C1
 *       continuous across control-point joins, so there are no corner/straight-line
 *       discontinuities between control points.</li>
 *   <li><b>Both hand anchors are strand origins</b> — one strand is produced per
 *       hand anchor and each strand's first sample equals its hand anchor.</li>
 *   <li><b>Bounded arc length</b> — the cumulative arc length of each sampled
 *       strand never exceeds {@code maxLength}.</li>
 * </ul>
 *
 * <p>Degenerate inputs are handled defensively so no {@link Double#NaN} can leak:
 * fewer than two distinct control points collapses to a straight, continuous
 * segment from the origin to the head; a zero-length look (head coincident with
 * the origin and no interior control points) yields a single-point strand at the
 * origin (the caller reuses the previous head by passing it in as {@code head}).
 */
public final class BeamCurve {

    /** Maximum spacing between consecutive emitted samples along a strand (blocks). */
    public static final double SAMPLE_STEP = 0.5;

    /** Distance below which two points are treated as coincident. */
    private static final double EPSILON = 1.0e-6;

    /** Extra subdivision factor to keep sub-steps small through curved segments. */
    private static final int CURVATURE_SAFETY = 2;

    private BeamCurve() {
    }

    /**
     * Samples every beam strand and returns their points flattened into a single
     * list, in strand order. Consumers (damage sweep, VFX) simply iterate the
     * whole list; the flattened form still satisfies the per-strand guarantees.
     *
     * @param handAnchors the caster's hand anchors; each non-null entry is a strand origin
     * @param controlPoints rolling control-point history (may be null/empty)
     * @param head          the leading beam head (may be null → reuse origin)
     * @param maxLength      the configured beam length; each strand is bounded by this
     * @return the flattened sampled points of all strands (never null, never containing NaN)
     */
    public static List<Vec3> sample(Vec3[] handAnchors, List<Vec3> controlPoints, Vec3 head, double maxLength) {
        List<List<Vec3>> strands = sampleStrands(handAnchors, controlPoints, head, maxLength);
        List<Vec3> flat = new ArrayList<>();
        for (List<Vec3> strand : strands) {
            flat.addAll(strand);
        }
        return flat;
    }

    /**
     * Samples one strand per hand anchor. Each strand originates at its hand
     * anchor, flows through the shared control points, and ends at (or before,
     * when arc-length-bounded) the head.
     *
     * @return a list of strands; each strand's first element equals its origin anchor
     */
    public static List<List<Vec3>> sampleStrands(Vec3[] handAnchors, List<Vec3> controlPoints, Vec3 head,
                                                  double maxLength) {
        List<Vec3> origins = new ArrayList<>();
        if (handAnchors != null) {
            for (Vec3 anchor : handAnchors) {
                if (anchor != null && isFinite(anchor)) {
                    origins.add(anchor);
                }
            }
        }
        if (origins.isEmpty()) {
            // No usable anchors: fall back to the head (or ZERO) so callers never see NaN.
            origins.add(head != null && isFinite(head) ? head : Vec3.ZERO);
        }

        List<List<Vec3>> strands = new ArrayList<>(origins.size());
        for (Vec3 origin : origins) {
            strands.add(sampleStrand(origin, controlPoints, head, maxLength));
        }
        return strands;
    }

    /** Samples a single strand from {@code origin} through control points to {@code head}. */
    private static List<Vec3> sampleStrand(Vec3 origin, List<Vec3> controlPoints, Vec3 head, double maxLength) {
        List<Vec3> spine = buildSpine(origin, controlPoints, head);
        List<Vec3> out = new ArrayList<>();
        out.add(spine.get(0));

        // Degenerate spine (single distinct point) or non-positive budget: origin only.
        if (spine.size() < 2 || !(maxLength > EPSILON)) {
            return out;
        }

        double acc = 0.0;
        for (int i = 0; i < spine.size() - 1; i++) {
            Vec3 p1 = spine.get(i);
            Vec3 p2 = spine.get(i + 1);
            Vec3 p0 = (i == 0) ? p1 : spine.get(i - 1);
            Vec3 p3 = (i + 2 < spine.size()) ? spine.get(i + 2) : p2;

            double chord = p1.distanceTo(p2);
            int steps = Math.max(1, (int) Math.ceil(chord / SAMPLE_STEP)) * CURVATURE_SAFETY;

            for (int j = 1; j <= steps; j++) {
                double t = (double) j / steps;
                Vec3 pt = catmullRom(p0, p1, p2, p3, t);
                Vec3 last = out.get(out.size() - 1);
                double d = last.distanceTo(pt);
                if (d <= EPSILON) {
                    continue; // skip coincident samples (keeps spacing meaningful, avoids zero-length dirs)
                }
                if (acc + d > maxLength) {
                    double remain = maxLength - acc;
                    if (remain > EPSILON) {
                        Vec3 dir = pt.subtract(last).normalize();
                        out.add(last.add(dir.scale(remain)));
                    }
                    return out; // arc-length budget exhausted
                }
                acc += d;
                out.add(pt);
            }
        }
        return out;
    }

    /**
     * Builds the ordered list of distinct control points the Catmull-Rom curve
     * interpolates through: {@code [origin, ...distinct control points..., head]}.
     * Consecutive coincident points are dropped so no zero-length segment can
     * produce a NaN tangent.
     */
    private static List<Vec3> buildSpine(Vec3 origin, List<Vec3> controlPoints, Vec3 head) {
        List<Vec3> spine = new ArrayList<>();
        spine.add(origin);
        if (controlPoints != null) {
            for (Vec3 cp : controlPoints) {
                if (cp != null && isFinite(cp) && isDistinctFromLast(spine, cp)) {
                    spine.add(cp);
                }
            }
        }
        if (head != null && isFinite(head) && isDistinctFromLast(spine, head)) {
            spine.add(head);
        }
        return spine;
    }

    private static boolean isDistinctFromLast(List<Vec3> spine, Vec3 candidate) {
        Vec3 last = spine.get(spine.size() - 1);
        return last.distanceToSqr(candidate) > EPSILON * EPSILON;
    }

    private static boolean isFinite(Vec3 v) {
        return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
    }

    /**
     * Evaluates the uniform Catmull-Rom spline for the segment {@code p1 → p2}
     * using {@code p0} and {@code p3} as the neighbouring control points.
     * Interpolates {@code p1} at {@code t = 0} and {@code p2} at {@code t = 1}.
     * The shared tangent {@code 0.5·(p2 − p0)} at each control point guarantees
     * C1 continuity across segment joins.
     */
    public static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double t2 = t * t;
        double t3 = t2 * t;

        double x = 0.5 * ((2.0 * p1.x)
                + (-p0.x + p2.x) * t
                + (2.0 * p0.x - 5.0 * p1.x + 4.0 * p2.x - p3.x) * t2
                + (-p0.x + 3.0 * p1.x - 3.0 * p2.x + p3.x) * t3);
        double y = 0.5 * ((2.0 * p1.y)
                + (-p0.y + p2.y) * t
                + (2.0 * p0.y - 5.0 * p1.y + 4.0 * p2.y - p3.y) * t2
                + (-p0.y + 3.0 * p1.y - 3.0 * p2.y + p3.y) * t3);
        double z = 0.5 * ((2.0 * p1.z)
                + (-p0.z + p2.z) * t
                + (2.0 * p0.z - 5.0 * p1.z + 4.0 * p2.z - p3.z) * t2
                + (-p0.z + 3.0 * p1.z - 3.0 * p2.z + p3.z) * t3);
        return new Vec3(x, y, z);
    }
}
