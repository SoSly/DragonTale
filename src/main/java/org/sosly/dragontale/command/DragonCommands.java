package org.sosly.dragontale.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import org.sosly.dragontale.DragonTale;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.behavior.AvoidObstacles;
import org.sosly.dragontale.entity.ai.behavior.Fly;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;
import org.sosly.dragontale.entity.animation.DragonStance;

public final class DragonCommands {
    private static final SimpleCommandExceptionType NOT_DRAGON = new SimpleCommandExceptionType(
        Component.translatable("commands.dragontale.status.not_dragon"));

    private DragonCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var brain = new BrainCommands();
        for (DragonStance stance : DragonStance.values()) {
            brain.pose(stance.commandName(), stance);
        }
        brain.sensor("obstacles", Obstacles.TYPE);
        brain.memory.register("obstruction", Obstacles.OBSTRUCTION, BlockPosArgument.blockPos(), BlockPosArgument::getBlockPos);
        brain.memory.register("detour", Obstacles.DETOUR, Vec3Argument.vec3(), Vec3Argument::getVec3);
        brain.behaviors.then(Commands.literal("avoid_obstacles")
            .executes(BehaviorCommand.start(AvoidObstacles.class, BehaviorCommand::requireFlightPath)));
        flight(brain, "fly_to", Arrival.FLY_TO);
        flight(brain, "fly_through", Arrival.FLY_THROUGH);
        register(dispatcher, brain);
    }

    private static void flight(BrainCommands brain, String name, Arrival arrival) {
        brain.behaviors.then(Commands.literal(name)
            .then(Commands.argument("pos", Vec3Argument.vec3())
                .executes(BehaviorCommand.start(Fly.class, (context, dragon) ->
                    Fly.command(Vec3Argument.getVec3(context, "pos"), arrival, dragon.cruisingSpeed())))
                .then(Commands.argument("speed", DoubleArgumentType.doubleArg(Double.MIN_VALUE))
                    .executes(BehaviorCommand.start(Fly.class, (context, dragon) ->
                        Fly.command(Vec3Argument.getVec3(context, "pos"), arrival, DoubleArgumentType.getDouble(context, "speed")))))));
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, BrainCommands brain) {
        dispatcher.register(Commands.literal(DragonTale.MOD_ID)
            .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .then(brain.memory.build())
            .then(Commands.literal("sense").then(brain.sensors))
            .then(Commands.literal("do").then(brain.behaviors))
            .then(Commands.literal("pose").then(brain.poses))
            .then(Commands.literal("status")
                .executes(context -> {
                    DragonStatusMonitor.dismiss(context.getSource().getPlayerOrException());
                    return 1;
                })
                .then(Commands.argument("target", EntityArgument.entity()).executes(DragonCommands::status)))
            .then(Commands.literal("freeze")
                .then(Commands.argument("targets", EntityArgument.entities())
                    .executes(context -> apply(context, BaseDragon::freeze, "commands.dragontale.freeze"))))
            .then(Commands.literal("unfreeze")
                .then(Commands.argument("targets", EntityArgument.entities())
                    .executes(context -> apply(context, BaseDragon::unfreeze, "commands.dragontale.unfreeze")))));
    }

    private static int status(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        if (!(EntityArgument.getEntity(context, "target") instanceof BaseDragon dragon)) {
            throw NOT_DRAGON.create();
        }
        DragonStatusMonitor.watch(player, dragon);
        return 1;
    }

    private static int apply(CommandContext<CommandSourceStack> context, Predicate<BaseDragon> action, String message)
            throws CommandSyntaxException {
        int affected = 0;
        for (var entity : EntityArgument.getOptionalEntities(context, "targets")) {
            if (entity instanceof BaseDragon dragon && action.test(dragon)) {
                affected++;
            }
        }
        int count = affected;
        context.getSource().sendSuccess(() -> Component.translatable(message, count), true);
        return count;
    }
}
