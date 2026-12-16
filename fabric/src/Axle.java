package dev.unikon.axle;
import dev.unikon.axle.movement.ServerSlideEvents;
import dev.unikon.axle.network.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
public final class Axle implements ModInitializer {
    public static final String ID="axle";
    @Override public void onInitialize(){
        PayloadTypeRegistry.serverboundPlay().register(SlideIntentPayload.TYPE,SlideIntentPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SlideStatePayload.TYPE,SlideStatePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SlideIntentPayload.TYPE,(packet,ctx)->SlideNetwork.serverIntent(packet,ctx.player()));
        net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD
                .register((player,from,to)->ServerSlideEvents.changedDimension(player));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var p:server.getPlayerList().getPlayers()) ServerSlideEvents.postTick(p);
        });
        EntityTrackingEvents.START_TRACKING.register((target,observer)->{
            if(target instanceof Player p)sendToPlayer(observer,SlideNetwork.snapshot(p));
        });
    }
    public static void sendToPlayer(ServerPlayer p,SlideStatePayload data){
        if(ServerPlayNetworking.canSend(p,SlideStatePayload.TYPE)) ServerPlayNetworking.send(p,data);
    }
    public static void sendToPlayersTrackingEntity(ServerPlayer p,SlideStatePayload data){
        for(var observer:PlayerLookup.tracking(p))sendToPlayer(observer,data);
    }
    public static void sendToPlayersTrackingEntityAndSelf(ServerPlayer p,SlideStatePayload data){
        sendToPlayer(p,data);
        sendToPlayersTrackingEntity(p,data);
    }
}
