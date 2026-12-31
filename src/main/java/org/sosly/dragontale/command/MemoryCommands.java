package org.sosly.dragontale.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import java.util.Collection;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.sosly.dragontale.entity.BaseDragon;

final class MemoryCommands {
    private static final DynamicCommandExceptionType INVALID = new DynamicCommandExceptionType(name ->
        Component.translatable("commands.dragontale.memory.invalid", name));
    private final LiteralArgumentBuilder<CommandSourceStack> get = Commands.literal("get");
    private final LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set");
    private final LiteralArgumentBuilder<CommandSourceStack> clear = Commands.literal("clear");

    LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("memory").then(Commands.argument("targets", EntityArgument.entities())
            .then(Commands.literal("list").executes(BrainCommands.each((context, dragon) -> list(dragon.getBrain()))))
            .then(get).then(set).then(clear));
    }

    <T> void register(String name, MemoryModuleType<T> type, ArgumentType<?> argument, Value<T> value) {
        get.then(Commands.literal(name).executes(onMemory(name, type, (context, brain) -> describe(brain, name, type))));
        clear.then(Commands.literal(name).executes(onMemory(name, type, (context, brain) -> {
            brain.eraseMemory(type);
            return Component.translatable("commands.dragontale.memory.cleared", name);
        })));
        set.then(Commands.literal(name).then(Commands.argument("value", argument)
            .executes(onMemory(name, type, (context, brain) -> {
                brain.setMemory(type, value.read(context, name));
                return describe(brain, name, type);
            }))
            .then(Commands.argument("duration", LongArgumentType.longArg(1, Long.MAX_VALUE - 1))
                .executes(onMemory(name, type, (context, brain) -> {
                    brain.setMemoryWithExpiry(type, value.read(context, name), LongArgumentType.getLong(context, "duration"));
                    return describe(brain, name, type);
                })))));
    }

    private static Command<CommandSourceStack> onMemory(String name, MemoryModuleType<?> type, Operation action) {
        return BrainCommands.each((context, dragon) -> {
            var brain = dragon.getBrain();
            if (!brain.checkMemory(type, MemoryStatus.REGISTERED)) {
                throw BrainCommands.UNAVAILABLE.create(name);
            }
            return action.run(context, brain);
        });
    }

    private static Component list(Brain<BaseDragon> brain) {
        var memories = DragonStatus.memories(brain);
        if (memories.isEmpty()) {
            return Component.translatable("hud.dragontale.status.no_memories");
        }
        return Component.literal(String.join("\n", memories));
    }

    private static Component describe(Brain<BaseDragon> brain, String name, MemoryModuleType<?> type) {
        var memory = brain.getMemory(type);
        if (memory.isEmpty()) {
            return Component.translatable("commands.dragontale.memory.empty", name);
        }
        String description = name + ": " + DragonStatus.describe(memory.get());
        long remaining = brain.getTimeUntilExpiry(type);
        if (remaining == Long.MAX_VALUE) {
            return Component.literal(description);
        }
        return Component.translatable("commands.dragontale.memory.timed", description, remaining);
    }

    @FunctionalInterface
    interface Value<T> {
        T parse(CommandContext<CommandSourceStack> context, String argument) throws CommandSyntaxException;

        default T read(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
            T value = parse(context, "value");
            if (value == null || value instanceof Collection<?> values && values.isEmpty()) {
                throw INVALID.create(name);
            }
            return value;
        }
    }

    @FunctionalInterface
    private interface Operation {
        Component run(CommandContext<CommandSourceStack> context, Brain<BaseDragon> brain) throws CommandSyntaxException;
    }
}
