package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record FinisherPromptPayload(int mobId) implements CustomPacketPayload {
    public static final Type<FinisherPromptPayload> TYPE = new Type<>(DodgeRoll.id("prompt"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FinisherPromptPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, FinisherPromptPayload::mobId, FinisherPromptPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
