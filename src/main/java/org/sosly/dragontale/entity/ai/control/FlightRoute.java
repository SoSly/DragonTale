package org.sosly.dragontale.entity.ai.control;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Incremental 3D A* in the loaded terrain. A route contains bends, not a replacement flight goal. */
public final class FlightRoute {
    private static final int SUBCHUNK = 16;
    private static final int FINE_STEP = 4;
    private static final double FINE_RANGE = 32;
    private static final int MAX_NODES = 4096;
    /** Close to the target, a fine search is waiting if the coarse one finds nothing quickly. */
    private static final int MAX_NEARBY_NODES = 256;
    private static final int MAX_FINISH = 48;
    private static final int NODES_PER_TICK = 16;
    private static final Direction[] DIRECTIONS = Direction.values();
    private final Vec3 start;
    private final Vec3 target;
    private final FlightPath path;
    private final PriorityQueue<Node> frontier = new PriorityQueue<>(Comparator.comparingDouble(Node::score)
        .thenComparingDouble(Node::remaining));
    private final Map<BlockPos, Integer> costs = new HashMap<>();
    private final Deque<Vec3> waypoints = new ArrayDeque<>();
    private final boolean flyTo;
    private FlightArrival fit;
    private Vec3 nearest;
    private Node best;
    private Vec3 arrival;
    private int visited;
    private int step = SUBCHUNK;

    private record Node(BlockPos offset, int cost, double remaining, Node parent) {
        double score() {
            return cost + remaining;
        }
    }

    FlightRoute(FlightPath path, Vec3 start, Vec3 target, FlightGoal.Arrival mode) {
        this.path = path;
        this.start = start;
        this.target = target;
        flyTo = mode == FlightGoal.Arrival.FLY_TO;
        if (flyTo && start.distanceTo(target) <= FlightClearance.MAX_LOOK_AHEAD && path.loaded(target)) {
            fit = new FlightArrival(target);
        } else {
            plan(target);
        }
    }

    private void plan(Vec3 endpoint) {
        nearest = endpoint;
        if (nearest != null && !nearest.equals(target) && path.clear(start, nearest)) {
            arrival = nearest;
            return;
        }
        search(SUBCHUNK);
    }

    private void search(int size) {
        step = size;
        visited = 0;
        best = null;
        frontier.clear();
        costs.clear();
        frontier.add(new Node(BlockPos.ZERO, 0, distance(start), null));
        costs.put(BlockPos.ZERO, 0);
    }

    private boolean canRefine() {
        return step == SUBCHUNK && start.distanceTo(target) < FINE_RANGE;
    }

    public boolean searching() {
        return fit != null || !frontier.isEmpty() && visited < (canRefine() ? MAX_NEARBY_NODES : MAX_NODES);
    }

    public void advance() {
        if (fit != null) {
            Vec3 endpoint = fit.advance(path);
            if (fit.searching()) {
                return;
            }
            fit = null;
            plan(endpoint);
        }
        for (int i = 0; i < NODES_PER_TICK && searching(); i++) {
            Node node = frontier.remove();
            if (node.cost > costs.get(node.offset)) {
                continue;
            }
            visited++;
            Vec3 point = position(node.offset);
            if (best == null || point.distanceToSqr(target) < position(best.offset).distanceToSqr(target)) {
                best = node;
            }
            if (canFinish(point)) {
                finish(node);
                if (!nearest.equals(target)) {
                    arrival = nearest;
                }
                return;
            }
            for (Direction direction : DIRECTIONS) {
                visit(node, point, direction);
            }
        }
        if (best != null && !searching() && canRefine()) {
            search(FINE_STEP);
            return;
        }
        if (flyTo && best != null && !searching()) {
            finishClosestApproach();
        }
    }

    private boolean canFinish(Vec3 point) {
        return nearest != null && nearest.distanceTo(point) <= Math.min(MAX_FINISH, 3 * step) && path.loaded(nearest) && path.clear(point, nearest);
    }

    private void finishClosestApproach() {
        Vec3 closest = position(best.offset);
        boolean exhausted = frontier.isEmpty();
        finish(best);
        if (step == SUBCHUNK && closest.distanceTo(target) < FINE_RANGE) {
            // Fly there first. The next search starts close enough to use fine steps.
            return;
        }
        if ((exhausted || closest.equals(start)) && path.loaded(target)) {
            arrival = path.approach(closest, target, step);
        }
    }

    public boolean hasRoute() {
        return arrival != null || !waypoints.isEmpty();
    }

    List<Vec3> remainingWaypoints() {
        if (arrival == null) {
            return List.copyOf(waypoints);
        }
        var remaining = new ArrayDeque<>(waypoints);
        remaining.addLast(arrival);
        return List.copyOf(remaining);
    }

    public boolean finalApproach(Vec3 waypoint) {
        return waypoint.equals(arrival);
    }

    private void visit(Node node, Vec3 point, Direction direction) {
        BlockPos offset = node.offset.relative(direction, step);
        int cost = node.cost + step;
        if (cost >= costs.getOrDefault(offset, Integer.MAX_VALUE)) {
            return;
        }
        Vec3 next = position(offset);
        if (!path.loaded(next) || !path.clearAxis(point, next.subtract(point))) {
            return;
        }
        frontier.add(new Node(offset, cost, distance(next), node));
        costs.put(offset, cost);
    }

    private double distance(Vec3 point) {
        return Math.abs(point.x - target.x) + Math.abs(point.y - target.y) + Math.abs(point.z - target.z);
    }

    private Vec3 position(BlockPos offset) {
        return start.add(offset.getX(), offset.getY(), offset.getZ());
    }

    private void finish(Node node) {
        best = null;
        frontier.clear();
        costs.clear();
        BlockPos previous = null;
        for (Node cursor = node; cursor.parent != null; cursor = cursor.parent) {
            BlockPos direction = cursor.offset.subtract(cursor.parent.offset);
            if (!direction.equals(previous)) {
                waypoints.addFirst(position(cursor.offset));
            }
            previous = direction;
        }
    }

    private void dropPassed(Vec3 from, Vec3 velocity) {
        while (waypoints.size() > 1) {
            Vec3 first = waypoints.getFirst();
            Vec3 second = waypoints.stream().skip(1).findFirst().orElseThrow();
            boolean beyond = from.subtract(first).dot(second.subtract(first)) > 0;
            if (!beyond || first.subtract(from).dot(velocity) >= 0) {
                return;
            }
            waypoints.removeFirst();
        }
    }

    /** Skip intermediate grid points only when the whole dragon can fly the shortcut. */
    public Vec3 next(FlightPath current, Vec3 from, Vec3 velocity) {
        if (arrival != null && current.clear(from, arrival)) {
            return arrival;
        }
        dropPassed(from, velocity);
        // At tight corners the next leg may only become visible after crossing the bend.
        var points = waypoints.descendingIterator();
        while (points.hasNext()) {
            Vec3 point = points.next();
            if (!current.clear(from, point)) {
                continue;
            }
            while (!waypoints.getFirst().equals(point)) {
                waypoints.removeFirst();
            }
            // Sitting on a bend with the next leg out of reach is not progress.
            boolean waiting = velocity.lengthSqr() == 0 && point.distanceTo(from) <= FlightControl.CONTACT_TOLERANCE;
            if (waiting || waypoints.size() == 1 && point.distanceToSqr(from) < 1) {
                return null;
            }
            return point;
        }
        return null;
    }
}
