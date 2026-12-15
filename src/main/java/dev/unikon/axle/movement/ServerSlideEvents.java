package dev.unikon.axle.movement;

import dev.unikon.axle.network.SlideNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ServerSlideEvents {
    private ServerSlideEvents() {}

    @SubscribeEvent
    public static void postTick(PlayerTickEvent.Post event) {
        // A client-side sample can race with prediction and also has no use
        // in the server's velocity checks. Track motion only on the logical server.
        if (!(event.getEntity() instanceof ServerPlayer server)) return;
        Player player = server;
        SlideState s = SlideController.state(player);
        // Capture BEFORE observePosition: a teleport can reset the slide and
        // compact box. Sampling the old phase afterward missed that transition.
        SlideState.Phase oldPhase = s.phase;
        boolean wasCompact = s.compact;
        SlideController.observePosition(player);
        if (player.isSprinting()) {
            s.lastSprintTick = player.tickCount;
        }
        if (player.onGround()) {
            s.lastGroundTick = player.tickCount;
            s.wallRiseOriginY = player.getY();
            s.climbTicksUsed = 0;
        } else {
            s.lastAirborneTick = player.tickCount;
            if (s.phase == SlideState.Phase.CLIMBING) s.climbTicksUsed++;
        }
        SlideNetwork.validateServerState(server);
        if (oldPhase != s.phase || wasCompact != s.compact) {
            s.serverRevision++;
            s.lastTrackingBroadcastTick = player.tickCount;
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(server, SlideNetwork.snapshot(server));
        } else if (s.active() && player.tickCount - s.lastTrackingBroadcastTick >= 20) {
            // StartTracking can race with the entity spawn on the client.
            // Resend an unchanged active state once a second to trackers;
            // the client suppresses duplicates by revision and ACK.
            s.lastTrackingBroadcastTick = player.tickCount;
            PacketDistributor.sendToPlayersTrackingEntity(server, SlideNetwork.snapshot(server));
        }
    }

    @SubscribeEvent
    public static void mantleBoostFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getDistance() <= 3.0F) return;
        SlideState s = SlideController.state(player);
        if (player.tickCount > s.mantleFallGraceUntil) return;
        s.mantleFallGraceUntil = -1;
        event.setDistance(event.getDistance() - 2.0F);
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof Player target) {
            PacketDistributor.sendToPlayer(observer, SlideNetwork.snapshot(target));
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Player player = event.getEntity();
        SlideController.reset(player);
        SlideState s = SlideController.state(player);
        s.hasPositionSample = false;
        if (player instanceof ServerPlayer server) {
            s.serverRevision++;
            s.lastTrackingBroadcastTick = player.tickCount;
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(server, SlideNetwork.snapshot(server));
        }
    }
}
