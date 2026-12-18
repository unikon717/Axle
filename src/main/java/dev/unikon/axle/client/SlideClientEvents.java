package dev.unikon.axle.client;

import dev.unikon.axle.Axle;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.network.SlideNetwork;
import net.minecraft.client.Minecraft;
import dev.unikon.axle.movement.MovementSounds;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = Axle.ID, value = Dist.CLIENT)
public final class SlideClientEvents {
    private static int contactTicks;
    private static int soundSlideEntry;

    private SlideClientEvents() {}

    @SubscribeEvent
    public static void input(MovementInputUpdateEvent event) {
        var input = event.getInput();
        var player = event.getEntity();
        SlideController.state(player).holdingPillarInput = input.jumping
                && Minecraft.getInstance().options.keyUse.isDown()
                && player.getXRot() >= 60.0F
                && (player.getMainHandItem().getItem() instanceof BlockItem
                    || player.getOffhandItem().getItem() instanceof BlockItem);
        SlideController.axes(player,input.leftImpulse,input.forwardImpulse);
        SlideController.input(player, input.shiftKeyDown, MovementWheel.jump(input.jumping),
                input.up, input.down, input.left, input.right);
        // This precedes the vanilla movement packet, so the server shrinks the hitbox first.
        SlideNetwork.publishClientState(event.getEntity(), false);
    }

    // Read the post-modifier baseline, including Enhanced Vision's sprint
    // adjustment when it is enabled, and vanilla's when it is disabled.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void sprintFov(ComputeFovModifierEvent event) {
        var player = event.getPlayer();
        if (!player.isLocalPlayer()) return;
        var state = SlideController.state(player);
        float base = event.getNewFovModifier();
        float weight=Minecraft.getInstance().options.getCameraType().isFirstPerson()
                ? FirstPersonEffects.weight(player,1) : 1;
        if (weight==1 && player.isSprinting() && !state.slideFovActive) {
            state.lastSprintFov = base;
        }
        float sprint = Float.isNaN(state.lastSprintFov) ? base : state.lastSprintFov;
        // Entering a slide must never drop the sprint baseline for one frame.
        double sprintHold = SlideFovTransition.sprintWeight(player);
        event.setNewFovModifier((float) (base + (sprint - base) * sprintHold*weight));
    }

    /** Only the visible first-person camera is tilted. The player's look
     * direction, mouse input and world collision remain unchanged. */
    @SubscribeEvent
    public static void cameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (event.getCamera().isDetached()) return;
        if (event.getCamera().getEntity() instanceof Player player && player.isLocalPlayer()) {
            SlideCameraEffects.apply(event, player);
        }
    }

    @SubscribeEvent
    public static void postTick(PlayerTickEvent.Post event) {
        if (event.getEntity().isLocalPlayer()) {
            Player player = event.getEntity();
            SlideNetwork.publishClientState(player, true);
            SlideFovTransition.tick(player);
            int entry = SlideController.state(player).slideFovEntry;
            if (!player.onGround() || !SlideController.state(player).sliding()) {
                contactTicks = 0;
                return;
            }
            if (entry != soundSlideEntry) contactTicks = 0;
            soundSlideEntry = entry;
            if (contactTicks < 16) {
                ++contactTicks;
                if (contactTicks == 1 || contactTicks == 6)
                    Minecraft.getInstance().getSoundManager().play(new SlideFrictionSound(player,entry,contactTicks == 6));
                if (contactTicks == 1 || contactTicks == 7 || contactTicks == 16)
                    MovementSounds.slide(player,contactTicks);
            }
        }
    }

    @SubscribeEvent
    public static void leaveWorld(ClientPlayerNetworkEvent.LoggingOut event) {
        contactTicks = 0;
        SlideFovTransition.clear();
        SlideCameraEffects.clear();
        FirstPersonTraversal.clear();
    }
}
