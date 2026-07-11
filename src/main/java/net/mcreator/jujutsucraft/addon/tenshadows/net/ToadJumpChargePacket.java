package net.mcreator.jujutsucraft.addon.tenshadows.net;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Server-authoritative jump charge used by the ridden Toad HUD. */
public record ToadJumpChargePacket(int percent) {
    public ToadJumpChargePacket {
        percent = Math.max(0, Math.min(100, percent));
    }

    public static void encode(ToadJumpChargePacket packet, FriendlyByteBuf buffer) {
        buffer.writeByte(packet.percent());
    }

    public static ToadJumpChargePacket decode(FriendlyByteBuf buffer) {
        return new ToadJumpChargePacket(buffer.readUnsignedByte());
    }

    public static void handle(ToadJumpChargePacket packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ToadJumpChargeClientState.accept(packet.percent())));
        context.setPacketHandled(true);
    }
}
