package com.example.dodgeroll;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Sludge Spike damage and Endermite spawning. */
final class WastelandsEvents {
    private static final int SPAWN_INTERVAL = 40; // ticks
    private static final int MAX_NEARBY = 8;

    static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SludgeSink.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerLevel level : server.getAllLevels()) {
                spikes(level);
                climbing(level);
                SludgeSink.tick(level);
                if (level.dimension() == Level.END && level.getGameTime() % SPAWN_INTERVAL == 0
                        && level.getDifficulty() != Difficulty.PEACEFUL) {
                    level.players().forEach(player -> spawnEndermite(level, player));
                }
            }
        });
    }

    /** Checked here because a block this low never receives the step-on event. */
    private static void spikes(ServerLevel level) {
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof LivingEntity living && living.onGround()
                    && level.getBlockState(living.blockPosition()).is(ModItems.SLUDGE_SPIKES)
                    && !VoidSludgeBlock.isEndermite(living)) {
                living.hurtServer(level, level.damageSources().cactus(), 2.0F);
            }
        }
    }

    private static final Map<UUID, Double> LAST_Y = new HashMap<>();
    private static final float PRICK_CHANCE = 1.0F / 60; // per tick of climbing: about once every 3 s

    /** Climbing Chorus Roots sometimes hurts. Just hanging on doesn't. */
    private static void climbing(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            boolean onRoots = !player.isSpectator() && !player.onGround() && !player.getAbilities().flying
                    && level.getBlockState(player.blockPosition()).is(ModItems.CHORUS_ROOTS);
            if (!onRoots) {
                LAST_Y.remove(player.getUUID());
                continue;
            }
            Double last = LAST_Y.put(player.getUUID(), player.getY());
            if (last != null && Math.abs(player.getY() - last) > 0.03
                    && level.getRandom().nextFloat() < PRICK_CHANCE) {
                player.hurtServer(level, level.damageSources().cactus(), 2.0F);
            }
        }
    }

    // The End's mob limit is usually filled by Endermen, so Endermites get their own spawning.
    private static void spawnEndermite(ServerLevel level, ServerPlayer player) {
        if (player.isSpectator()) return;
        AABB area = player.getBoundingBox().inflate(48);
        if (level.getEntitiesOfClass(Entity.class, area, VoidSludgeBlock::isEndermite).size() >= MAX_NEARBY) return;

        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            double distance = 14 + level.getRandom().nextInt(24);
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;

            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
            if (!level.getBlockState(pos.below()).is(ModItems.VOID_SLUDGE)
                    || !level.getBiome(pos).is(Wastelands.BIOME)) continue;

            Entity endermite = BuiltInRegistries.ENTITY_TYPE
                    .getValue(Identifier.withDefaultNamespace("endermite"))
                    .create(level, EntitySpawnReason.NATURAL);
            if (endermite == null) return;
            endermite.setPos(x + 0.5, pos.getY(), z + 0.5);
            level.addFreshEntity(endermite);
            return;
        }
    }
}
