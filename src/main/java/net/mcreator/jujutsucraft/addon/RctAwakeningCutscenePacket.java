package net.mcreator.jujutsucraft.addon;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client-bound packet that starts the RCT Level 3 awakening presentation.
 */
public class RctAwakeningCutscenePacket {
    private final int entityId;
    private final int totalTicks;
    private final int soundTicks;

    public RctAwakeningCutscenePacket(int entityId, int totalTicks, int soundTicks) {
        this.entityId = entityId;
        this.totalTicks = totalTicks;
        this.soundTicks = soundTicks;
    }

    public static void encode(RctAwakeningCutscenePacket pkt, FriendlyByteBuf buf) {
        buf.writeInt(pkt.entityId);
        buf.writeInt(pkt.totalTicks);
        buf.writeInt(pkt.soundTicks);
    }

    public static RctAwakeningCutscenePacket decode(FriendlyByteBuf buf) {
        return new RctAwakeningCutscenePacket(buf.readInt(), buf.readInt(), buf.readInt());
    }

    public static void handle(RctAwakeningCutscenePacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> {
                    if (pkt.totalTicks <= 0 || pkt.soundTicks <= 0) {
                        RctAwakeningClientState.stop(pkt.entityId);
                    } else {
                        RctAwakeningClientState.start(pkt.entityId, pkt.totalTicks, pkt.soundTicks);
                    }
                }));
        ctx.setPacketHandled(true);
    }
}
