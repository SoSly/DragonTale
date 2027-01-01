package org.sosly.dragontale.entity.ai.control;

import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Speed is in blocks per second. Tolerance tunes steering and precise fallback approaches, not hitbox contact. */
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
        // The point must be inside all three moving slabs at the same instant, including grazing contact.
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
