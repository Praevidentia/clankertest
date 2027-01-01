package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client. exploded 0: the death sequence began. 1: flash and shake. */
public record WitherDeathPayload(int entityId, int exploded) implements CustomPacketPayload {
    public static final Type<WitherDeathPayload> TYPE = new Type<>(DodgeRoll.id("wither_death"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WitherDeathPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WitherDeathPayload::entityId,
            ByteBufCodecs.VAR_INT, WitherDeathPayload::exploded,
            WitherDeathPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
