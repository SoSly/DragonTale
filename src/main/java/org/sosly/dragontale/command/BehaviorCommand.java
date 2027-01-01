package org.sosly.dragontale.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.behavior.DragonBehavior;
import org.sosly.dragontale.mixin.BrainAccessor;

final class BehaviorCommand {
    private static final DynamicCommandExceptionType MISSING = new DynamicCommandExceptionType(name ->
        Component.translatable("commands.dragontale.do.missing", name));

    private static final SimpleCommandExceptionType STUNNED = new SimpleCommandExceptionType(
        Component.translatable("commands.dragontale.do.stunned"));

    private BehaviorCommand() {}

    static <T> Command<CommandSourceStack> start(Class<? extends DragonBehavior<T>> type, Input<T> input) {
        return BrainCommands.each((context, dragon) -> {
            if (dragon.flight().isStunned()) {
                throw STUNNED.create();
            }
            var brain = (BrainAccessor) dragon.getBrain();
            var behavior = brain.getDragonTaleBehaviors().values().stream()
                .flatMap(activities -> activities.values().stream())
                .flatMap(Collection::stream)
                .filter(type::isInstance).map(type::cast).findFirst()
                .orElseThrow(() -> BrainCommands.UNAVAILABLE.create(type.getSimpleName()));
            behavior.startCommanded(dragon, input.resolve(context, dragon));
            return Component.translatable("commands.dragontale.do.started", behavior.debugString());
        });
    }

    static Unit requireFlightPath(CommandContext<CommandSourceStack> context, BaseDragon dragon) throws CommandSyntaxException {
        if (dragon.flight().pathTarget() == null) {
            throw MISSING.create("flight path");
        }
        return Unit.INSTANCE;
    }

    static <T> T require(BaseDragon dragon, MemoryModuleType<T> memory, String name) throws CommandSyntaxException {
        if (!dragon.getBrain().hasMemoryValue(memory)) {
            throw MISSING.create(name);
        }
        return dragon.getBrain().getMemory(memory).orElseThrow();
    }

    @FunctionalInterface
    interface Input<T> {
        T resolve(CommandContext<CommandSourceStack> context, BaseDragon dragon) throws CommandSyntaxException;
    }
}
