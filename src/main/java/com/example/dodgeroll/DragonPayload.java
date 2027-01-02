package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client updates for the second half of the dragon fight. */
public record DragonPayload(int kind, int id, double x, double y, double z, float a, float b)
        implements CustomPacketPayload {
    public static final int POSE = 0;   // dragon position; a = yaw, b = pitch, id = entity
    public static final int SPIN = 1;   // a = roll in degrees
    public static final int FLASH = 2;
    public static final int RIFT = 3;   // at x,y,z; a = 1 when it has just opened
    public static final int CLOSE = 4;  // rift shuts, music stops
    public static final int EYE = 5;    // x,y,z = beam aim; a = ticks alive; b = eye height, 0 = gone

    public static final Type<DragonPayload> TYPE = new Type<>(DodgeRoll.id("dragon"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DragonPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.kind);
                buf.writeVarInt(p.id);
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeFloat(p.a);
                buf.writeFloat(p.b);
            },
            buf -> new DragonPayload(buf.readVarInt(), buf.readVarInt(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readFloat(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
