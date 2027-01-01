package com.example.dodgeroll;

import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Giant cracks and floating End Stone clusters under the outer End islands. Runs once per chunk. */
public record EndUndersideFeature() implements Feature {
    private static final float CRACK_CHANCE = 0.3F;
    private static final float CLUSTER_CHANCE = 0.8F;
    private static final float ORE_CHANCE = 0.014F; // roughly 1-2 ores per chunk, like Ancient Debris
    private static final MapCodec<EndUndersideFeature> CODEC = MapCodec.unit(new EndUndersideFeature());

    @Override
    public MapCodec<EndUndersideFeature> codec() {
        return CODEC;
    }

    static void register() {
        Registry.register(BuiltInRegistries.FEATURE_TYPE, DodgeRoll.id("end_underside"), CODEC);
        BiomeModifications.addFeature(
                BiomeSelectors.includeByKey(Biomes.END_HIGHLANDS, Biomes.END_MIDLANDS,
                        Biomes.END_BARRENS, Biomes.SMALL_END_ISLANDS),
                GenerationStep.Decoration.UNDERGROUND_DECORATION,
                ResourceKey.create(Registries.PLACED_FEATURE, DodgeRoll.id("end_underside")));
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        int minX = origin.getX() & ~15;
        int minZ = origin.getZ() & ~15;
        boolean placed = false;
        if (random.nextFloat() < CRACK_CHANCE) placed = crack(level, random, minX, minZ);
        if (random.nextFloat() < CLUSTER_CHANCE) {
            int clusters = 1 + random.nextInt(2);
            for (int i = 0; i < clusters; i++) placed |= cluster(level, random, minX, minZ);
        }
        return placed;
    }

    /** The lowest block of a solid island in this column, or MIN_VALUE if there's none. */
    private int underside(WorldGenLevel level, int x, int z, int minX, int minZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // Both cracks and clusters rely on this, so the Wastelands get neither.
        // Biome lookups are fuzzed by a few blocks, so keep them well inside the neighboring chunks,
        // or world generation asks for a chunk it doesn't have and crashes.
        int biomeX = Math.clamp(x, minX - 14, minX + 29);
        int biomeZ = Math.clamp(z, minZ - 14, minZ + 29);
        if (level.getBiome(pos.set(biomeX, 64, biomeZ)).is(Wastelands.BIOME)) return Integer.MIN_VALUE;
        int solid = 0;
        for (int y = level.getMinY(); y < level.getMinY() + 128; y++) {
            // Six in a row, so small floating clusters aren't mistaken for an island.
            solid = level.getBlockState(pos.set(x, y, z)).is(Blocks.END_STONE) ? solid + 1 : 0;
            if (solid == 6) return y - 5;
        }
        return Integer.MIN_VALUE;
    }

    /** A wandering, jagged split that reaches up into the island. */
    private boolean crack(WorldGenLevel level, RandomSource random, int minX, int minZ) {
        double x = minX + random.nextInt(16);
        double z = minZ + random.nextInt(16);
        double angle = random.nextDouble() * Math.PI * 2;
        int length = 20 + random.nextInt(12);
        int maxDepth = 9 + random.nextInt(10);
        Map<BlockPos, Integer> columns = new HashMap<>();

        for (int i = 0; i < length; i++) {
            angle += (random.nextDouble() - 0.5) * 0.9;
            x += Math.cos(angle);
            z += Math.sin(angle);
            // Widest and deepest in the middle.
            double strength = Math.sin(Math.PI * (i + 0.5) / length);
            int radius = strength > 0.6 ? 2 : 1;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int cx = (int) Math.floor(x) + dx, cz = (int) Math.floor(z) + dz;
                    // World generation can only safely write to neighboring chunks.
                    if (cx < minX - 16 || cx > minX + 31 || cz < minZ - 16 || cz > minZ + 31) continue;
                    int depth = (int) (maxDepth * strength / (1 + Math.abs(dx) + Math.abs(dz)) * 1.5);
                    columns.merge(new BlockPos(cx, 0, cz), depth + random.nextInt(2), Math::max);
                }
            }
        }

        boolean carved = false;
        for (Map.Entry<BlockPos, Integer> column : columns.entrySet()) {
            int cx = column.getKey().getX(), cz = column.getKey().getZ();
            int bottom = underside(level, cx, cz, minX, minZ);
            if (bottom == Integer.MIN_VALUE) continue;
            for (int y = bottom; y < bottom + column.getValue(); y++) {
                BlockPos pos = new BlockPos(cx, y, cz);
                // Keep a few blocks of roof so the surface stays whole.
                if (!level.getBlockState(pos).is(Blocks.END_STONE)
                        || !level.getBlockState(pos.above(4)).is(Blocks.END_STONE)) break;
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                carved = true;
            }
        }
        return carved;
    }

    /** A few lumpy End Stone rocks hanging below the island. */
    private boolean cluster(WorldGenLevel level, RandomSource random, int minX, int minZ) {
        int x = minX + random.nextInt(16);
        int z = minZ + random.nextInt(16);
        int bottom = underside(level, x, z, minX, minZ);
        if (bottom == Integer.MIN_VALUE) return false;
        BlockPos center = new BlockPos(x, bottom - 7 - random.nextInt(8), z);

        int rocks = 2 + random.nextInt(3);
        for (int i = 0; i < rocks; i++) {
            BlockPos rock = center.offset(random.nextInt(11) - 5, random.nextInt(7) - 3, random.nextInt(11) - 5);
            double radius = 1.2 + random.nextDouble() * 1.4;
            for (BlockPos pos : BlockPos.betweenClosed(rock.offset(-3, -3, -3), rock.offset(3, 3, 3))) {
                if (pos.getY() <= level.getMinY() || !level.isEmptyBlock(pos)
                        || Math.sqrt(pos.distSqr(rock)) > radius + random.nextDouble() * 0.5) continue;
                boolean ore = random.nextFloat() < ORE_CHANCE;
                level.setBlock(pos, (ore ? ModItems.VOID_CRYSTAL_ORE : Blocks.END_STONE).defaultBlockState(), 2);
            }
        }
        return true;
    }
}
