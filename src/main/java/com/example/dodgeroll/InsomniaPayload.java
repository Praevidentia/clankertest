package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: 1 while the player is sleepless enough for Phantoms and it's night. */
public record InsomniaPayload(int haunted) implements CustomPacketPayload {
    public static final Type<InsomniaPayload> TYPE = new Type<>(DodgeRoll.id("insomnia"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InsomniaPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, InsomniaPayload::haunted, InsomniaPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
