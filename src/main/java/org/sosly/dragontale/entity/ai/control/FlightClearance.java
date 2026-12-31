package org.sosly.dragontale.entity.ai.control;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonPart;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Clearance;

/** Preferred course limits, separate from the solid blocks that physically stop movement. */
record FlightClearance(double floor, double ceiling, Vec3 sideways) {
    private static final double PREFERRED = 8;
    private static final double LOOK_AHEAD_TICKS = 32;
    static final double MAX_LOOK_AHEAD = 96;
    private static final double PROBE = 0.01;
    private static final double PULL_UP_ROOM = 6;
    private static final double APPROACH = 32;

    static FlightClearance sample(BaseDragon dragon, FlightGoal goal) {
        AABB body = dragon.getBoundingBox();
        Vec3 forward = FlightStep.forward(dragon.getYRot());
        double distance = goal == null ? Double.POSITIVE_INFINITY : goal.destination().subtract(dragon.position()).horizontalDistance();
        double horizon = Mth.clamp(dragon.getDeltaMovement().horizontalDistance() * LOOK_AHEAD_TICKS, PREFERRED, MAX_LOOK_AHEAD);
        double ahead = Math.min(distance, horizon);
        AABB envelope = envelope(dragon, body);
        Vec3 sideways = sidePressure(dragon, envelope, forward);
        FlightClearance space = passage(dragon, envelope, forward, ahead, sideways);
        if (goal == null) {
            return space;
        }
        if (goal.clearance() == Clearance.LOW) {
            return new FlightClearance(Double.NEGATIVE_INFINITY, space.ceiling, sideways);
        }
        if (goal.clearance() == Clearance.COMMAND && distance <= Math.max(APPROACH, ahead + PREFERRED)) {
            double target = goal.destination().y;
            return new FlightClearance(Math.min(space.floor, target), Math.max(space.ceiling, target), sideways);
        }
        return space;
    }

    private static FlightClearance passage(BaseDragon dragon, AABB envelope, Vec3 forward, double ahead, Vec3 sideways) {
        double bottom = dragon.getY() - envelope.minY;
        double top = envelope.maxY - dragon.getY();
        double floor = Double.NEGATIVE_INFINITY;
        double ceiling = Double.POSITIVE_INFINITY;
        // Probe from inside the passage so a roof cannot hide the floor below it.
        double middle = dragon.getBoundingBox().getCenter().y;
        AABB slice = new AABB(envelope.minX, middle - PROBE, envelope.minZ, envelope.maxX, middle + PROBE, envelope.maxZ);
        int samples = Mth.ceil(ahead / (envelope.getXsize() * 0.75));
        for (int i = 0; i <= samples; i++) {
            AABB at = slice.move(forward.scale(ahead * i / Math.max(1, samples)));
            double below = gap(dragon, at, Direction.DOWN, slice.minY - envelope.minY + PREFERRED + PULL_UP_ROOM);
            double above = gap(dragon, at, Direction.UP, envelope.maxY - slice.maxY + PREFERRED + PULL_UP_ROOM);
            floor = Math.max(floor, slice.minY - below + bottom);
            ceiling = Math.min(ceiling, slice.maxY + above - top);
        }
        if (floor > ceiling) {
            return new FlightClearance(dragon.getY(), dragon.getY(), sideways);
        }
        double margin = Math.min((ceiling - floor) / 2, PREFERRED);
        return new FlightClearance(floor + margin, ceiling - margin, sideways);
    }

    private static AABB envelope(BaseDragon dragon, AABB body) {
        AABB bounds = body;
        for (DragonPart part : dragon.getParts()) {
            if (nearby(dragon, part)) {
                bounds = bounds.minmax(part.getBoundingBox());
            }
        }
        return bounds;
    }

    private static boolean nearby(BaseDragon dragon, DragonPart part) {
        // Before the first pose or immediately after a teleport, parts can still be at their old positions.
        return part.position().distanceToSqr(dragon.position()) < Mth.square(dragon.getBbWidth());
    }

    private static Vec3 sidePressure(BaseDragon dragon, AABB box, Vec3 forward) {
        double west = gap(dragon, box, Direction.WEST, PREFERRED);
        double east = gap(dragon, box, Direction.EAST, PREFERRED);
        double north = gap(dragon, box, Direction.NORTH, PREFERRED);
        double south = gap(dragon, box, Direction.SOUTH, PREFERRED);
        Vec3 pressure = new Vec3(push(west, east), 0, push(north, south));
        return pressure.subtract(forward.scale(pressure.dot(forward)));
    }

    private static double push(double negative, double positive) {
        if (negative < PREFERRED && positive < PREFERRED) {
            return (positive - negative) / 2;
        }
        return Math.min(positive, PREFERRED) - Math.min(negative, PREFERRED);
    }

    private static double gap(BaseDragon dragon, AABB box, Direction direction, double range) {
        Vec3 offset = Vec3.atLowerCornerOf(direction.getNormal()).scale(range);
        AABB strip = box.expandTowards(offset).contract(-direction.getStepX() * box.getXsize(),
            -direction.getStepY() * box.getYsize(), -direction.getStepZ() * box.getZsize());
        var shapes = dragon.level().getBlockCollisions(dragon, strip);
        double gap = Math.abs(Shapes.collide(direction.getAxis(), box, shapes, offset.get(direction.getAxis())));
        return gap < range ? gap : Double.POSITIVE_INFINITY;
    }

    static boolean obstructed(BaseDragon dragon, Vec3 travel) {
        AABB body = dragon.getBoundingBox();
        if (obstructed(dragon, body, travel)) {
            return true;
        }
        for (DragonPart part : dragon.getParts()) {
            AABB bounds = part.getBoundingBox();
            if (!nearby(dragon, part) || body.intersect(bounds).equals(bounds)) {
                continue;
            }
            if (obstructed(dragon, bounds, travel)) {
                return true;
            }
        }
        return false;
    }

    private static boolean obstructed(BaseDragon dragon, AABB bounds, Vec3 travel) {
        // Sweep the center against expanded shapes, not the empty corners of a diagonal sweep's bounding box.
        AABB box = bounds.deflate(1.0E-6);
        Vec3 center = box.getCenter();
        Vec3 end = center.add(travel);
        for (var shape : dragon.level().getBlockCollisions(dragon, box.expandTowards(travel))) {
            for (AABB block : shape.toAabbs()) {
                AABB obstacle = block.inflate(box.getXsize() / 2, box.getYsize() / 2, box.getZsize() / 2);
                if (obstacle.clip(center, end).isPresent()) {
                    return true;
                }
            }
        }
        return false;
    }
}
