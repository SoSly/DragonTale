package org.sosly.dragontale.entity.ai.control;

import java.util.Comparator;
import java.util.HashSet;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class FlightArrival {
    private static final int MAX_PROBES = 512;
    private static final int PROBES_PER_TICK = 16;
    private int probes;
    private final PriorityQueue<Vec3> candidates;
    private final Set<Vec3> seen = new HashSet<>();

    FlightArrival(Vec3 target) {
        candidates = new PriorityQueue<>(Comparator.comparingDouble(target::distanceToSqr));
        add(target);
    }

    boolean searching() {
        return probes < MAX_PROBES && !candidates.isEmpty();
    }

    Vec3 advance(FlightPath path) {
        for (int i = 0; i < PROBES_PER_TICK && searching(); i++) {
            probes++;
            Vec3 point = candidates.remove();
            if (!path.loaded(point)) {
                continue;
            }
            var collision = path.exclusion(point);
            if (collision.isEmpty()) {
                candidates.clear();
                return point;
            }
            expand(point, collision.get());
        }
        return null;
    }

    /**
     * Adds the nearest positions just outside an obstacle as candidates.
     *
     * <p>The box is the obstacle grown by the size of the dragon's hitbox, so she overlaps the obstacle
     * whenever her origin is inside it. The shortest way out always crosses one of its six faces.
     *
     * @param p a position inside the box
     * @param box every origin position that overlaps the obstacle
     */
    private void expand(Vec3 p, AABB box) {
        add(new Vec3(p.x, box.maxY, p.z));
        add(new Vec3(p.x, box.minY, p.z));
        add(new Vec3(box.minX, p.y, p.z));
        add(new Vec3(box.maxX, p.y, p.z));
        add(new Vec3(p.x, p.y, box.minZ));
        add(new Vec3(p.x, p.y, box.maxZ));
    }

    private void add(Vec3 point) {
        if (seen.add(point)) {
            candidates.add(point);
        }
    }
}
