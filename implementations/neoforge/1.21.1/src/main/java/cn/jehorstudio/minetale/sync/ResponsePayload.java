package cn.jehorstudio.minetale.sync;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ResponsePayload(long requestId, byte[] result) implements CustomPacketPayload {
    public static final Type<ResponsePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("minetale", "data_response"));
    public static final StreamCodec<FriendlyByteBuf, ResponsePayload> CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeLong(payload.requestId());
                buffer.writeByteArray(payload.result());
            },
            buffer -> new ResponsePayload(buffer.readLong(), buffer.readByteArray()));

    @Override
    public Type<ResponsePayload> type() { return TYPE; }
}
