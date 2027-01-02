package com.example.dodgeroll;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;

public class DodgeRoll implements ModInitializer {
    public static final int ROLL_TICKS = 12;      // 0.6 s, also the i-frame window
    public static final int COOLDOWN_TICKS = 60;  // 3 s, counted from the roll's start

    private static final Map<UUID, Long> LAST_ROLL = new HashMap<>();

    // Landing roll: fall height range and timing leeway.
    private static final double MIN_FALL = 3.5, MAX_FALL = 15.5;
    private static final int EARLY_TICKS = 6, LATE_TICKS = 4, RETRY_TICKS = 20;
    private static final Map<UUID, Long> EARLY_PRESS = new HashMap<>();
    private static final Map<UUID, PendingFall> PENDING = new HashMap<>();
    private static boolean applyingFall;

    private record PendingFall(ServerPlayer player, DamageSource source, float amount, long deadline) {}

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("dodgeroll", path);
    }

    @Override
    public void onInitialize() {
        ModItems.register();
        Sapphires.register();
        RubyGear.register();
        WitherSlam.register();
        WitherDeath.register();
        Backstab.register();
        ChallengeRifts.register();
        DragonFight.register();
        FairyCircles.register();
        TotemPoles.register();
        PayloadTypeRegistry.clientboundPlay().register(BeamPayload.TYPE, BeamPayload.CODEC);
        Parry.register();
        Insomnia.register();
        PariumField.register();
        ChorusTreeFeature.register();
        EndUndersideFeature.register();
        Wastelands.register();
        Finisher.register();
        PayloadTypeRegistry.serverboundPlay().register(RollRequestPayload.TYPE, RollRequestPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RollStartPayload.TYPE, RollStartPayload.CODEC);

        // The server decides whether a roll happens, so the cooldown can't be skipped.
        ServerPlayNetworking.registerGlobalReceiver(RollRequestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.isSleeping()) return;
            UUID id = player.getUUID();
            long now = player.level().getGameTime();

            // unused == 1 means R was pressed in midair.
            if (payload.unused() == 1 && !PENDING.containsKey(id)) {
                // Ignore repeat presses so mashing R doesn't work.
                Long previous = EARLY_PRESS.get(id);
                if (previous == null || now - previous >= RETRY_TICKS) EARLY_PRESS.put(id, now);
                return;
            }
            // A slightly late press cancels the fall damage being held back.
            if (startRoll(player)) PENDING.remove(id);
        });

        PayloadTypeRegistry.serverboundPlay().register(WallRunPayload.TYPE, WallRunPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WallRunPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (player.onGround()) return;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (Walls.touching(player, dir, 0.35)) {
                    player.resetFallDistance();
                    return;
                }
            }
        });

        // I-frames. Damage such as /kill and the void still applies.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer player)) return true;
            if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
            UUID id = player.getUUID();
            long now = player.level().getGameTime();
            Long last = LAST_ROLL.get(id);
            boolean rolling = last != null && now - last < ROLL_TICKS;

            if (!source.is(DamageTypes.FALL)) return !rolling;

            if (applyingFall || player.fallDistance > MAX_FALL) return true;
            if (rolling) return false;
            if (player.fallDistance < MIN_FALL) return true;
            if (last != null && now - last < COOLDOWN_TICKS) return true;

            Long press = EARLY_PRESS.remove(id);
            if (press != null && now - press <= EARLY_TICKS && startRoll(player)) return false;

            // Hold the damage briefly in case R is pressed just after landing.
            PENDING.put(id, new PendingFall(player, source, amount, now + LATE_TICKS));
            return false;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> PENDING.values().removeIf(fall -> {
            ServerPlayer player = fall.player();
            if (player.level().getGameTime() < fall.deadline()) return false;
            if (player.isAlive() && !player.hasDisconnected()) {
                applyingFall = true;
                player.hurtServer(player.level(), fall.source(), fall.amount());
                applyingFall = false;
            }
            return true;
        }));

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LAST_ROLL.clear();
            EARLY_PRESS.clear();
            PENDING.clear();
        });
    }

    /** Starts a roll unless it's on cooldown. */
    private static boolean startRoll(ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = LAST_ROLL.get(player.getUUID());
        if (Finisher.isPerforming(player)) return false;
        if (last != null && now - last < COOLDOWN_TICKS) return false;
        LAST_ROLL.put(player.getUUID(), now);

        RollStartPayload start = new RollStartPayload(player.getId());
        send(player, start);
        for (ServerPlayer other : PlayerLookup.tracking(player)) {
            if (other != player) send(other, start);
        }
        return true;
    }

    private static void send(ServerPlayer to, RollStartPayload payload) {
        if (ServerPlayNetworking.canSend(to, RollStartPayload.TYPE)) {
            ServerPlayNetworking.send(to, payload);
        }
    }
}
