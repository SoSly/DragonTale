package org.sosly.dragontale.entity.ai.control;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.animation.DragonStance;

/** One server tick, with velocity in blocks per tick and yaw in the dragon model's convention (north at zero). */
record FlightStep(Vec3 velocity, float yaw, float bank, DragonStance stance) {
    private static final double ACCELERATION = 0.035;
    private static final double BRAKING = 8.0 / (20 * 20);
    static final double MIN_RADIUS = 8;
    private static final double CRUISE_RADIUS = 17;
    private static final double LATERAL_ACCELERATION = Mth.square(BaseDragon.DEFAULT_CRUISE_SPEED / 20) / CRUISE_RADIUS;
    private static final double BANK_RESPONSE = 0.075;
    private static final double FULL_BANK_TURN = 10;
    private static final double GLIDE_SINK = 0.07;
    private static final double STEERING_DISTANCE = 12;

    static FlightStep steer(Vec3 position, Vec3 velocity, float yaw, FlightGoal goal, FlightClearance space) {
        Vec3 offset = goal.destination().subtract(position);
        if (goal.arrival() == Arrival.FLY_TO && goal.contains(position)) {
            return brake(velocity, yaw);
        }

        double distance = offset.horizontalDistance();
        double influence = Mth.clamp((distance - goal.tolerance()) / STEERING_DISTANCE, 0, 1);
        Vec3 course = offset.add(space.sideways().scale(influence * distance / STEERING_DISTANCE));
        double desired = headingChange(yaw, course);
        double alignment = forward(yaw).dot(offset.multiply(1, 0, 1).normalize());
        double speed = approachSpeed(goal, offset, alignment);
        boolean braking = goal.arrival() == Arrival.FLY_TO && alignment >= 0 && speed < velocity.length() - 1.0E-6;
        Vec3 direction = offset.normalize().scale(speed);
        double vertical = verticalSpeed(direction.y, position.y, space, speed);
        double horizontal = Math.min(direction.horizontalDistance(), Math.sqrt(Math.max(0, speed * speed - vertical * vertical)));
        Vec3 next = accelerate(velocity, horizontal, vertical);
        return turn(next, yaw, desired, velocity, braking ? DragonStance.BACKWING : DragonStance.FLY);
    }

    private static double approachSpeed(FlightGoal goal, Vec3 offset, double alignment) {
        double speed = goal.speed() / 20;
        if (alignment < 0.99 && offset.horizontalDistance() > goal.tolerance()) {
            double radius = Math.max(MIN_RADIUS, offset.horizontalDistance() / 3);
            speed = Math.min(speed, Math.sqrt(radius * LATERAL_ACCELERATION));
        }
        if (goal.arrival() == Arrival.FLY_TO && alignment >= 0) {
            double remaining = Math.max(0, offset.length() - goal.tolerance() * 0.5);
            speed = Math.min(speed, Math.sqrt(2 * BRAKING * remaining));
        }
        return speed;
    }

    private static double verticalSpeed(double intended, double y, FlightClearance space, double speed) {
        double lower = approachLimit(space.floor() - y);
        double upper = approachLimit(space.ceiling() - y);
        return Mth.clamp(Mth.clamp(intended, lower, upper), -speed, speed);
    }

    private static double approachLimit(double distance) {
        return Math.copySign(Math.sqrt(2 * ACCELERATION * Math.abs(distance)), distance);
    }

    private static double headingChange(float yaw, Vec3 course) {
        double distance = course.horizontalDistance();
        if (distance < 1.0E-4) {
            return 0;
        }
        // Fly clear of a missed waypoint before turning back, or it can stay inside the turning circle forever.
        if (distance < 2 * MIN_RADIUS && forward(yaw).dot(course) < 0) {
            return 0;
        }
        return Mth.wrapDegrees(Math.toDegrees(Math.atan2(course.x, -course.z)) - yaw);
    }

    private static FlightStep turn(Vec3 next, float yaw, double desired, Vec3 velocity, DragonStance stance) {
        double speed = next.x;
        double radius = Math.max(MIN_RADIUS, speed * speed / LATERAL_ACCELERATION);
        double limit = Math.toDegrees(speed / radius);
        float heading = yaw + (float) Mth.clamp(desired, -limit, limit);
        Vec3 motion = forward(heading).scale(speed).add(0, next.y, 0);
        return new FlightStep(motion, heading, bank(desired, velocity.horizontalDistance()), stance);
    }

    private static float bank(double desired, double speed) {
        double limit = Math.min(FULL_BANK_TURN, Math.toDegrees(BANK_RESPONSE / Math.max(speed, 0.01)));
        double turn = Mth.clamp(desired, -limit, limit);
        return (float) (-0.6 * turn / FULL_BANK_TURN * Math.min(1, speed / 0.35));
    }

    static FlightStep glide(Vec3 velocity, float yaw, double cruise, double y, FlightClearance space, boolean climb) {
        double lift = verticalSpeed(climb ? 0.4 : -GLIDE_SINK, y, space, 0.4);
        Vec3 course = forward(yaw).scale(STEERING_DISTANCE).add(space.sideways());
        Vec3 next = accelerate(velocity, cruise / 20, lift);
        return turn(next, yaw, headingChange(yaw, course), velocity, lift >= 0 ? DragonStance.FLY : DragonStance.GLIDE);
    }

    static Vec3 brakingPath(Vec3 velocity) {
        return velocity.scale(velocity.length() / (2 * BRAKING));
    }

    /** Backwing into a tight finish without starting another forward turning circle. */
    static FlightStep settle(Vec3 position, Vec3 velocity, float yaw, FlightGoal approach) {
        Vec3 remaining = approach.destination().subtract(position);
        double distance = remaining.length();
        if (distance <= approach.tolerance()) {
            return brake(velocity, yaw);
        }
        double speed = Math.min(approach.speed() / 20, Math.sqrt(2 * BRAKING * distance + BRAKING * BRAKING) - BRAKING);
        Vec3 desired = remaining.scale(speed / distance);
        Vec3 change = desired.subtract(velocity);
        double rate = speed < velocity.length() ? BRAKING : ACCELERATION;
        Vec3 next = change.length() <= rate ? desired : velocity.add(change.normalize().scale(rate));
        return new FlightStep(next, yaw, 0, DragonStance.BACKWING);
    }

    static FlightStep brake(Vec3 velocity, float yaw) {
        double speed = velocity.length();
        Vec3 next = speed <= BRAKING + 1.0E-9 ? Vec3.ZERO : velocity.scale(1 - BRAKING / speed);
        return new FlightStep(next, yaw, 0, DragonStance.BACKWING);
    }

    private static Vec3 accelerate(Vec3 velocity, double horizontal, double vertical) {
        Vec3 current = new Vec3(velocity.horizontalDistance(), velocity.y, 0);
        Vec3 target = new Vec3(horizontal, vertical, 0);
        double rate = target.lengthSqr() < current.lengthSqr() - 1.0E-9 ? BRAKING : ACCELERATION;
        Vec3 change = target.subtract(current);
        if (change.length() <= rate) {
            return target;
        }
        return current.add(change.normalize().scale(rate));
    }

    static Vec3 forward(float yaw) {
        double angle = Math.toRadians(yaw);
        return new Vec3(Math.sin(angle), 0, -Math.cos(angle));
    }
}
