package org.sosly.dragontale.entity.ai.control;

import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Somewhere a behavior wants the dragon to fly, and how she should get there.
 *
 * @param destination the requested point in the world
 * @param arrival whether to stop at the destination or fly through it
 * @param speed cruising speed in blocks per second
 * @param tolerance distance in blocks used for steering and for settling onto a precise position. It does
 *     not decide whether she has reached a behavior's goal, which depends on her arrival box
 * @param clearance how much distance to keep from terrain
 */
public record FlightGoal(Vec3 destination, Arrival arrival, double speed, double tolerance, Clearance clearance) {
    public enum Arrival { FLY_TO, FLY_THROUGH }

    public enum Clearance { NORMAL, LOW, COMMAND, CHARGE }

    public FlightGoal {
        if (!(speed > 0) || !Double.isFinite(speed) || !(tolerance > 0)) {
            throw new IllegalArgumentException("Flight speed and arrival tolerance must be positive");
        }
    }

    boolean touches(AABB box) {
        return box.distanceToSqr(destination) == 0;
    }

    boolean reached(AABB from, AABB to, Vec3 velocity) {
        if (arrival == Arrival.FLY_TO) {
            return velocity.lengthSqr() == 0 && touches(to);
        }
        if (touches(from) || touches(to)) {
            return true;
        }
        // She can pass the destination between two ticks. For each axis, find the part of the tick when the
        // moving box covers the destination. She touched it if those parts share at least one instant.
        double enter = 0;
        double exit = 1;
        for (Axis axis : Axis.values()) {
            double travel = to.min(axis) - from.min(axis);
            double point = destination.get(axis);
            if (travel == 0) {
                if (point < from.min(axis) || point > from.max(axis)) {
                    return false;
                }
                continue;
            }
            double a = (point - from.min(axis)) / travel;
            double b = (point - from.max(axis)) / travel;
            enter = Math.max(enter, Math.min(a, b));
            exit = Math.min(exit, Math.max(a, b));
            if (enter > exit) {
                return false;
            }
        }
        return true;
    }

    boolean contains(Vec3 position) {
        return position.distanceToSqr(destination) <= tolerance * tolerance;
    }
}
