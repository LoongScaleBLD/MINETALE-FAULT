package cn.jehorstudio.minetale.sync;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RequestPayload(long requestId, String dataId, byte[] query) implements CustomPacketPayload {
    public static final Type<RequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("minetale", "data_request"));
    public static final StreamCodec<FriendlyByteBuf, RequestPayload> CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeLong(payload.requestId());
                buffer.writeUtf(payload.dataId());
                buffer.writeByteArray(payload.query());
            },
            buffer -> new RequestPayload(buffer.readLong(), buffer.readUtf(), buffer.readByteArray()));

    @Override
    public Type<RequestPayload> type() { return TYPE; }
}
