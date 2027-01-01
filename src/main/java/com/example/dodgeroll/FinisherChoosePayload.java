package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record FinisherChoosePayload(int unused) implements CustomPacketPayload {
    public static final Type<FinisherChoosePayload> TYPE = new Type<>(DodgeRoll.id("finisher_choose"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FinisherChoosePayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, FinisherChoosePayload::unused, FinisherChoosePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
