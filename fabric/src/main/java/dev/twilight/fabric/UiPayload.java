package dev.twilight.fabric;

import dev.twilight.protocol.Frame;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

record UiPayload(byte[] bytes) implements CustomPacketPayload {
    static final Type<UiPayload> ID = new Type<>(ResourceLocation.parse(Frame.CHANNEL));
    static final StreamCodec<RegistryFriendlyByteBuf, UiPayload> CODEC = StreamCodec.of(
        (buffer, payload) -> buffer.writeBytes(payload.bytes),
        buffer -> {
            int size = buffer.readableBytes();
            if (size > Frame.MAX_BYTES) {
                buffer.skipBytes(size);
                return new UiPayload(new byte[0]);
            }
            byte[] bytes = new byte[size];
            buffer.readBytes(bytes);
            return new UiPayload(bytes);
        });
    @Override public Type<UiPayload> type() { return ID; }
}
