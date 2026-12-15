package dev.unikon.axle.movement;

import dev.unikon.axle.physics.ApexTraversalPhysics;
import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

/** Conservative lower bounds for three approach depths at one player position. */
final class LedgeProbe implements Shapes.DoubleLineConsumer {
    private static final double[] DEPTHS = {.55, .45, .35};
    private static final Vec3 LANDING_PROBE = new Vec3(0, -.12, 0);
    private static final double EPS = 1.e-5;
    private final AABB box;
    private final Vec2 inward;
    private final double[] blocked = new double[3];

    LedgeProbe(AABB box, Vec2 inward) {
        this.box = box;
        this.inward = inward;
    }

    @Override public void consume(double x, double y, double z, double endX, double endY, double endZ) {
        // Higher overhangs may leave a gap below. Do not reject such gaps.
        if (y >= box.maxY + .1 - EPS || endY <= box.minY + .1 + EPS
                || endX-x < EPS || endY-y < EPS || endZ-z < EPS) return;
        for (int i=0; i<DEPTHS.length; ++i) {
            double dx = inward.x()*DEPTHS[i], dz = inward.z()*DEPTHS[i];
            if (box.maxX+dx > x+EPS && box.minX+dx < endX-EPS
                    && box.maxZ+dz > z+EPS && box.minZ+dz < endZ-EPS)
                blocked[i] = Math.max(blocked[i], endY-box.minY-EPS);
        }
    }

    double minimum() { return Math.min(blocked[0], Math.min(blocked[1], blocked[2])); }

    /** Returns a verified climb destination, without mutating player state. */
    static Vec3 find(Player player, Vec2 normal, double reach) {
        Vec2 inward = normal.scale(-1);
        AABB box = player.getBoundingBox();
        // Only reject provably blocked heights. Retain the original 0.1 sequence,
        // depth order, entity clearance, world border and precise downward sweep.
        LedgeProbe limits = new LedgeProbe(box, inward);
        AABB sweep = box.expandTowards(inward.x()*DEPTHS[0], reach+.1, inward.z()*DEPTHS[0]);
        for (var shape : player.level().getBlockCollisions(player, sweep)) {
            shape.forAllBoxes(limits);
            if (limits.minimum() > reach + .1) return null;
        }
        double minimum = limits.minimum();
        for (double rise = 0.1; rise < reach + 0.1; rise += 0.1) {
            if (rise < minimum) continue;
            Vec3 lift = new Vec3(0, rise, 0);
            AABB raised = box.move(lift);
            if (!player.level().noCollision(player, raised)) continue;
            for (int i=0; i<DEPTHS.length; ++i) {
                if (rise < limits.blocked[i]) continue;
                double depth = DEPTHS[i];
                Vec3 ahead = new Vec3(inward.x() * depth, 0, inward.z() * depth);
                AABB atTop = raised.move(ahead);
                if (!player.level().noCollision(player, atTop)) continue;
                Vec3 drop = Entity.collideBoundingBox(player, LANDING_PROBE, atTop, player.level(), java.util.List.of());
                if (drop.y == LANDING_PROBE.y || !ApexTraversalPhysics.ledgeWithinReach(rise + drop.y, reach)) continue;
                return player.position().add(ahead).add(lift).add(drop);
            }
        }
        return null;
    }
}
