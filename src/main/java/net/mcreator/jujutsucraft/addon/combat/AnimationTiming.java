package net.mcreator.jujutsucraft.addon.combat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Data-derived timing for the addon player animation clips.
 *
 * <p>The gameplay code should not cut a clip using fixed tick constants. These helpers read the packaged
 * player-animation JSON and derive both total duration and the strongest motion keyframe used as impact.</p>
 */
public final class AnimationTiming {
    private static final int TICKS_PER_SECOND = 20;
    private static final Map<String, JsonObject> ANIMATION_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Integer> DURATION_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Integer> IMPACT_CACHE = new ConcurrentHashMap<>();

    private AnimationTiming() {
    }

    public static int durationTicks(String animationName, int fallbackTicks) {
        if (animationName == null || animationName.isBlank()) {
            return Math.max(1, fallbackTicks);
        }
        return DURATION_CACHE.computeIfAbsent(animationName, name -> {
            JsonObject animation = loadAnimation(name);
            if (animation == null || !animation.has("animation_length")) {
                return Math.max(1, fallbackTicks);
            }
            double seconds = animation.get("animation_length").getAsDouble();
            return Math.max(1, (int)Math.ceil(seconds * TICKS_PER_SECOND));
        });
    }

    public static int stopDelayTicks(String animationName, int fallbackTicks) {
        return durationTicks(animationName, fallbackTicks) + 1;
    }

    public static int impactTick(String animationName, int fallbackTicks) {
        if (animationName == null || animationName.isBlank()) {
            return Math.max(1, fallbackTicks);
        }
        return IMPACT_CACHE.computeIfAbsent(animationName, name -> deriveImpactTick(name, fallbackTicks));
    }

    private static int deriveImpactTick(String animationName, int fallbackTicks) {
        JsonObject animation = loadAnimation(animationName);
        int durationTicks = durationTicks(animationName, fallbackTicks);
        if (animation == null || !animation.has("bones") || !animation.get("bones").isJsonObject()) {
            return Math.min(durationTicks, Math.max(1, fallbackTicks));
        }

        Map<Double, Double> scores = new HashMap<>();
        JsonObject bones = animation.getAsJsonObject("bones");
        for (Map.Entry<String, JsonElement> boneEntry : bones.entrySet()) {
            String boneName = boneEntry.getKey().toLowerCase(Locale.ROOT);
            if (!isMotionBone(boneName) || !boneEntry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject bone = boneEntry.getValue().getAsJsonObject();
            scoreTransformKeyframes(bone.get("rotation"), scores);
            scoreTransformKeyframes(bone.get("position"), scores);
        }
        if (scores.isEmpty()) {
            return Math.min(durationTicks, Math.max(1, fallbackTicks));
        }

        double bestTime = scores.entrySet().stream()
                .max(Comparator.<Map.Entry<Double, Double>>comparingDouble(Map.Entry::getValue)
                        .thenComparingDouble(entry -> -entry.getKey()))
                .map(Map.Entry::getKey)
                .orElse(Math.max(0.05D, fallbackTicks / (double)TICKS_PER_SECOND));
        int tick = (int)Math.ceil(bestTime * TICKS_PER_SECOND);
        return Math.max(1, Math.min(durationTicks, tick));
    }

    private static boolean isMotionBone(String boneName) {
        return boneName.contains("arm")
                || boneName.contains("leg")
                || boneName.equals("body")
                || boneName.equals("torso");
    }

    private static void scoreTransformKeyframes(JsonElement transform, Map<Double, Double> scores) {
        if (transform == null || !transform.isJsonObject()) {
            return;
        }
        JsonObject object = transform.getAsJsonObject();
        if (object.has("vector")) {
            return;
        }
        List<Map.Entry<Double, double[]>> keyframes = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            try {
                double time = Double.parseDouble(entry.getKey());
                double[] vector = vector(entry.getValue());
                if (vector != null) {
                    keyframes.add(Map.entry(time, vector));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        keyframes.sort(Comparator.comparingDouble(Map.Entry::getKey));
        double[] previous = null;
        for (Map.Entry<Double, double[]> keyframe : keyframes) {
            double[] current = keyframe.getValue();
            if (previous != null) {
                double score = 0.0D;
                for (int i = 0; i < Math.min(previous.length, current.length); i++) {
                    score += Math.abs(current[i] - previous[i]);
                }
                scores.merge(keyframe.getKey(), score, Double::sum);
            }
            previous = current;
        }
    }

    private static double[] vector(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        JsonElement vectorElement = element.getAsJsonObject().get("vector");
        if (vectorElement == null || !vectorElement.isJsonArray()) {
            return null;
        }
        double[] vector = new double[Math.min(3, vectorElement.getAsJsonArray().size())];
        for (int i = 0; i < vector.length; i++) {
            JsonElement value = vectorElement.getAsJsonArray().get(i);
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                return null;
            }
            vector[i] = value.getAsDouble();
        }
        return vector;
    }

    private static JsonObject loadAnimation(String animationName) {
        return ANIMATION_CACHE.computeIfAbsent(animationName, AnimationTiming::loadAnimationUncached);
    }

    private static JsonObject loadAnimationUncached(String animationName) {
        String path = "assets/jujutsucraft/player_animation/" + animationName + ".json";
        try (InputStream stream = AnimationTiming.class.getClassLoader().getResourceAsStream(path)) {
            if (stream == null) {
                return null;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!root.has("animations") || !root.get("animations").isJsonObject()) {
                return null;
            }
            JsonObject animations = root.getAsJsonObject("animations");
            JsonElement animation = animations.get(animationName);
            return animation != null && animation.isJsonObject() ? animation.getAsJsonObject() : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
