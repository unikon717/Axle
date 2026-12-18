package dev.unikon.axle.movement;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

/** Exists only between the falling catch and the attach decision, never across a move. */
final class WallScan {
    private static final double MIN_WALL_ABOVE_FEET = 0.25;
    private static final double GROUND_STEP_CLEARANCE = 1.125;
    private static final Vec2[] NORMALS = {
            new Vec2(1, 0), new Vec2(-1, 0), new Vec2(0, 1), new Vec2(0, -1)
    };

    private final Player player;
    private final SlideState s;
    private final Vec2 towardLook, incoming;
    private final AABB feetBox;
    private double floor = Double.NaN, bottom = Double.NaN;
    private int tested, blocked;

    WallScan(Player player, SlideState s) {
        this.player = player;
        this.s = s;
        towardLook = new Vec2(-Math.sin(Math.toRadians(player.getYRot())),
                Math.cos(Math.toRadians(player.getYRot())));
        Vec3 motion = player.getDeltaMovement();
        incoming = new Vec2(motion.x * 20.0, motion.z * 20.0);
        feetBox = player.getBoundingBox();
    }

    Vec2 find(boolean requireApproach, boolean fallingCatch) {
        Vec2 best = null;
        double score = 0.7;
        double distance = SlideConfig.WALL_ATTACH_RANGE;

        // Side input and a held jump must never bypass obstacle-height checks.
        double probeBottom = feetBox.minY + MIN_WALL_ABOVE_FEET;
        // During a jump or a shallow step off the ground, compare against the
        // launch surface as well. A full block next to a dirt path is 17/16 high.
        if (!fallingCatch && s.lastGroundTick >= 0 && feetBox.minY >= s.wallRiseOriginY - MIN_WALL_ABOVE_FEET) {
            probeBottom = Math.max(probeBottom, s.wallRiseOriginY + GROUND_STEP_CLEARANCE);
        }
        // When stepping down or falling toward a floor, measure the wall from
        // that floor too. The last grounded height may be stale or already too high.
        if (Double.isNaN(floor)) {
            double drop = Shapes.collide(Direction.Axis.Y, feetBox,
                    player.level().getBlockCollisions(player, feetBox.expandTowards(0,-GROUND_STEP_CLEARANCE,0)),
                    -GROUND_STEP_CLEARANCE);
            floor = drop > -GROUND_STEP_CLEARANCE ? feetBox.minY + drop + GROUND_STEP_CLEARANCE
                    : Double.NEGATIVE_INFINITY;
        }
        probeBottom = Math.max(probeBottom, floor);
        if (probeBottom >= feetBox.maxY) return null;
        AABB box = new AABB(feetBox.minX, probeBottom, feetBox.minZ,
                feetBox.maxX, feetBox.maxY, feetBox.maxZ);
        if (bottom != probeBottom) {
            tested = blocked = 0;
            bottom = probeBottom;
        }
        for (int i = 0; i < NORMALS.length; i++) {
            Vec2 normal = NORMALS[i];
            Vec2 towardWall = normal.scale(-1.0);
            double alignment = towardLook.dot(towardWall);
            if (alignment < score) continue; // Apex attach limit: ~45.57 degrees
            double approach = Math.max(s.wishDirection.dot(towardWall),
                    Math.max(incoming.dot(towardWall), s.previousAirVelocity.dot(towardWall)) * 0.2);
            // A delayed look only helps an explicit jump. Never auto-climb a glancing pass.
            if (s.lateralInput!=0 && normal.equals(s.wallImpact.face(player.tickCount)))
                approach = Math.max(approach,.15);
            if (requireApproach && approach < 0.12 && (s.jumpQueuedUntil < player.tickCount
                    || incoming.dot(normal) > .01 || !normal.equals(s.wallImpact.face(player.tickCount)))) continue;
            int bit = 1 << i;
            if ((tested & bit) == 0) {
                AABB probe = box.move(towardWall.x() * distance, 0, towardWall.z() * distance);
                if (player.level().getBlockCollisions(player, probe).iterator().hasNext()) blocked |= bit;
                tested |= bit;
            }
            if ((blocked & bit) != 0) {
                best = normal;
                score = alignment;
            }
        }
        return best;
    }
}
