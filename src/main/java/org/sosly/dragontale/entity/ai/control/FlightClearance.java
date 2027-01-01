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
        Vec3 forward = FlightStep.forward(dragon.getYRot());
        double distance = goal == null ? Double.POSITIVE_INFINITY : goal.destination().subtract(dragon.position()).horizontalDistance();
        double horizon = Mth.clamp(dragon.getDeltaMovement().horizontalDistance() * LOOK_AHEAD_TICKS, PREFERRED, MAX_LOOK_AHEAD);
        double ahead = Math.min(distance, horizon);
        Vec3 sideways = sidePressure(dragon, forward);
        double altitude = goal == null ? dragon.getY() : goal.destination().y;
        FlightClearance space = passage(dragon, forward, ahead, sideways, altitude);
        if (goal == null) {
            return space;
        }
        if (goal.clearance() == Clearance.LOW || goal.clearance() == Clearance.CHARGE) {
            return new FlightClearance(Double.NEGATIVE_INFINITY, space.ceiling, sideways);
        }
        if (goal.clearance() == Clearance.COMMAND && distance <= Math.max(APPROACH, ahead + PREFERRED)) {
            double target = goal.destination().y;
            return new FlightClearance(Math.min(space.floor, target), Math.max(space.ceiling, target), sideways);
        }
        return space;
    }

    private static FlightClearance passage(BaseDragon dragon, Vec3 forward, double ahead, Vec3 sideways, double altitude) {
        double floor = Double.NEGATIVE_INFINITY;
        double ceiling = Double.POSITIVE_INFINITY;
        for (DragonPart part : dragon.getParts()) {
            AABB box = part.relativeBounds().move(dragon.position());
            double middle = box.getCenter().y;
            AABB slice = new AABB(box.minX, middle - PROBE, box.minZ, box.maxX, middle + PROBE, box.maxZ);
            double halfHeight = box.getYsize() / 2 - PROBE;
            double range = halfHeight + PREFERRED + PULL_UP_ROOM;
            int samples = Mth.ceil(ahead / (box.getXsize() * 0.75));
            for (int i = 0; i <= samples; i++) {
                AABB at = slice.move(forward.scale(ahead * i / Math.max(1, samples)));
                floor = Math.max(floor, dragon.getY() + halfHeight - gap(dragon, at, Direction.DOWN, range));
                ceiling = Math.min(ceiling, dragon.getY() - halfHeight + gap(dragon, at, Direction.UP, range));
            }
        }
        if (floor > ceiling) {
            return new FlightClearance(dragon.getY(), dragon.getY(), sideways);
        }
        if (ceiling - floor < 2 * PREFERRED) {
            double reachable = Mth.clamp(altitude, floor, ceiling);
            return new FlightClearance(reachable, reachable, sideways);
        }
        return new FlightClearance(floor + PREFERRED, ceiling - PREFERRED, sideways);
    }

    private static Vec3 sidePressure(BaseDragon dragon, Vec3 forward) {
        double west = PREFERRED;
        double east = PREFERRED;
        double north = PREFERRED;
        double south = PREFERRED;
        for (DragonPart part : dragon.getParts()) {
            AABB box = part.relativeBounds().move(dragon.position());
            west = Math.min(west, gap(dragon, box, Direction.WEST, PREFERRED));
            east = Math.min(east, gap(dragon, box, Direction.EAST, PREFERRED));
            north = Math.min(north, gap(dragon, box, Direction.NORTH, PREFERRED));
            south = Math.min(south, gap(dragon, box, Direction.SOUTH, PREFERRED));
        }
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
        return !new FlightPath(dragon).clear(dragon.position(), dragon.position().add(travel));
    }
}
