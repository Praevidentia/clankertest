package com.example.dodgeroll;

import java.util.List;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.GenerationStep;

/** World generation for fairy circles, and the effects for standing in one. */
final class FairyCircles {
    static void register() {
        Registry.register(BuiltInRegistries.FEATURE_TYPE, DodgeRoll.id("fairy_circle"), FairyCircleFeature.CODEC);
        BiomeModifications.addFeature(
                BiomeSelectors.includeByKey(Biomes.FOREST, Biomes.FLOWER_FOREST, Biomes.DARK_FOREST,
                        Biomes.BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.MEADOW),
                GenerationStep.Decoration.TOP_LAYER_MODIFICATION, // after trees and other plants
                ResourceKey.create(Registries.PLACED_FEATURE, DodgeRoll.id("fairy_circle")));

        List<FairyCircle> circles = FairyCircle.all();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.isSpectator() || !player.isAlive()) continue;
                for (FairyCircle circle : circles) {
                    if (standingIn(player, circle)) give(player, circle);
                }
            }
        });
    }

    /**
     * Looks for the ring of plants around the player. Checking the plants themselves means
     * circles you plant yourself work too, and picking a flower breaks the magic.
     */
    private static boolean standingIn(ServerPlayer player, FairyCircle circle) {
        Level level = player.level();
        BlockPos feet = player.blockPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos center = feet.offset(dx, 0, dz);
                double x = player.getX() - (center.getX() + 0.5);
                double z = player.getZ() - (center.getZ() + 0.5);
                if (x * x + z * z > 2.3 * 2.3) continue;
                if (ring(level, center, circle.first(), circle.second())
                        || ring(level, center, circle.second(), circle.first())) return true;
            }
        }
        return false;
    }

    private static boolean ring(Level level, BlockPos center, Block even, Block odd) {
        for (int i = 0; i < FairyCircle.RING.length; i++) {
            int[] offset = FairyCircle.RING[i];
            Block wanted = i % 2 == 0 ? even : odd;
            boolean found = false;
            // Allow for small bumps in the ground.
            for (int dy = -2; dy <= 2 && !found; dy++) {
                found = level.getBlockState(center.offset(offset[0], dy, offset[1])).is(wanted);
            }
            if (!found) return false;
        }
        return true;
    }

    private static void give(ServerPlayer player, FairyCircle circle) {
        int ticks = circle.seconds() * 20;
        MobEffectInstance current = player.getEffect(circle.effect());
        // Topping up only at half time lets effects like Regeneration actually tick.
        if (current == null || current.getDuration() <= ticks / 2) {
            player.addEffect(new MobEffectInstance(circle.effect(), ticks, circle.amplifier()));
        }
    }
}
