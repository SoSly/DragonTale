package org.sosly.dragontale.entity.ai.sensing;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.DragonTale;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightPath;

public final class Obstacles extends DragonSensor {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(DragonTale.MOD_ID, "obstacles");
    public static final ResourceLocation OBSTRUCTION_ID = ResourceLocation.fromNamespaceAndPath(DragonTale.MOD_ID, "obstruction");
    public static final ResourceLocation DETOUR_ID = ResourceLocation.fromNamespaceAndPath(DragonTale.MOD_ID, "detour");
    public static final SensorType<Obstacles> TYPE = new SensorType<>(Obstacles::new);
    public static final MemoryModuleType<BlockPos> OBSTRUCTION = new MemoryModuleType<>(Optional.empty());
    public static final MemoryModuleType<Vec3> DETOUR = new MemoryModuleType<>(Optional.empty());

    public Obstacles() {
        super(1);
    }

    @Override
    public Set<MemoryModuleType<?>> requires() {
        return Set.of(OBSTRUCTION, DETOUR);
    }

    @Override
    public List<BlockPos> scan(ServerLevel level, BaseDragon dragon) {
        return detect(dragon);
    }

    public static List<BlockPos> detect(BaseDragon dragon) {
        Vec3 target = dragon.flight().pathTarget();
        if (target != null && dragon.flight().isBackwinging()) {
            return dragon.getBrain().getMemory(OBSTRUCTION).stream().toList();
        }
        Optional<BlockPos> hit = target == null ? Optional.empty() : dragon.flight().stuckOn();
        if (target != null && hit.isEmpty()) {
            FlightPath path = new FlightPath(dragon);
            hit = path.evasionThreat();
            if (hit.isEmpty()) {
                // A retreat can take the original wall outside the local sensor's horizon.
                Vec3 end = dragon.flight().planner().hasRoute() ? target : path.lookAhead(target);
                hit = path.obstruction(dragon.position(), end);
            }
        }
        dragon.getBrain().setMemory(OBSTRUCTION, hit);
        if (hit.isEmpty()) {
            dragon.getBrain().eraseMemory(DETOUR);
        }
        return hit.stream().toList();
    }
}
