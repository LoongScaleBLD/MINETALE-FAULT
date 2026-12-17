package cn.jehorstudio.minetale.sync;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SendPayload(Type<SendPayload> type, byte[] data) implements CustomPacketPayload {
    public static Type<SendPayload> typeFor(String eventId) {
        ResourceLocation id = ResourceLocation.parse(eventId);
        return new Type<>(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "event/" + id.getPath()));
    }

    public static StreamCodec<FriendlyByteBuf, SendPayload> codec(Type<SendPayload> type) {
        return StreamCodec.of(
                (buffer, payload) -> buffer.writeByteArray(payload.data()),
                buffer -> new SendPayload(type, buffer.readByteArray()));
    }
}
