package org.sosly.dragontale.entity.ai.control;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;

/** Short, visible corrections the dragon can fly while the route search continues. */
public record LocalAvoidance(FlightPath path, Vec3 start, Vec3 target, Arrival arrival) {
    private static final int CORRECTION_STEP = 8;
    private static final int MAX_CORRECTION = 48;

    public boolean onApproach() {
        return arrival == Arrival.FLY_TO && start.distanceTo(target) <= Math.max(MAX_CORRECTION, path.evasionRange());
    }

    public Vec3 correction(BlockPos obstruction) {
        Vec3 forward = target.subtract(start).normalize();
        Vec3 side = new Vec3(-forward.z, 0, forward.x).normalize();
        if (side.lengthSqr() == 0) {
            side = new Vec3(1, 0, 0);
        }
        Vec3 up = side.cross(forward);
        Vec3[] directions = {up, up.scale(-1), side, side.scale(-1)};
        double along = Math.max(CORRECTION_STEP, obstruction.getCenter().subtract(start).dot(forward));
        Vec3 center = start.add(forward.scale(along));
        int step = onApproach() ? 1 : CORRECTION_STEP;
        for (int offset = step; offset <= MAX_CORRECTION; offset += step) {
            for (Vec3 direction : directions) {
                Vec3 candidate = center.add(direction.scale(offset));
                if (canPass(candidate)) {
                    return candidate;
                }
            }
        }
        // A steep face may require gaining height before flying across it.
        if (along > 2 * CORRECTION_STEP) {
            Vec3 approach = start.add(forward.scale(along / 2));
            for (int offset = step; offset <= MAX_CORRECTION; offset += step) {
                Vec3 climb = approach.add(up.scale(offset));
                if (canPass(climb)) {
                    return climb;
                }
            }
        }
        return null;
    }

    private boolean canPass(Vec3 candidate) {
        if (!approaching(candidate) || !path.loaded(candidate) || !path.clear(start, candidate)) {
            return false;
        }
        Vec3 remaining = target.subtract(candidate);
        double leg = Math.min(remaining.length(), 2 * CORRECTION_STEP);
        Vec3 exit = candidate.add(remaining.normalize().scale(leg));
        return exit.distanceToSqr(target) < start.distanceToSqr(target) && path.loaded(exit) && path.clear(candidate, exit);
    }

    boolean approaching(Vec3 point) {
        if (arrival != Arrival.FLY_TO) {
            return true;
        }
        Vec3 approach = target.subtract(start);
        Vec3 remaining = target.subtract(point);
        // A steep dive can overshoot horizontally while still shedding altitude.
        if (approach.x * remaining.x + approach.z * remaining.z < 0 || approach.dot(remaining) < 0) {
            return false;
        }
        // On final approach, distance must decrease along the entire leg, not just after turning back.
        return !onApproach() || point.subtract(start).dot(remaining) >= 0;
    }
}
