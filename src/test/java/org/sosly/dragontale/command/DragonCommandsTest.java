package org.sosly.dragontale.command;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DragonCommandsTest {
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private final CommandSourceStack operator = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 2,
        "operator", Component.literal("operator"), null, null);

    @BeforeEach
    void registerCommands() {
        EntitySelectorOptions.bootStrap();
        DragonCommands.register(dispatcher);
    }

    @Test
    void statusAcceptsOnlyAnOperatorAndAtMostOneTarget() {
        assertTrue(dispatcher.parse("dragontale status", operator.withPermission(1)).getReader().canRead());
        assertFalse(dispatcher.parse("dragontale status", operator).getReader().canRead());
        assertFalse(dispatcher.parse("dragontale status @e[limit=1]", operator).getReader().canRead());
        assertTrue(dispatcher.parse("dragontale status @e", operator).getReader().canRead());
    }

    @ParameterizedTest
    @ValueSource(strings = {"freeze", "unfreeze", "memory", "sense", "do", "pose"})
    void onlyOperatorsCanSelectMultipleTargets(String action) {
        String command = "dragontale " + action + " @e";
        assertTrue(dispatcher.parse(command, operator.withPermission(1)).getReader().canRead());
        assertFalse(dispatcher.parse(command, operator).getReader().canRead());
    }
}
