package org.sosly.dragontale.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Dynamic;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.sosly.dragontale.entity.BaseDragon;

class DragonStatusTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void onlyPopulatedMemoriesAppearWithTheirCurrentValues() {
        var provider = Brain.<BaseDragon>provider(List.of(MemoryModuleType.WALK_TARGET, MemoryModuleType.LAST_SLEPT), List.of());
        var data = new CompoundTag();
        data.put("memories", new CompoundTag());
        var brain = provider.makeBrain(new Dynamic<>(NbtOps.INSTANCE, data));
        assertTrue(DragonStatus.memories(brain).isEmpty());
        brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(new BlockPos(1, 2, 3), 1, 0));
        brain.setMemory(MemoryModuleType.LAST_SLEPT, 25L);
        assertEquals(List.of("minecraft:last_slept: 25", "minecraft:walk_target: 1, 2, 3"), DragonStatus.memories(brain));
        brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        brain.setMemory(MemoryModuleType.LAST_SLEPT, 42L);
        assertEquals(List.of("minecraft:last_slept: 42"), DragonStatus.memories(brain));
    }

    @Test
    void showsDistanceToDestinationOnlyWhileNavigating() {
        Path path = new Path(List.of(new Node(1, 0, 0)), new BlockPos(3, 4, 0), false);
        Vec3 position = BlockPos.ZERO.getCenter();
        assertEquals(Component.translatable("hud.dragontale.status.navigation", "3, 4, 0", "5.0"), DragonStatus.navigation(path, position));
        path.advance();
        assertEquals(DragonStatus.navigation(null, position), DragonStatus.navigation(path, position));
    }
}
