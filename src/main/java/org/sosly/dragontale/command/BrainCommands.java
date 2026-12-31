package org.sosly.dragontale.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.sensing.SensorType;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonPose;
import org.sosly.dragontale.entity.ai.sensing.DragonSensor;
import org.sosly.dragontale.mixin.BrainAccessor;

final class BrainCommands {
    static final DynamicCommandExceptionType UNAVAILABLE = new DynamicCommandExceptionType(name ->
        Component.translatable("commands.dragontale.unavailable", name));
    final MemoryCommands memory = new MemoryCommands();
    final RequiredArgumentBuilder<CommandSourceStack, EntitySelector> sensors = Commands.argument("targets", EntityArgument.entities());
    final RequiredArgumentBuilder<CommandSourceStack, EntitySelector> behaviors = Commands.argument("targets", EntityArgument.entities());
    final RequiredArgumentBuilder<CommandSourceStack, EntitySelector> poses = Commands.argument("targets", EntityArgument.entities());

    void pose(String name, DragonPose pose) {
        poses.then(Commands.literal(name).executes(each((context, dragon) -> {
            dragon.commandPose(pose);
            return Component.translatable("commands.dragontale.pose.applied", name);
        })));
    }

    void sensor(String name, SensorType<? extends DragonSensor> type) {
        sensors.then(Commands.literal(name).executes(each((context, dragon) -> {
            var brain = (BrainAccessor) dragon.getBrain();
            if (!(brain.getDragonTaleSensors().get(type) instanceof DragonSensor sensor)) {
                throw UNAVAILABLE.create(name);
            }
            var detections = sensor.scan((ServerLevel) dragon.level(), dragon);
            if (detections.isEmpty()) {
                return Component.translatable("commands.dragontale.sense.empty", name);
            }
            return Component.literal(name + ": " + DragonStatus.describe(detections));
        })));
    }

    static Command<CommandSourceStack> each(Action action) {
        return context -> {
            var targets = EntityArgument.getOptionalEntities(context, "targets");
            int count = 0;
            for (var target : targets) {
                if (!(target instanceof BaseDragon dragon)) {
                    continue;
                }
                try {
                    Component result = action.run(context, dragon);
                    context.getSource().sendSuccess(() -> feedback(dragon, result), false);
                    DragonStatusMonitor.refresh(dragon);
                    count++;
                } catch (CommandSyntaxException error) {
                    if (targets.size() == 1) {
                        throw error;
                    }
                    context.getSource().sendFailure(feedback(dragon, ComponentUtils.fromMessage(error.getRawMessage())));
                }
            }
            return count;
        };
    }

    private static Component feedback(BaseDragon dragon, Component message) {
        return Component.translatable("commands.dragontale.result", dragon.getName(), dragon.getId(), message);
    }

    @FunctionalInterface
    interface Action {
        Component run(CommandContext<CommandSourceStack> context, BaseDragon dragon) throws CommandSyntaxException;
    }
}
