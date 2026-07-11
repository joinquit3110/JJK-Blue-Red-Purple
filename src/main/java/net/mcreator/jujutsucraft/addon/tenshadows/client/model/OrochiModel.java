package net.mcreator.jujutsucraft.addon.tenshadows.client.model;

import net.mcreator.jujutsucraft.addon.tenshadows.entity.orochi.OrochiEntity;
import net.mcreator.jujutsucraft.client.model.ModelGreatSerpent;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Animates the exact 147-cube JJC Great Serpent model as an articulated body chain. */
public final class OrochiModel extends ModelGreatSerpent<OrochiEntity> {
    private static final float SOURCE_SPAN_PIXELS = 208.0F;
    private static final float TAIL_TO_GROUND_PIXELS = 83.0F;
    private static final float SOURCE_SECTION_LENGTH_PIXELS = 19.0F;
    private static final float BODY_INTERVALS = 11.0F;
    private static final float SECTION_OVERLAP = 1.08F;

    private final Section[] sections;
    private final Section neckSection;
    private final ModelPart neckChild;
    private final Section headSection;

    public OrochiModel(ModelPart root) {
        super(root);
        sections = new Section[] {
                new Section(bone24, 0.00F, true),
                new Section(bone19, 0.10F, true),
                new Section(bone15, 0.20F, true),
                new Section(bone14, 0.30F, true),
                new Section(bone13, 0.40F, true),
                new Section(bone12, 0.50F, true),
                new Section(bone11, 0.60F, true),
                new Section(bone10, 0.70F, true),
                new Section(bone9, 0.80F, true),
                new Section(bone8, 0.88F, true),
                // These five pieces share one source pivot and must remain a single cross-section.
                new Section(cube_r195, 0.92F, false),
                new Section(cube_r196, 0.92F, false),
                new Section(cube_r197, 0.92F, false),
                new Section(cube_r198, 0.92F, false),
                new Section(cube_r199, 0.92F, false)
        };
        neckSection = new Section(bone, 0.92F, false);
        neckChild = bone.hasChild("bone6_r1") ? bone.getChild("bone6_r1") : null;
        headSection = new Section(Head, 1.0F, false);
    }

    @Override
    public void setupAnim(OrochiEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        float targetSpan = Math.max(4.0F, entity.headDistance() * 16.0F);
        float extension = targetSpan - SOURCE_SPAN_PIXELS;
        // Each source ring is 19 px long. A slight overlap keeps adjacent rings watertight while
        // preserving the original cross-section instead of uniformly scaling the entire model.
        float sectionStretch = Mth.clamp(targetSpan
                / (BODY_INTERVALS * SOURCE_SECTION_LENGTH_PIXELS) * SECTION_OVERLAP, 0.08F, 12.0F);
        float progress = Mth.clamp(entity.constructProgress(), 0.0F, 1.0F);
        float speed = entity.constructMode() == OrochiEntity.PHASE_HOLD ? 0.13F : 0.31F;
        float amplitude = entity.constructMode() == OrochiEntity.PHASE_LUNGE ? 7.0F
                : entity.constructMode() == OrochiEntity.PHASE_DRAG ? 5.2F : 3.4F;

        for (Section section : sections) {
            poseSection(section, targetSpan, extension, sectionStretch, ageInTicks, speed, amplitude, progress,
                    entity.constructMode());
        }
        poseSection(neckSection, targetSpan, extension, sectionStretch, ageInTicks, speed, amplitude, progress,
                entity.constructMode());
        neckSection.part().zScale = 1.0F;
        if (neckChild != null) {
            neckChild.resetPose();
            neckChild.zScale = sectionStretch;
        }

        // Both endpoints stay on the server-authoritative centerline: tail at the entity root and
        // head at headDistance. The head only inherits the final tangent, never a positional sway.
        ModelPart head = headSection.part();
        head.resetPose();
        head.y -= TAIL_TO_GROUND_PIXELS + extension;
        Tangent headTangent = tangent(ageInTicks, speed, 1.0F, amplitude, targetSpan);
        head.zRot += headTangent.lateral();
        head.xRot += headTangent.vertical();
        head.visible = entity.constructMode() != OrochiEntity.PHASE_ERUPT || progress >= 0.9F;
    }

    private static void poseSection(Section section, float targetSpan, float extension, float stretch, float age,
                                    float speed, float amplitude, float progress, int mode) {
        ModelPart part = section.part();
        part.resetPose();
        float t = section.progress();
        part.y -= TAIL_TO_GROUND_PIXELS + extension * t;

        CurvePoint point = curvePoint(age, speed, t, amplitude);
        part.x += point.lateral();
        part.z += point.vertical();
        Tangent tangent = tangent(age, speed, t, amplitude, targetSpan);
        part.zRot += tangent.lateral();
        part.xRot += tangent.vertical();

        if (section.articulated()) {
            part.zScale = stretch;
        } else {
            // The five terminal pieces form one radial cross-section; stretching each one creates
            // spikes and seams rather than extending the neck.
            part.zScale = 1.0F;
        }
        part.visible = mode != OrochiEntity.PHASE_ERUPT || t <= progress + 0.08F;
    }

    private static CurvePoint curvePoint(float age, float speed, float t, float amplitude) {
        float envelope = Mth.sin(Mth.PI * t);
        envelope *= envelope;
        float phase = age * speed - (1.0F - t) * 5.4F;
        float zigZag = (float)(Math.asin(Math.sin(phase)) * (2.0D / Math.PI));
        return new CurvePoint(zigZag * amplitude * envelope,
                Mth.sin(phase * 0.72F + 1.35F) * amplitude * 0.38F * envelope);
    }

    private static Tangent tangent(float age, float speed, float t, float amplitude, float targetSpan) {
        float fromT = Mth.clamp(t - 0.025F, 0.0F, 1.0F);
        float toT = Mth.clamp(t + 0.025F, 0.0F, 1.0F);
        CurvePoint from = curvePoint(age, speed, fromT, amplitude);
        CurvePoint to = curvePoint(age, speed, toT, amplitude);
        float longitudinal = Math.max(0.01F, targetSpan * (toT - fromT));
        float lateral = (float)Math.atan2(to.lateral() - from.lateral(), longitudinal);
        float vertical = (float)-Math.atan2(to.vertical() - from.vertical(), longitudinal);
        return new Tangent(Mth.clamp(lateral, -0.42F, 0.42F),
                Mth.clamp(vertical, -0.28F, 0.28F));
    }

    private record Section(ModelPart part, float progress, boolean articulated) {
    }

    private record CurvePoint(float lateral, float vertical) {
    }

    private record Tangent(float lateral, float vertical) {
    }
}
