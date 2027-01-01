package org.sosly.dragontale.entity.ai.control;

import java.util.ArrayList;
import java.util.Comparator;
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

public final class FlightPath {
    private static final double SEGMENT = 12;
    private static final double CONTACT_EPSILON = 1.0E-5;
    private static final double MIN_LOOK_AHEAD = 48;
    private static final double LOOK_AHEAD_TICKS = 64;
    static final double MIN_SENSED_STOP = 4;
    private static final float TURN_SAMPLE = 10;
    private static final int ROOM_SAMPLES = 16;
    private static final int ESCAPE_STEP = 2;
    private static final int MAX_ESCAPE = 24;
    private static final double TURN_MARGIN = 1;
    private static final List<Vec3> DIRECTIONS = BlockPos.betweenClosedStream(-1, -1, -1, 1, 1, 1)
        .filter(offset -> !offset.equals(BlockPos.ZERO)).map(offset -> Vec3.atLowerCornerOf(offset).normalize()).toList();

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

    private FlightPath(BaseDragon dragon, List<AABB> volumes) {
        this.dragon = dragon;
        this.volumes = volumes;
        broadBounds = volumes.stream().reduce(AABB::minmax).orElseThrow();
    }

    private FlightPath turned(float degrees, double margin) {
        var rotated = new ArrayList<AABB>(volumes.size());
        for (AABB volume : volumes) {
            Vec3 center = volume.getCenter();
            rotated.add(volume.move(center.yRot(-degrees * Mth.DEG_TO_RAD).subtract(center)).inflate(margin));
        }
        return new FlightPath(dragon, rotated);
    }

    Optional<BlockPos> overlap(Vec3 point) {
        for (AABB volume : volumes) {
            AABB box = volume.move(point).deflate(1.0E-6);
            for (var shape : dragon.level().getBlockCollisions(dragon, box)) {
                for (AABB block : shape.toAabbs()) {
                    if (box.intersects(block)) {
                        return Optional.of(BlockPos.containing(block.getCenter()));
                    }
                }
            }
        }
        return Optional.empty();
    }

    Optional<BlockPos> turnThreat(float turn) {
        int samples = Mth.ceil(Math.abs(turn) / TURN_SAMPLE);
        for (int i = 1; i <= samples; i++) {
            var hit = turned(turn * i / samples, 0).overlap(dragon.position());
            if (hit.isPresent()) {
                return hit;
            }
        }
        return Optional.empty();
    }

    public boolean hasRoomToTurn() {
        return roomy(dragon.position(), facings());
    }

    private List<FlightPath> facings() {
        var facings = new ArrayList<FlightPath>(ROOM_SAMPLES);
        for (int i = 0; i < ROOM_SAMPLES; i++) {
            facings.add(turned(360F * i / ROOM_SAMPLES, TURN_MARGIN));
        }
        return facings;
    }

    private static boolean roomy(Vec3 point, List<FlightPath> facings) {
        return facings.stream().allMatch(facing -> facing.overlap(point).isEmpty());
    }

    public Vec3 wayOut() {
        Vec3 back = FlightStep.forward(dragon.getYRot()).scale(-1);
        var directions = new ArrayList<Vec3>();
        directions.add(back);
        DIRECTIONS.stream().sorted(Comparator.comparingDouble(direction -> -direction.dot(back))).forEach(directions::add);
        var facings = facings();
        Vec3 untouched = null;
        for (int distance = ESCAPE_STEP; distance <= MAX_ESCAPE; distance += ESCAPE_STEP) {
            for (Vec3 direction : directions) {
                Vec3 offset = direction.scale(distance);
                Vec3 spot = dragon.position().add(offset);
                if (!loaded(spot) || overlap(spot).isPresent() || collide(offset).distanceToSqr(offset) > CONTACT_EPSILON) {
                    continue;
                }
                if (roomy(spot, facings)) {
                    return spot;
                }
                untouched = untouched == null ? spot : untouched;
            }
        }
        return overlap(dragon.position()).isPresent() ? untouched : null;
    }

    /**
     * Limits a movement so that none of the dragon's posed parts enters terrain or another solid entity.
     *
     * <p>Each axis is resolved for every part before moving on to the next, so the whole dragon slides along
     * a surface together. As in vanilla movement, vertical comes first, then the larger horizontal axis.
     *
     * @param movement the requested movement this tick
     * @return the part of the movement she can make
     */
    public Vec3 collide(Vec3 movement) {
        if (movement.lengthSqr() == 0) {
            return movement;
        }
        AABB sweep = broadBounds.move(dragon.position()).expandTowards(movement);
        var entities = dragon.level().getEntityCollisions(dragon, sweep);
        boolean zFirst = Math.abs(movement.x) < Math.abs(movement.z);
        // Minecraft only stops a box from entering a block, not from moving deeper into one it already overlaps.
        // An animation can dip a part into the ground, so without this she could sink through it.
        Vec3 supported = movement.y < 0 && restingInTerrain() ? movement.with(Axis.Y, 0) : movement;
        Vec3 allowed = clipAxis(Axis.Y, supported, Vec3.ZERO, entities);
        allowed = clipAxis(zFirst ? Axis.Z : Axis.X, movement, allowed, entities);
        return clipAxis(zFirst ? Axis.X : Axis.Z, movement, allowed, entities);
    }

    private boolean restingInTerrain() {
        for (AABB volume : volumes) {
            AABB box = volume.move(dragon.position()).deflate(1.0E-6);
            AABB lower = box.setMaxY(box.getCenter().y);
            if (dragon.level().getBlockCollisions(dragon, lower).iterator().hasNext()) {
                return true;
            }
        }
        return false;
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

    /**
     * Finds a block that would overlap the dragon if she were at a point.
     *
     * @param point the position to test
     * @return every origin position where the same part of her would overlap that block, as a box, or empty if
     *     she fits at the point
     */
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

    private Vec3 sensedStop() {
        Vec3 velocity = dragon.getDeltaMovement();
        Vec3 braking = FlightStep.brakingPath(velocity);
        if (braking.length() >= MIN_SENSED_STOP) {
            return braking;
        }
        Vec3 heading = velocity.lengthSqr() == 0 ? FlightStep.forward(dragon.getYRot()) : velocity.normalize();
        return heading.scale(MIN_SENSED_STOP);
    }

    public Optional<BlockPos> evasionThreat() {
        Vec3 braking = sensedStop();
        FlightGoal goal = dragon.flight().goal();
        if (goal == null || goal.arrival() != Arrival.FLY_TO) {
            return collisionAhead(braking.scale(2));
        }
        double distance = dragon.position().distanceTo(goal.destination());
        double range = Mth.clamp(distance, braking.length(), 2 * braking.length());
        return collisionAhead(braking.normalize().scale(range));
    }

    double evasionRange() {
        return 2 * FlightStep.brakingPath(dragon.getDeltaMovement()).length();
    }

    public boolean canBrakeInto(FlightGoal goal) {
        Vec3 stop = FlightStep.stoppingDisplacement(dragon.getDeltaMovement());
        return goal.touches(dragon.flight().arrivalBox().move(stop)) && clear(dragon.position(), dragon.position().add(stop));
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
                    // Growing the block by half the part's size lets the part be treated as a single moving point.
                    // Testing one box around the whole movement would also hit blocks beside a diagonal path.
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

    /**
     * Checks a movement along one axis from a position where the dragon is already known to fit.
     *
     * <p>Only the space each part newly enters is checked, because the route search calls this constantly.
     *
     * @param from a position where she fits
     * @param travel a movement along exactly one axis
     * @return whether she can make the whole movement
     */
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
