package org.sosly.dragontale.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import org.sosly.dragontale.DragonTale;
import org.sosly.dragontale.entity.BaseDragon;

public final class DragonCommands {
    private DragonCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(DragonTale.MOD_ID)
            .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .then(Commands.literal("freeze")
                .then(Commands.argument("targets", EntityArgument.entities())
                    .executes(context -> apply(context, BaseDragon::freeze, "commands.dragontale.freeze"))))
            .then(Commands.literal("unfreeze")
                .then(Commands.argument("targets", EntityArgument.entities())
                    .executes(context -> apply(context, BaseDragon::unfreeze, "commands.dragontale.unfreeze")))));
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
