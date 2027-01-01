package com.example.dodgeroll;

import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** The Wither doesn't just fall over: it rises, glows, sprays skulls and blows apart. */
final class WitherDeath {
    static final int LENGTH = 160;             // 8 s
    private static final int RISE_TICKS = 100;
    private static final int SKULLS_FROM = 40; // when the skulls start

    private static final Map<LivingEntity, Dying> DYING = new HashMap<>();
    private static LivingEntity executing;

    private static final class Dying {
        int ticks;
        ServerPlayer killer; // may be null
    }

    static boolean isDying(Entity entity) {
        return DYING.containsKey(entity);
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(WitherDeathPayload.TYPE, WitherDeathPayload.CODEC);

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            // /kill still works immediately.
            if (entity == executing || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                    || !BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals("wither")) {
                return true;
            }
            entity.setHealth(1);
            if (!DYING.containsKey(entity)) start(entity, source);
            return false;
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                entity == executing || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                        || !DYING.containsKey(entity));

        ServerTickEvents.END_SERVER_TICK.register(server -> DYING.entrySet().removeIf(entry -> {
            LivingEntity wither = entry.getKey();
            if (wither.isRemoved() || !wither.isAlive()) return true;
            return tick((ServerLevel) wither.level(), wither, entry.getValue());
        }));

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            DYING.keySet().forEach(wither -> {
                if (wither instanceof Mob mob) mob.setNoAi(false);
            });
            DYING.clear();
        });
    }

    private static void start(LivingEntity wither, DamageSource source) {
        Dying dying = new Dying();
        if (source.getEntity() instanceof ServerPlayer player) dying.killer = player;
        DYING.put(wither, dying);
        if (wither instanceof Mob mob) mob.setNoAi(true);
        send((ServerLevel) wither.level(), wither, 0, 128);
    }

    private static boolean tick(ServerLevel level, LivingEntity wither, Dying dying) {
        dying.ticks++;
        if (dying.ticks <= RISE_TICKS && level.isEmptyBlock(wither.blockPosition().above(4))) {
            wither.teleportTo(wither.getX(), wither.getY() + 0.09, wither.getZ());
        }
        wither.setDeltaMovement(Vec3.ZERO);
        Vec3 middle = wither.getBoundingBox().getCenter();

        if (dying.ticks >= SKULLS_FROM && dying.ticks % 3 == 0) {
            for (int i = 0; i < 2; i++) skull(level, wither, middle);
        }
        if (dying.ticks % 20 == 1) {
            FinisherEffects.sound(level, middle, "entity.wither.hurt", 0.5F);
        }
        if (dying.ticks < LENGTH) return false;

        // The blast is all show, so it can't destroy the drops or your base.
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, middle.x, middle.y, middle.z, 6, 1.5, 1.5, 1.5, 0);
        FinisherEffects.sound(level, middle, "entity.generic.explode", 0.6F);
        FinisherEffects.sound(level, middle, "entity.wither.death", 1.0F);
        send(level, wither, 1, 64);

        if (wither instanceof Mob mob) mob.setNoAi(false);
        // A direct attack, because a Wither this hurt shrugs off arrows.
        DamageSource source = dying.killer != null && !dying.killer.hasDisconnected()
                && dying.killer.level() == level
                ? level.damageSources().playerAttack(dying.killer) : level.damageSources().generic();
        executing = wither;
        wither.hurtServer(level, source, 10000);
        executing = null;
        return true;
    }

    private static void skull(ServerLevel level, LivingEntity wither, Vec3 middle) {
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("wither_skull"))
                .create(level, EntitySpawnReason.MOB_SUMMONED);
        if (!(entity instanceof Projectile skull)) return;
        double y = level.getRandom().nextDouble() * 2 - 1;
        double angle = level.getRandom().nextDouble() * Math.PI * 2;
        double flat = Math.sqrt(1 - y * y);
        Vec3 direction = new Vec3(Math.cos(angle) * flat, y, Math.sin(angle) * flat);
        skull.setPos(middle.x + direction.x * 2, middle.y + direction.y * 2, middle.z + direction.z * 2);
        skull.setOwner(wither);
        skull.setDeltaMovement(direction.scale(0.9));
        level.addFreshEntity(skull);
    }

    private static void send(ServerLevel level, LivingEntity wither, int exploded, double range) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceTo(wither) <= range
                    && ServerPlayNetworking.canSend(player, WitherDeathPayload.TYPE)) {
                ServerPlayNetworking.send(player, new WitherDeathPayload(wither.getId(), exploded));
            }
        }
    }
}
