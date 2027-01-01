package com.example.dodgeroll;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.example.dodgeroll.mixin.ProjectileInvoker;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Parry {
    private static final int WINDOW_TICKS = 6; // 0.3 s
    private static final int SPAM_TICKS = 10;  // clicks closer together than this don't count

    private static final Map<UUID, Long> LAST_CLICK = new HashMap<>();
    private static final Map<ServerPlayer, Long> ARMED = new HashMap<>(); // player -> window end

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ParryPayload.TYPE, ParryPayload.CODEC);

        UseItemCallback.EVENT.register((user, level, hand) -> {
            if (user instanceof ServerPlayer player && hand == InteractionHand.MAIN_HAND && canParry(player)) {
                long now = player.level().getGameTime();
                Long last = LAST_CLICK.put(player.getUUID(), now);
                if (last == null || now - last >= SPAM_TICKS) ARMED.put(player, now + WINDOW_TICKS);
            }
            return InteractionResult.PASS;
        });

        // Runs before projectiles move, so they can be turned around before they hit.
        ServerTickEvents.START_SERVER_TICK.register(server -> ARMED.entrySet().removeIf(entry -> {
            ServerPlayer player = entry.getKey();
            if (player.level().getGameTime() > entry.getValue() || !canParry(player)) return true;
            return deflect(player);
        }));

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LAST_CLICK.clear();
            ARMED.clear();
        });
    }

    private static boolean canParry(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.hasDisconnected()
                && player.getMainHandItem().is(ItemTags.SWORDS)
                && !player.getOffhandItem().is(Items.SHIELD);
    }

    /** Parium: the projectile vanishes and lands on its shooter instantly. */
    static void strikeShooter(ServerPlayer player, Projectile projectile) {
        Entity shooter = projectile.getOwner();
        if (shooter != null && shooter.isAlive() && shooter.level() == projectile.level()) {
            if (player != null) projectile.setOwner(player); // the parrier gets the kill credit
            projectile.setPos(shooter.getX(), shooter.getY(0.5), shooter.getZ());
            ((ProjectileInvoker) projectile).dodgeroll$onHit(new EntityHitResult(shooter));
        }
        projectile.discard();
    }

    private static boolean deflect(ServerPlayer player) {
        AABB body = player.getBoundingBox().inflate(0.5);
        boolean parried = false;
        boolean parium = player.getMainHandItem().is(ModItems.PARIUM_SWORD);

        for (Projectile projectile : player.level().getEntitiesOfClass(Projectile.class, body.inflate(6))) {
            Vec3 velocity = projectile.getDeltaMovement();
            if (projectile.getOwner() == player || velocity.lengthSqr() < 0.04) continue;

            // Is it inside reach, or about to be?
            Vec3 from = projectile.position();
            Vec3 to = from.add(velocity.scale(1.5));
            if (!body.contains(from) && body.clip(from, to).isEmpty()) continue;

            if (parium) {
                strikeShooter(player, projectile);
                parried = true;
                continue;
            }
            projectile.setOwner(player); // so it can hit whoever shot it
            projectile.setDeltaMovement(velocity.scale(-1));
            projectile.syncVelocity = true; // send the new velocity to clients
            parried = true;
        }

        // Durability is charged once per parry, even if it catches several projectiles.
        if (parried) {
            player.getMainHandItem().hurtAndBreak(parium ? 1 : 3, player, EquipmentSlot.MAINHAND);
        }

        if (parried && ServerPlayNetworking.canSend(player, ParryPayload.TYPE)) {
            ServerPlayNetworking.send(player, new ParryPayload(0));
        }
        return parried;
    }
}
