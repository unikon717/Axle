package dev.unikon.axle.client;

import dev.unikon.axle.Axle;
import dev.unikon.axle.movement.SlideController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;

/** One contact transient followed by a speed-dependent bed for sustained slides. */
final class SlideFrictionSound extends AbstractTickableSoundInstance {
    private static final SoundEvent SCUFF = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(Axle.ID, "slide_friction"));
    private static final SoundEvent GLIDE = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(Axle.ID, "slide_glide"));
    private final Player player;
    private final int entry;
    private int age, release, releaseTicks;
    private float releaseVolume, contactSpeed;

    SlideFrictionSound(Player player, int entry, boolean sustain) {
        super(sustain ? GLIDE : SCUFF, player.getSoundSource(), SoundInstance.createUnseededRandom());
        looping = sustain;
        this.player = player;
        this.entry = entry;
        updateContact();
    }

    private void updateContact() {
        x = player.getX();
        y = player.getY() + .35;
        z = player.getZ();
        float speed = (float)Math.clamp(player.getDeltaMovement().horizontalDistance()*2.1,0,1);
        contactSpeed = age == 0 ? speed : contactSpeed + .35F * (speed - contactSpeed);
        pitch = looping ? .79F + .23F*contactSpeed : .90F + .09F*contactSpeed;
        if (looping) {
            float u = Math.min(1, (age + 1) / 5F);
            volume = (.09F + .30F*contactSpeed) * u*u*(3-2*u);
        } else volume = .28F + .14F*contactSpeed;
    }

    @Override public void tick() {
        ++age;
        if (Minecraft.getInstance().player != player || !player.isAlive() || (!looping && age > 24)) {
            stop();
            return;
        }
        var state = SlideController.state(player);
        if (release>0 || !player.onGround() || !state.sliding() || state.slideFovEntry!=entry) {
            // Snapshot the last contact once. Do not multiply an already faded gain.
            if (release == 0) {
                releaseVolume = volume;
                // Keep the tail off the next airborne step and rapid re-entry.
                releaseTicks = !player.onGround() || state.slideFovEntry != entry ? 2 : 3;
            }
            float t = (float) ++release / releaseTicks;
            volume = releaseVolume * (1.0F - t*t*(3.0F - 2.0F*t));
            if (release >= releaseTicks) stop();
        } else updateContact();
    }
}
