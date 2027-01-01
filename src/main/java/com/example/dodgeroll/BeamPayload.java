package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server -> clients: draw a Decimator beam. */
public record BeamPayload(Vec3 from, Vec3 to, int stage) implements CustomPacketPayload {
    public static final Type<BeamPayload> TYPE = new Type<>(DodgeRoll.id("beam"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BeamPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeDouble(p.from.x);
                buf.writeDouble(p.from.y);
                buf.writeDouble(p.from.z);
                buf.writeDouble(p.to.x);
                buf.writeDouble(p.to.y);
                buf.writeDouble(p.to.z);
                buf.writeVarInt(p.stage);
            },
            buf -> new BeamPayload(
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
