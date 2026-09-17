package com.dimalab.storymodengine.common.network.serialization.serializers;

import com.dimalab.storymodengine.common.network.serialization.Serializer;
import com.dimalab.storymodengine.common.network.serialization.SerializerRegistry;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class MathSerializers {

    private MathSerializers() {
    }

    public static void registerAll() {
        SerializerRegistry.register(Vector3f.class, Serializer.of(
                (v, buf) -> buf.writeVector3f(v), buf -> buf.readVector3f()));

        SerializerRegistry.register(Quaternionf.class, Serializer.of(
                (v, buf) -> buf.writeQuaternion(v), buf -> buf.readQuaternion()));

        SerializerRegistry.register(Vector2f.class, Serializer.of(
                (v, buf) -> {
                    buf.writeFloat(v.x);
                    buf.writeFloat(v.y);
                },
                buf -> new Vector2f(buf.readFloat(), buf.readFloat())));

        SerializerRegistry.register(Vector4f.class, Serializer.of(
                (v, buf) -> {
                    buf.writeFloat(v.x);
                    buf.writeFloat(v.y);
                    buf.writeFloat(v.z);
                    buf.writeFloat(v.w);
                },
                buf -> new Vector4f(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat())));
    }
}
