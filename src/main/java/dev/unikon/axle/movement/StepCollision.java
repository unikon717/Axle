package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics;
import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

import static dev.unikon.axle.movement.SlideController.*;

/** Low ledge recovery and ground snapping use the same physical collision result. */
final class StepCollision {
    private StepCollision() {}

    /** Recover only the blocked direction once, when this jump actually clears a low ledge. */
    static SlidePhysics.Step jumpStepMotion(Player player, double takeoffY, Vec2 direction,
                                                    double wishSpeed, SlidePhysics.Step motion, double rise) {
        double raisedY = player.getY() + rise;
        if (wishSpeed <= 0.0 || direction.equals(Vec2.ZERO) || raisedY - takeoffY < 0.6
                || motion.velocity().dot(direction) >= 0.75) return motion;

        double recoveredSpeed = Math.min(wishSpeed, 2.0);
        Vec2 impulse = direction.scale(recoveredSpeed - Math.max(0.0, motion.velocity().dot(direction)));
        Vec2 displacement = motion.displacement().plus(impulse.scale(DT));
        AABB feet = player.getBoundingBox();
        Vec3 advance = new Vec3(displacement.x(), 0, displacement.z());
        AABB raised = feet.move(0, rise, 0);
        if (player.level().getBlockCollisions(player, raised.expandTowards(advance)).iterator().hasNext()) {
            return motion;
        }
        AABB ahead = raised.move(advance);
        double probe = -0.25;
        double drop = Shapes.collide(Direction.Axis.Y, ahead,
                player.level().getBlockCollisions(player, ahead.expandTowards(0, probe, 0)), probe);
        double stepHeight = raisedY + drop - takeoffY;
        if (drop == probe || stepHeight <= 0.6 || stepHeight > 1.06251 || player.getY() > raisedY + drop + 0.15) {
            return motion;
        }
        // Check the riser below the cleared top, so jumping above a platform doesn't add speed.
        AABB riser = new AABB(feet.minX, takeoffY + 0.6, feet.minZ, feet.maxX,
                raisedY + drop - 0.001, feet.maxZ);
        if (player.level().getBlockCollisions(player, riser).iterator().hasNext()
                || !player.level().getBlockCollisions(player, riser.move(advance)).iterator().hasNext()) return motion;
        return new SlidePhysics.Step(motion.velocity().plus(impulse), displacement);
    }

    /** Extends the original collision result, so ground snapping shares its one set of movement side effects. */
    public static Vec3 stickToGround(Player player, Vec3 requested, Vec3 resolved) {
        // This expensive collision probe is only needed for the slide's step
        // snapping. Ordinary walking uses vanilla collision resolution.
        if (!state(player).sliding() || !player.onGround() || requested.y > 0.0
                || resolved.y > 0.000001 || !eligible(player)) return resolved;
        double remainingDrop = Math.min(0.6, player.maxUpStep()) + Math.min(0.0, resolved.y);
        if (remainingDrop <= 0.0) return resolved;
        AABB movedBox = player.getBoundingBox().move(resolved);
        Vec3 probeMovement = new Vec3(0.0, -remainingDrop - 0.00001, 0.0);
        Vec3 probe = Entity.collideBoundingBox(player, probeMovement, movedBox, player.level(),
                player.level().getEntityCollisions(player, movedBox.expandTowards(probeMovement)));
        if (probe.y < -0.000001 && probe.y > probeMovement.y) return resolved.add(0.0, probe.y, 0.0);
        return resolved;
    }
}
