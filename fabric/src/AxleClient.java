package dev.unikon.axle.client;
import dev.unikon.axle.network.*;
import net.fabricmc.fabric.api.client.command.v2.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
public final class AxleClient implements ClientModInitializer {
    private static boolean openSettings;
    public static void send(SlideIntentPayload packet){
        if(ClientPlayNetworking.canSend(SlideIntentPayload.TYPE))ClientPlayNetworking.send(packet);
    }
    @Override public void onInitializeClient(){
        TraversalAnimationIntent.register();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,registry)->
            dispatcher.register(ClientCommandManager.literal("axle").executes(ctx->{
                openSettings=true;
                return 1;
            })));
        ClientPlayNetworking.registerGlobalReceiver(SlideStatePayload.TYPE,(packet,ctx)->SlideNetwork.clientState(packet,ctx.player()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->SlideClientEvents.leaveWorld());
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(openSettings){
                openSettings=false;
                if(mc.player!=null)mc.setScreen(new SlideConfigScreen(null));
            }
            if(mc.level==null || mc.player==null || mc.isPaused())return;
            for(var p:mc.level.players())FirstPersonTraversal.tick(p);
            SlideClientEvents.postTick(mc.player);
        });
    }
}
