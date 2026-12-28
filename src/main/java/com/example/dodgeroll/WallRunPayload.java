package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: "I'm wall running", so fall distance can be reset. */
public record WallRunPayload(int unused) implements CustomPacketPayload {
    public static final Type<WallRunPayload> TYPE = new Type<>(DodgeRoll.id("wall_run"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WallRunPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, WallRunPayload::unused, WallRunPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
