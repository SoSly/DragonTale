package org.sosly.dragontale.entity.ai.behavior;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.sosly.dragontale.entity.BaseDragon;

public abstract class DragonBehavior<T> extends Behavior<BaseDragon> {
    private T commandInput;

    protected DragonBehavior(Map<MemoryModuleType<?>, MemoryStatus> conditions, int duration) {
        super(conditions, duration);
    }

    @SuppressWarnings("deprecation")
    public final void startCommanded(BaseDragon dragon, T input) {
        Objects.requireNonNull(input);
        ServerLevel level = (ServerLevel) dragon.level();
        long time = level.getGameTime();
        for (var running : dragon.getBrain().getRunningBehaviors()) {
            if (conflicts(running)) {
                running.doStop(level, dragon, time);
            }
        }
        commandInput = input;
        try {
            tryStart(level, dragon, time);
        } finally {
            commandInput = null;
        }
    }

    @Override
    protected final boolean hasRequiredMemories(BaseDragon dragon) {
        return commandInput != null || super.hasRequiredMemories(dragon);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected final boolean checkExtraStartConditions(ServerLevel level, BaseDragon dragon) {
        if (commandInput != null) {
            return true;
        }
        return canStart(level, dragon) && dragon.getBrain().getRunningBehaviors().stream().noneMatch(this::conflicts);
    }

    protected boolean canStart(ServerLevel level, BaseDragon dragon) {
        return true;
    }

    private boolean conflicts(BehaviorControl<? super BaseDragon> other) {
        return this == other || conflictsWith(other) || other instanceof DragonBehavior<?> behavior && behavior.conflictsWith(this);
    }

    protected boolean conflictsWith(BehaviorControl<? super BaseDragon> other) {
        return false;
    }

    @Override
    protected final void start(ServerLevel level, BaseDragon dragon, long gameTime) {
        start(level, dragon, gameTime, Optional.ofNullable(commandInput));
    }

    protected abstract void start(ServerLevel level, BaseDragon dragon, long gameTime, Optional<T> input);
}
