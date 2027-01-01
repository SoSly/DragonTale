package org.sosly.dragontale.entity.ai.control;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonPart;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;

/** The parent box bounds broad queries. Only a posed part can obstruct a flight. */
public final class FlightPath {
    private static final double SEGMENT = 12;
    private static final double CONTACT_EPSILON = 1.0E-5;
    private static final double MIN_LOOK_AHEAD = 48;
    private static final double LOOK_AHEAD_TICKS = 64;
    private enum Hit { ANY, NEAREST }
    private final BaseDragon dragon;
    private final List<AABB> volumes;
    private final AABB broadBounds;

    public FlightPath(BaseDragon dragon) {
        this.dragon = dragon;
        volumes = new ArrayList<>(dragon.getParts().length);
        AABB broad = dragon.getBoundingBox().move(dragon.position().scale(-1));
        for (DragonPart part : dragon.getParts()) {
            AABB bounds = part.relativeBounds();
            volumes.add(bounds);
            broad = broad.minmax(bounds);
        }
        broadBounds = broad;
    }

    /** Resolve each axis for all parts before sliding along the next, in vanilla movement order. */
    public Vec3 collide(Vec3 movement) {
        if (movement.lengthSqr() == 0) {
            return movement;
        }
        AABB sweep = broadBounds.move(dragon.position()).expandTowards(movement);
        var entities = dragon.level().getEntityCollisions(dragon, sweep);
        boolean zFirst = Math.abs(movement.x) < Math.abs(movement.z);
        Vec3 allowed = clipAxis(Axis.Y, movement, Vec3.ZERO, entities);
        allowed = clipAxis(zFirst ? Axis.Z : Axis.X, movement, allowed, entities);
        return clipAxis(zFirst ? Axis.X : Axis.Z, movement, allowed, entities);
    }

    private Vec3 clipAxis(Axis axis, Vec3 movement, Vec3 allowed, List<VoxelShape> entities) {
        double distance = movement.get(axis);
        Vec3 origin = dragon.position().add(allowed);
        for (AABB volume : volumes) {
            if (distance == 0) {
                break;
            }
            Vec3 step = Vec3.ZERO.with(axis, distance);
            distance = Entity.collideBoundingBox(dragon, step, volume.move(origin), dragon.level(), entities).get(axis);
        }
        return allowed.with(axis, distance);
    }

    boolean loaded(Vec3 point) {
        AABB bounds = broadBounds.move(point);
        var level = dragon.level();
        if (bounds.minY < level.getMinBuildHeight() || bounds.maxY > level.getMaxBuildHeight()) {
            return false;
        }
        for (int x = SectionPos.blockToSectionCoord(bounds.minX); x <= SectionPos.blockToSectionCoord(bounds.maxX); x++) {
            for (int z = SectionPos.blockToSectionCoord(bounds.minZ); z <= SectionPos.blockToSectionCoord(bounds.maxZ); z++) {
                if (!level.getChunkSource().hasChunk(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Positions of the dragon's origin that would overlap one of the blocks at this destination. */
    Optional<AABB> exclusion(Vec3 point) {
        for (AABB volume : volumes) {
            AABB box = volume.move(point).deflate(1.0E-6);
            for (var shape : dragon.level().getBlockCollisions(dragon, box)) {
                for (AABB block : shape.toAabbs()) {
                    if (box.intersects(block)) {
                        return Optional.of(new AABB(block.minX - volume.maxX, block.minY - volume.maxY, block.minZ - volume.maxZ,
                            block.maxX - volume.minX, block.maxY - volume.minY, block.maxZ - volume.minZ));
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** Refine the closest reachable grid point to the actual contact faces. */
    Vec3 approach(Vec3 point, Vec3 target, double step) {
        for (Axis axis : Axis.values()) {
            double distance = Mth.clamp(target.get(axis) - point.get(axis), -step, step);
            for (AABB volume : volumes) {
                AABB box = volume.move(point);
                AABB sweep = box.expandTowards(Vec3.ZERO.with(axis, distance));
                distance = Shapes.collide(axis, box, dragon.level().getBlockCollisions(dragon, sweep), distance);
            }
            point = point.add(Vec3.ZERO.with(axis, distance));
        }
        return point;
    }

    public Vec3 lookAhead(Vec3 target) {
        double speed = dragon.getDeltaMovement().length();
        double horizon = Mth.clamp(speed * LOOK_AHEAD_TICKS, MIN_LOOK_AHEAD, FlightClearance.MAX_LOOK_AHEAD);
        Vec3 offset = target.subtract(dragon.position());
        if (offset.lengthSqr() <= horizon * horizon) {
            return target;
        }
        return dragon.position().add(offset.normalize().scale(horizon));
    }

    /** Collision prediction follows momentum, independently of the route toward the destination. */
    public Optional<BlockPos> evasionThreat() {
        Vec3 braking = FlightStep.brakingPath(dragon.getDeltaMovement());
        FlightGoal goal = dragon.flight().goal();
        if (goal == null || goal.arrival() != Arrival.FLY_TO) {
            return collisionAhead(braking.scale(2));
        }
        // Ignore terrain beyond a planned hover unless momentum will carry her into it.
        double distance = dragon.position().distanceTo(goal.destination());
        double range = Mth.clamp(distance, braking.length(), 2 * braking.length());
        return collisionAhead(braking.normalize().scale(range));
    }

    boolean mustBrake() {
        return collisionAhead(FlightStep.brakingPath(dragon.getDeltaMovement())).isPresent();
    }

    private Optional<BlockPos> collisionAhead(Vec3 travel) {
        if (travel.lengthSqr() == 0) {
            return Optional.empty();
        }
        Vec3 from = dragon.position();
        return obstruction(from, from.add(travel).add(travel.normalize().scale(CONTACT_EPSILON)));
    }

    public Optional<BlockPos> obstruction(Vec3 from, Vec3 to) {
        return sweep(from, to, Hit.NEAREST);
    }

    boolean clear(Vec3 from, Vec3 to) {
        return sweep(from, to, Hit.ANY).isEmpty();
    }

    private Optional<BlockPos> sweep(Vec3 from, Vec3 to, Hit mode) {
        int count = Math.max(1, (int) Math.ceil(from.distanceTo(to) / SEGMENT));
        Vec3 step = to.subtract(from).scale(1.0 / count);
        for (int i = 0; i < count; i++) {
            Vec3 origin = from.add(step.scale(i));
            if (mode == Hit.NEAREST && i * SEGMENT >= FlightClearance.MAX_LOOK_AHEAD && !loaded(origin)) {
                break;
            }
            BlockPos block = firstHit(origin, step, mode);
            if (block != null) {
                return Optional.of(block);
            }
        }
        return Optional.empty();
    }

    private BlockPos firstHit(Vec3 from, Vec3 step, Hit mode) {
        double nearest = Double.POSITIVE_INFINITY;
        BlockPos result = null;
        for (AABB volume : volumes) {
            AABB box = volume.move(from).deflate(1.0E-6);
            Vec3 center = box.getCenter();
            Vec3 end = center.add(step);
            for (var shape : dragon.level().getBlockCollisions(dragon, box.expandTowards(step))) {
                for (AABB block : shape.toAabbs()) {
                    // Clip the center against expanded shapes to exclude the corners of a diagonal sweep.
                    AABB obstacle = block.inflate(box.getXsize() / 2, box.getYsize() / 2, box.getZsize() / 2);
                    var hit = obstacle.clip(center, end);
                    if (hit.isPresent() && center.distanceToSqr(hit.get()) < nearest) {
                        nearest = center.distanceToSqr(hit.get());
                        result = BlockPos.containing(block.getCenter());
                        if (mode == Hit.ANY) {
                            return result;
                        }
                    }
                }
            }
        }
        return result;
    }

    /** The node is already clear. Check just the slab each volume enters on this cardinal edge. */
    boolean clearAxis(Vec3 from, Vec3 travel) {
        for (AABB volume : volumes) {
            AABB entering = volume.move(from).expandTowards(travel).contract(-Math.signum(travel.x) * volume.getXsize(),
                -Math.signum(travel.y) * volume.getYsize(), -Math.signum(travel.z) * volume.getZsize()).deflate(1.0E-6);
            if (dragon.level().getBlockCollisions(dragon, entering).iterator().hasNext()) {
                return false;
            }
        }
        return true;
    }
}
