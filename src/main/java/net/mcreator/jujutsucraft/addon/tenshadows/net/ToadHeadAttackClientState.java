package net.mcreator.jujutsucraft.addon.tenshadows.net;

import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/** One-shot client pulses for replaying the original jaw-only Toad attack controller. */
public final class ToadHeadAttackClientState {
    private static final Map<UUID, Queue<AttackPulse>> PULSES = new ConcurrentHashMap<>();

    private ToadHeadAttackClientState() {
    }

    public static void accept(UUID entityUuid, boolean barrage, long revision) {
        PULSES.computeIfAbsent(entityUuid, ignored -> new ConcurrentLinkedQueue<>())
                .add(new AttackPulse(barrage, revision));
    }

    public static AttackPulse consume(UUID entityUuid) {
        Queue<AttackPulse> queue = PULSES.get(entityUuid);
        if (queue == null) {
            return null;
        }
        AttackPulse pulse = queue.poll();
        if (queue.isEmpty()) {
            PULSES.remove(entityUuid, queue);
        }
        return pulse;
    }

    public record AttackPulse(boolean barrage, long revision) {
    }
}
