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
        double towards = motion.velocity().dot(direction);
        if (towards < -1e-5 || towards >= recoveredSpeed) return motion;
        Vec2 impulse = direction.scale(recoveredSpeed - Math.max(0.0, towards));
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

    static final double MAX_SLIDE_DROP = 2.0;
    private static final double EPS = 1.0E-5;

    // Sample block support from a common height. Entities never count as stairs.
    private static double depth(Player player, AABB feet, double limit) {
        double dy = -limit - EPS;
        return -Shapes.collide(Direction.Axis.Y, feet,
                player.level().getBlockCollisions(player, feet.expandTowards(0, dy, 0)), dy);
    }

    // Do not count the grounded remainder of a 50 ms tick as airborne range.
    // Shorten only the contact step over a supported surface. Never snap to a
    // nominal height in mid-air, or change horizontal speed on touchdown.
    static SlidePhysics.Step finishMantleArc(Player player, SlidePhysics.Step step,
                                            double down, double gravity, double fall) {
        AABB feet = player.getBoundingBox();
        double gap = depth(player, feet, fall);
        if (gap <= EPS || gap >= fall) return step;
        double t = dev.unikon.axle.physics.ApexTraversalPhysics.landingTime(down,gravity,gap);
        if (!(t > 0 && t < DT)) return step;
        Vec2 travel = step.displacement().scale(t / DT);
        if (Math.abs(depth(player, feet.move(travel.x(),0,travel.z()),fall)-gap)>EPS) return step;
        return new SlidePhysics.Step(step.velocity(),travel);
    }

    // A lone block edge must keep normal edge slide and coyote behavior.
    // Require an uninterrupted tread followed by another one-block drop.
    private static boolean repeatedSteps(Player player, AABB atStep, double dx, double dz) {
        for (int i = 1; i <= 6; ++i) {
            double next = depth(player, atStep.move(dx*i, 0, dz*i), 2.0);
            if (Math.abs(next - 2.0) < EPS * .5) return true;
            if (Math.abs(next - 1.0) > EPS * .5) return false;
        }
        return false;
    }

    // Only on a missed shallow probe. Never split the actual entity move:
    // collision callbacks, damage and input still run once per game tick.
    private static double traceDescent(Player player, Vec3 motion, double step) {
        double distance = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        if (distance < 1.0E-5 || distance > 1.5 || step < .5) return 0;
        int count = (int)Math.ceil(distance / .45);
        AABB origin = player.getBoundingBox();
        double previous = 0;
        boolean fullStep = false;
        for (int i=1; i<=count; i++) {
            double f = (double)i/count;
            AABB sample = origin.move(motion.x*f, 0, motion.z*f);
            double current = depth(player, sample, Math.min(MAX_SLIDE_DROP, previous + 1.0));
            double descent = current - previous;
            if (descent < -EPS || current > MAX_SLIDE_DROP + EPS * .5) return 0;
            if (descent > step + EPS) {
                if (step < .59999 || Math.abs(descent - 1.0) > EPS * .5) return 0;
                if (!fullStep && !repeatedSteps(player, sample.move(0,-previous,0),
                        .5*motion.x/distance, .5*motion.z/distance)) return 0;
                fullStep = true;
            }
            previous = current;
        }
        return previous;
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
        if (probe.y > probeMovement.y) return probe.y < -0.000001 ? resolved.add(0.0, probe.y, 0.0) : resolved;
        if (Math.abs(resolved.y) > 1.0E-6 || requested.y >= 0 || player.getDeltaMovement().y > 0) return resolved;
        double drop = traceDescent(player, resolved, remainingDrop);
        if (drop > remainingDrop) {
            Vec3 down = new Vec3(0, -drop-EPS, 0);
            Vec3 safe = Entity.collideBoundingBox(player, down, movedBox, player.level(),
                    player.level().getEntityCollisions(player, movedBox.expandTowards(down)));
            if (Math.abs(safe.y + drop) < EPS * .5) return resolved.add(0, safe.y, 0);
        }
        return resolved;
    }
}
