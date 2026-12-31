package org.sosly.dragontale.command;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.commands.Commands;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.network.DragonStatusPayload;

public final class DragonStatusMonitor {
    private static final Map<ServerGamePacketListenerImpl, DragonStatusMonitor> MONITORS = new HashMap<>();
    private final BaseDragon dragon;
    private DragonStatusPayload lastSent;

    private DragonStatusMonitor(BaseDragon dragon) {
        this.dragon = dragon;
    }

    static void watch(ServerPlayer player, BaseDragon dragon) {
        MONITORS.put(player.connection, new DragonStatusMonitor(dragon));
    }

    static void dismiss(ServerPlayer player) {
        MONITORS.remove(player.connection);
        player.connection.send(new ClientboundCustomPayloadPacket(DragonStatusPayload.CLOSED));
    }

    public static void clear() {
        MONITORS.clear();
    }

    public static void tick() {
        MONITORS.entrySet().removeIf(entry -> !entry.getValue().update(entry.getKey()));
    }

    static void refresh(BaseDragon dragon) {
        MONITORS.entrySet().removeIf(entry -> entry.getValue().dragon == dragon && !entry.getValue().update(entry.getKey()));
    }

    private boolean update(ServerGamePacketListenerImpl connection) {
        if (!connection.isAcceptingMessages()) {
            return false;
        }
        if (!dragon.isAlive() || !connection.player.hasPermissions(Commands.LEVEL_GAMEMASTERS)) {
            connection.send(new ClientboundCustomPayloadPacket(DragonStatusPayload.CLOSED));
            return false;
        }

        DragonStatusPayload status = DragonStatus.capture(dragon);
        if (!status.equals(lastSent)) {
            connection.send(new ClientboundCustomPayloadPacket(status));
            lastSent = status;
        }
        return true;
    }
}
