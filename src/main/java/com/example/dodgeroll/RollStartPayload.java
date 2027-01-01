package com.example.dodgeroll;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> clients: "this player started a roll." */
public record RollStartPayload(int entityId) implements CustomPacketPayload {
    public static final Type<RollStartPayload> TYPE = new Type<>(DodgeRoll.id("start"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RollStartPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, RollStartPayload::entityId, RollStartPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
