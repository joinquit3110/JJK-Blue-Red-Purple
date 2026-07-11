package net.mcreator.jujutsucraft.addon;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * Client-bound packet that drives the Piercing Blood Normal_Variant aiming zoom (Requirement 8.4).
 *
 * <p>Mirrors {@link RctAwakeningCutscenePacket}: it carries a single {@code zoom} multiplier and, on the
 * client, dispatches to {@link PiercingBloodFovClientState}. A positive zoom requests the aiming zoom
 * (eases the FOV in); a non-positive zoom clears it (eases the FOV back to the default). All dispatch
 * happens on the client only via {@link DistExecutor#unsafeRunWhenOn(Dist, Supplier)} so the class stays
 * safe to load on a dedicated server.</p>
 *
 * <p>The static {@link #setZoom(ServerPlayer, float)} / {@link #clearZoom(ServerPlayer)} helpers send the
 * packet to a single player over {@link ModNetworking#CHANNEL} using {@link PacketDistributor#PLAYER}. The
 * {@code CHANNEL.registerMessage} registration for this packet lives in {@code ModNetworking.register()}.</p>
 */
public class PiercingBloodFovPacket {
    /** The requested aiming zoom multiplier; values > 0 zoom in, values <= 0 request a clear. */
    private final float zoom;

    public PiercingBloodFovPacket(float zoom) {
        this.zoom = zoom;
    }

    public static void encode(PiercingBloodFovPacket pkt, FriendlyByteBuf buf) {
        buf.writeFloat(pkt.zoom);
    }

    public static PiercingBloodFovPacket decode(FriendlyByteBuf buf) {
        return new PiercingBloodFovPacket(buf.readFloat());
    }

    public static void handle(PiercingBloodFovPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> {
                    if (pkt.zoom <= 0.0f) {
                        PiercingBloodFovClientState.clear();
                    } else {
                        PiercingBloodFovClientState.setZoom(pkt.zoom);
                    }
                }));
        ctx.setPacketHandled(true);
    }

    /**
     * Sends a zoom request to a single player, starting the Normal_Variant aiming zoom on their client.
     *
     * @param player the caster player to zoom
     * @param zoom   the target FOV modifier multiplier (values below 1.0 zoom in)
     */
    public static void setZoom(ServerPlayer player, float zoom) {
        if (player == null) {
            return;
        }
        ModNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), (Object) new PiercingBloodFovPacket(zoom));
    }

    /**
     * Sends a clear request to a single player, easing their client FOV back to the default (Requirement 8.5).
     *
     * @param player the caster player whose aiming zoom should be cleared
     */
    public static void clearZoom(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ModNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), (Object) new PiercingBloodFovPacket(0.0f));
    }
}
