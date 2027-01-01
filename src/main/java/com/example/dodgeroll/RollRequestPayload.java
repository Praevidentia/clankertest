package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: "I want to roll." */
public record RollRequestPayload(int unused) implements CustomPacketPayload {
    public static final Type<RollRequestPayload> TYPE = new Type<>(DodgeRoll.id("request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RollRequestPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, RollRequestPayload::unused, RollRequestPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
