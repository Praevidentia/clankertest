package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record FinisherPlayPayload(int playerId, int mobId, int kind) implements CustomPacketPayload {
    public static final Type<FinisherPlayPayload> TYPE = new Type<>(DodgeRoll.id("finisher_play"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FinisherPlayPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FinisherPlayPayload::playerId,
            ByteBufCodecs.VAR_INT, FinisherPlayPayload::mobId,
            ByteBufCodecs.VAR_INT, FinisherPlayPayload::kind,
            FinisherPlayPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
