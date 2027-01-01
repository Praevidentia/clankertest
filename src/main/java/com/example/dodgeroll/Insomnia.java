package com.example.dodgeroll;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.Level;

/** Tells each client whether it should be seeing eyes. */
final class Insomnia {
    private static final int THREE_DAYS = 72000; // ticks without sleep, when Phantoms can appear

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(InsomniaPayload.TYPE, InsomniaPayload.CODEC);

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (!ServerPlayNetworking.canSend(player, InsomniaPayload.TYPE)) continue;
                boolean haunted = player.level().dimension() == Level.OVERWORLD
                        && player.level().isDarkOutside()
                        && player.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST)) >= THREE_DAYS;
                ServerPlayNetworking.send(player, new InsomniaPayload(haunted ? 1 : 0));
            }
        });
    }
}
