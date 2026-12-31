package org.sosly.dragontale.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.network.DragonStatusPayload;

final class DragonStatus {
    private DragonStatus() {}

    static DragonStatusPayload capture(BaseDragon dragon) {
        List<Component> lines = new ArrayList<>();
        String header = dragon.isFrozen() ? "hud.dragontale.status.frozen" : "hud.dragontale.status.active";
        lines.add(Component.translatable(header, dragon.getName(), Integer.toString(dragon.getId())));
        lines.add(behaviors(dragon.getBrain()));
        lines.add(navigation(dragon.getNavigation().getPath(), dragon.position()));
        List<String> memories = memories(dragon.getBrain());
        lines.add(Component.translatable(memories.isEmpty() ? "hud.dragontale.status.no_memories" : "hud.dragontale.status.memories"));
        memories.forEach(memory -> lines.add(Component.literal("  " + memory)));
        return new DragonStatusPayload(lines);
    }

    @SuppressWarnings("deprecation")
    private static Component behaviors(Brain<BaseDragon> brain) {
        String running = brain.getRunningBehaviors().stream().map(BehaviorControl::debugString).collect(Collectors.joining(", "));
        if (running.isEmpty()) {
            return Component.translatable("hud.dragontale.status.no_behaviors");
        }
        return Component.translatable("hud.dragontale.status.behaviors", running);
    }

    static Component navigation(Path path, Vec3 position) {
        if (path == null || path.isDone()) {
            return Component.translatable("hud.dragontale.status.no_navigation");
        }
        BlockPos target = path.getTarget();
        double distance = position.distanceTo(target.getCenter());
        return Component.translatable("hud.dragontale.status.navigation", target.toShortString(), String.format(Locale.ROOT, "%.1f", distance));
    }

    @SuppressWarnings("deprecation")
    static List<String> memories(Brain<BaseDragon> brain) {
        List<String> memories = new ArrayList<>();
        brain.getMemories().forEach((type, memory) -> memory.ifPresent(value ->
            memories.add(type + ": " + describe(value.getValue()))));
        memories.sort(String::compareTo);
        return memories;
    }

    private static String describe(Object value) {
        return switch (value) {
            case Entity entity -> entity.getName().getString() + " #" + entity.getId();
            case WalkTarget target -> describe(target.getTarget());
            case EntityTracker tracker -> describe(tracker.getEntity());
            case PositionTracker tracker -> describe(tracker.currentBlockPosition());
            case BlockPos pos -> pos.toShortString();
            case Collection<?> values -> values.stream().map(DragonStatus::describe).collect(Collectors.joining(", ", "[", "]"));
            default -> value.toString();
        };
    }
}
