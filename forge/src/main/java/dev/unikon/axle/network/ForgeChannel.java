package dev.unikon.axle.network;

import dev.unikon.axle.Axle;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ForgeChannel {
    private static final String VERSION = "11";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Axle.ID, "movement"), () -> VERSION, VERSION::equals, VERSION::equals);

    static void register() {
        CHANNEL.messageBuilder(SlideIntentPayload.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((p, b) -> {
                    b.writeVarInt(p.sequence());
                    b.writeVarInt(p.phase());
                    b.writeBoolean(p.compact());
                    b.writeBoolean(p.mantleBoost());
                    b.writeByte(p.exitPose());
                })
                .decoder(b -> new SlideIntentPayload(b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readByte()))
                .consumerMainThread((p, ctx) -> SlideNetwork.serverIntent(p, ctx.get().getSender()))
                .add();
        CHANNEL.messageBuilder(SlideStatePayload.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((p, b) -> {
                    b.writeVarInt(p.entityId());
                    b.writeVarInt(p.revision());
                    b.writeVarInt(p.acknowledgedInput());
                    b.writeVarInt(p.phase());
                    b.writeBoolean(p.compact());
                    b.writeByte(p.exitPose());
                })
                .decoder(b -> new SlideStatePayload(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readByte()))
                .consumerMainThread((p, ctx) -> Client.receive(p))
                .add();
    }
    private static final class Client {
        static void receive(SlideStatePayload p) {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            if (player != null) SlideNetwork.clientState(p, player);
        }
    }
    public static void sendToServer(SlideIntentPayload p) { CHANNEL.sendToServer(p); }
    public static void sendToPlayer(ServerPlayer player, SlideStatePayload p) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), p);
    }
    public static void sendToPlayersTrackingEntity(ServerPlayer player, SlideStatePayload p) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> player), p);
    }
    public static void sendToPlayersTrackingEntityAndSelf(ServerPlayer player, SlideStatePayload p) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), p);
    }
}
