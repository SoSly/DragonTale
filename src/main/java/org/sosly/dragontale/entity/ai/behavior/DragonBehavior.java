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
import org.sosly.dragontale.entity.DragonPose;

public abstract class DragonBehavior<T> extends Behavior<BaseDragon> {
    private T commandInput;

    protected DragonBehavior(Map<MemoryModuleType<?>, MemoryStatus> conditions, int duration) {
        super(conditions, duration);
    }

    public final void startCommanded(BaseDragon dragon, T input) {
        Objects.requireNonNull(input);
        ServerLevel level = (ServerLevel) dragon.level();
        dragon.stopConflictingBehaviors(this::conflicts);
        if (conflictsWithPose(dragon)) {
            dragon.clearCommandedPose();
        }
        commandInput = input;
        try {
            tryStart(level, dragon, level.getGameTime());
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
        return !conflictsWithPose(dragon) && canStart(level, dragon)
            && dragon.getBrain().getRunningBehaviors().stream().noneMatch(this::conflicts);
    }

    private boolean conflictsWithPose(BaseDragon dragon) {
        return dragon.commandedPose().filter(this::conflictsWith).isPresent();
    }

    public boolean conflictsWith(DragonPose pose) {
        return false;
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
