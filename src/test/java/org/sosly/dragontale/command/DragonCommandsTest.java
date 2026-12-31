package org.sosly.dragontale.command;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DragonCommandsTest {
    @ParameterizedTest
    @ValueSource(strings = {"freeze", "unfreeze"})
    void onlyOperatorsCanSelectMultipleTargets(String action) {
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(dispatcher);
        var operator = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 2,
            "operator", Component.literal("operator"), null, null);
        String command = "dragontale " + action + " @e";
        assertTrue(dispatcher.parse(command, operator.withPermission(1)).getReader().canRead());
        assertFalse(dispatcher.parse(command, operator).getReader().canRead());
    }
}
