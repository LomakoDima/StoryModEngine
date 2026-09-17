package com.dimalab.storymodengine.common.network.serialization;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

import java.util.function.BiConsumer;
import java.util.function.Function;

public interface Serializer<T> {

    void write(T value, FriendlyByteBuf buf);

    T read(FriendlyByteBuf buf);

    default byte[] toBytes(T value) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        write(value, buf);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        return bytes;
    }

    default T fromBytes(byte[] bytes) {
        return read(new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes)));
    }

    static <T> Serializer<T> of(BiConsumer<T, FriendlyByteBuf> writer, Function<FriendlyByteBuf, T> reader) {
        return new Serializer<>() {
            @Override
            public void write(T value, FriendlyByteBuf buf) {
                writer.accept(value, buf);
            }

            @Override
            public T read(FriendlyByteBuf buf) {
                return reader.apply(buf);
            }
        };
    }
}
