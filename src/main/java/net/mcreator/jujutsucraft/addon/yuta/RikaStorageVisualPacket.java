package net.mcreator.jujutsucraft.addon.yuta;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.mcreator.jujutsucraft.addon.ModNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

public class RikaStorageVisualPacket {
    public static final int MODE_OPEN = 1;
    public static final int MODE_CLOSE = 2;
    public static final int MODE_REFRESH = 3;
    public static final int MODE_STORE = 4;
    public static final int MODE_RETRIEVE = 5;
    public static final int MODE_PAGE_LEFT = 6;
    public static final int MODE_PAGE_RIGHT = 7;

    private final int entityId;
    private final int mode;
    private final int pageStart;
    private final int totalTools;
    private final int selectedSlot;
    private final long seed;
    private final List<ItemStack> tools;

    public RikaStorageVisualPacket(int entityId, int mode, int pageStart, int totalTools, int selectedSlot, long seed, List<ItemStack> tools) {
        this.entityId = entityId;
        this.mode = mode;
        this.pageStart = Math.max(0, pageStart);
        this.totalTools = Math.max(0, totalTools);
        this.selectedSlot = selectedSlot;
        this.seed = seed;
        this.tools = tools == null ? List.of() : List.copyOf(tools);
    }

    public static void encode(RikaStorageVisualPacket pkt, FriendlyByteBuf buf) {
        buf.writeVarInt(pkt.entityId);
        buf.writeVarInt(pkt.mode);
        buf.writeVarInt(pkt.pageStart);
        buf.writeVarInt(pkt.totalTools);
        buf.writeByte(pkt.selectedSlot);
        buf.writeLong(pkt.seed);
        buf.writeVarInt(pkt.tools.size());
        for (ItemStack stack : pkt.tools) {
            buf.writeItem(stack);
        }
    }

    public static RikaStorageVisualPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        int mode = buf.readVarInt();
        int pageStart = buf.readVarInt();
        int totalTools = buf.readVarInt();
        int selectedSlot = buf.readByte();
        long seed = buf.readLong();
        int count = Math.max(0, Math.min(16, buf.readVarInt()));
        List<ItemStack> tools = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            tools.add(buf.readItem());
        }
        return new RikaStorageVisualPacket(entityId, mode, pageStart, totalTools, selectedSlot, seed, tools);
    }

    public static void handle(RikaStorageVisualPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> RikaStorageVisualClient.show(pkt.entityId, pkt.mode, pkt.pageStart, pkt.totalTools, pkt.selectedSlot, pkt.seed, pkt.tools)));
        ctx.setPacketHandled(true);
    }

    public static void send(Entity rika, int mode, int pageStart, int totalTools, int selectedSlot, List<ItemStack> tools) {
        if (rika == null || rika.level().isClientSide) {
            return;
        }
        long seed = rika.level().getGameTime() ^ rika.getUUID().getLeastSignificantBits();
        ModNetworking.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> rika),
                (Object)new RikaStorageVisualPacket(rika.getId(), mode, pageStart, totalTools, selectedSlot, seed, tools));
    }
}
