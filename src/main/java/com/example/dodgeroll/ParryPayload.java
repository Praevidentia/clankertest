package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: "you parried", which triggers the flash. */
public record ParryPayload(int unused) implements CustomPacketPayload {
    public static final Type<ParryPayload> TYPE = new Type<>(DodgeRoll.id("parry"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ParryPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, ParryPayload::unused, ParryPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
