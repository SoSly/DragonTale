package org.sosly.dragontale.entity.ai.control;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The requesting behavior owns this goal. Speed is in blocks per second, tolerance in blocks. */
public record FlightGoal(Vec3 destination, Arrival arrival, double speed, double tolerance, Clearance clearance) {
    public enum Arrival { FLY_TO, FLY_THROUGH }

    public enum Clearance { NORMAL, LOW, COMMAND, CHARGE }

    public FlightGoal {
        if (!(speed > 0) || !Double.isFinite(speed) || !(tolerance > 0)) {
            throw new IllegalArgumentException("Flight speed and arrival tolerance must be positive");
        }
    }

    boolean reached(Vec3 from, Vec3 to, Vec3 velocity) {
        if (arrival == Arrival.FLY_TO) {
            return velocity.lengthSqr() == 0 && contains(to);
        }
        Vec3 path = to.subtract(from);
        if (path.lengthSqr() == 0) {
            return contains(from);
        }
        double fraction = Mth.clamp(destination.subtract(from).dot(path) / path.lengthSqr(), 0, 1);
        return contains(from.lerp(to, fraction));
    }

    boolean contains(Vec3 position) {
        return position.distanceToSqr(destination) <= tolerance * tolerance;
    }
}
