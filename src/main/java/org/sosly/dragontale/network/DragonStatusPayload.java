package org.sosly.dragontale.network;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.sosly.dragontale.DragonTale;

public record DragonStatusPayload(List<Component> lines) implements CustomPacketPayload {
    public static final Type<DragonStatusPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(DragonTale.MOD_ID, "status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DragonStatusPayload> CODEC = ComponentSerialization.STREAM_CODEC
        .apply(ByteBufCodecs.list()).map(DragonStatusPayload::new, DragonStatusPayload::lines);
    public static final DragonStatusPayload CLOSED = new DragonStatusPayload(List.of());

    @Override
    public Type<DragonStatusPayload> type() {
        return TYPE;
    }
}
