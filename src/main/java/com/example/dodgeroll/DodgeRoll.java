package com.example.dodgeroll;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;

public class DodgeRoll implements ModInitializer {
    public static final int ROLL_TICKS = 12;      // 0.6 s, also the i-frame window
    public static final int COOLDOWN_TICKS = 60;  // 3 s, counted from the roll's start

    private static final Map<UUID, Long> LAST_ROLL = new HashMap<>();

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("dodgeroll", path);
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(RollRequestPayload.TYPE, RollRequestPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RollStartPayload.TYPE, RollStartPayload.CODEC);

        // The server decides whether a roll happens, so the cooldown can't be skipped.
        ServerPlayNetworking.registerGlobalReceiver(RollRequestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.isSleeping()) return;

            long now = player.level().getGameTime();
            Long last = LAST_ROLL.get(player.getUUID());
            if (last != null && now - last < COOLDOWN_TICKS) return;
            LAST_ROLL.put(player.getUUID(), now);

            RollStartPayload start = new RollStartPayload(player.getId());
            send(player, start);
            for (ServerPlayer other : PlayerLookup.tracking(player)) {
                if (other != player) send(other, start);
            }
        });

        // I-frames. Damage such as /kill and the void still applies.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer player)) return true;
            if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
            Long last = LAST_ROLL.get(player.getUUID());
            return last == null || player.level().getGameTime() - last >= ROLL_TICKS;
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LAST_ROLL.clear());
    }

    private static void send(ServerPlayer to, RollStartPayload payload) {
        if (ServerPlayNetworking.canSend(to, RollStartPayload.TYPE)) {
            ServerPlayNetworking.send(to, payload);
        }
    }
}
