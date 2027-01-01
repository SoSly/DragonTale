package org.sosly.dragontale.entity.ai.control;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.animation.DragonStance;

/**
 * The dragon's movement for one server tick.
 *
 * @param velocity movement in blocks per tick
 * @param yaw heading in degrees. Zero is north, as in the dragon model, unlike vanilla where zero is south
 * @param bank roll in radians
 * @param stance the animation that matches the movement
 */
record FlightStep(Vec3 velocity, float yaw, float bank, DragonStance stance) {
    private static final double ACCELERATION = 0.035;
    private static final double BRAKING = 8.0 / (20 * 20);
    private static final double GRAVITY = 8.0 / (20 * 20);
    private static final double LEVEL_DRAG = 2.0 / (20 * 20);
    private static final double TERMINAL_SPEED = 64.0 / 20;
    private static final double CLIMB_SPEED = 8.0 / 20;
    static final double MIN_RADIUS = 8;
    private static final double CRUISE_RADIUS = 17;
    private static final double LATERAL_ACCELERATION = Mth.square(BaseDragon.DEFAULT_CRUISE_SPEED / 20) / CRUISE_RADIUS;
    private static final double BANK_RESPONSE = 0.075;
    private static final double FULL_BANK_TURN = 10;
    private static final double GLIDE_SINK = 0.07;
    private static final double STEERING_DISTANCE = 12;

    static FlightStep steer(Vec3 position, Vec3 velocity, float yaw, FlightGoal goal, FlightClearance space) {
        Vec3 offset = goal.destination().subtract(position);
        if (goal.arrival() == Arrival.FLY_TO && offset.y >= 0 && goal.contains(position)) {
            return brake(velocity, yaw);
        }

        double distance = offset.horizontalDistance();
        double influence = Mth.clamp((distance - goal.tolerance()) / STEERING_DISTANCE, 0, 1);
        Vec3 course = offset.add(space.sideways().scale(influence * distance / STEERING_DISTANCE));
        double desired = headingChange(yaw, course);
        double alignment = forward(yaw).dot(offset.multiply(1, 0, 1).normalize());
        double travel = travelSpeed(velocity, goal.speed() / 20);
        double speed = approachSpeed(goal, offset, alignment, travel);
        boolean braking = goal.arrival() == Arrival.FLY_TO && alignment >= 0 && speed < travel - 1.0E-6 && speed < velocity.length();
        Vec3 direction = offset.normalize().scale(speed);
        double vertical = verticalSpeed(direction.y, position.y, space, speed);
        double horizontal = Math.min(direction.horizontalDistance(), Math.sqrt(Math.max(0, speed * speed - vertical * vertical)));
        Vec3 next = accelerate(velocity, horizontal, vertical);
        return turn(next, yaw, desired, velocity, braking ? DragonStance.BACKWING : DragonStance.FLY);
    }

    private static double travelSpeed(Vec3 velocity, double cruise) {
        double speed = velocity.length();
        if (speed == 0) {
            return cruise;
        }
        double slope = velocity.y / speed;
        if (slope < 0) {
            double terminal = Mth.lerp(-slope, cruise, Math.max(cruise, TERMINAL_SPEED));
            double gained = Math.min(terminal, speed - slope * GRAVITY);
            return Math.max(cruise, Math.max(gained, speed - LEVEL_DRAG));
        }
        double sustained = Mth.lerp(slope, cruise, Math.min(cruise, CLIMB_SPEED));
        double loss = Mth.lerp(slope, LEVEL_DRAG, GRAVITY);
        return Math.max(sustained, speed - loss);
    }

    private static double approachSpeed(FlightGoal goal, Vec3 offset, double alignment, double speed) {
        if (alignment < 0.99 && offset.horizontalDistance() > goal.tolerance()) {
            double radius = Math.max(MIN_RADIUS, offset.horizontalDistance() / 3);
            speed = Math.min(speed, Math.sqrt(radius * LATERAL_ACCELERATION));
        }
        if (goal.arrival() == Arrival.FLY_TO && alignment >= 0) {
            double remaining = Math.max(0, offset.length() - brakingMargin(goal, offset));
            speed = Math.min(speed, Math.sqrt(2 * BRAKING * remaining));
        }
        return speed;
    }

    private static double brakingMargin(FlightGoal goal, Vec3 offset) {
        // Braking normally aims to stop slightly short of the goal. When the goal is just below her, use the
        // full distance so she descends to it instead of stopping above it.
        return offset.y < 0 && offset.length() <= goal.tolerance() ? 0 : goal.tolerance() / 2;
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
        // A waypoint close behind her can be inside her turning circle, so turning toward it would orbit it
        // forever. Keep flying straight until there is enough distance to turn back.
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
        double speed = travelSpeed(velocity, cruise / 20);
        double lift = verticalSpeed(climb ? CLIMB_SPEED : -GLIDE_SINK, y, space, CLIMB_SPEED);
        Vec3 course = forward(yaw).scale(STEERING_DISTANCE).add(space.sideways());
        Vec3 next = accelerate(velocity, Math.sqrt(Math.max(0, speed * speed - lift * lift)), lift);
        return turn(next, yaw, headingChange(yaw, course), velocity, lift >= 0 ? DragonStance.FLY : DragonStance.GLIDE);
    }

    static boolean needsArrivalBrake(Vec3 position, Vec3 velocity, FlightGoal goal) {
        Vec3 remaining = goal.destination().subtract(position);
        double along = remaining.dot(velocity.normalize());
        if (along <= 0 || along > brakingPath(velocity).length() + brakingMargin(goal, remaining)) {
            return false;
        }
        return remaining.lengthSqr() - along * along <= Mth.square(goal.tolerance());
    }

    static Vec3 brakingPath(Vec3 velocity) {
        return velocity.scale(velocity.length() / (2 * BRAKING));
    }

    static Vec3 stoppingDisplacement(Vec3 velocity) {
        double speed = velocity.length();
        if (speed <= BRAKING) {
            return Vec3.ZERO;
        }
        // Each tick of braking reduces her speed first and then moves her at the new speed. Add up those
        // shrinking movements exactly, because the continuous formula would overestimate the distance.
        double ticks = Math.ceil(speed / BRAKING) - 1;
        double distance = ticks * (speed - BRAKING * (ticks + 1) / 2);
        return velocity.scale(distance / speed);
    }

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

    /**
     * Moves the dragon's current speed and pitch toward the requested ones, within the limits of one tick.
     *
     * <p>Pitch turns gradually without losing speed, which lets her carry momentum out of a dive.
     *
     * @param velocity current velocity in the world, in blocks per tick
     * @param horizontal requested horizontal speed in blocks per tick
     * @param vertical requested vertical speed in blocks per tick, positive when climbing
     * @return speeds rather than a direction in the world: x is horizontal speed along her heading, y is vertical
     *     speed, and z is always zero
     */
    private static Vec3 accelerate(Vec3 velocity, double horizontal, double vertical) {
        double speed = velocity.length();
        double target = Math.hypot(horizontal, vertical);
        double next = Mth.clamp(target, Math.max(0, speed - BRAKING), speed + ACCELERATION);
        double pitch = Math.atan2(velocity.y, velocity.horizontalDistance());
        double desired = Math.atan2(vertical, horizontal);
        double limit = ACCELERATION / Math.max(speed, ACCELERATION);
        double angle = speed == 0 ? desired : pitch + Mth.clamp(desired - pitch, -limit, limit);
        return new Vec3(next * Math.cos(angle), next * Math.sin(angle), 0);
    }

    static Vec3 forward(float yaw) {
        double angle = Math.toRadians(yaw);
        return new Vec3(Math.sin(angle), 0, -Math.cos(angle));
    }
}
