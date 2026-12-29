package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Extra islands well above and below the usual height of the outer End. */
public record FloatingIslandFeature() implements Feature {
    private static final float CHANCE = 0.08F; // per chunk
    static final MapCodec<FloatingIslandFeature> CODEC = MapCodec.unit(new FloatingIslandFeature());

    @Override
    public MapCodec<FloatingIslandFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (random.nextFloat() >= CHANCE) return false;
        int y = random.nextBoolean() ? 15 + random.nextInt(25) : 85 + random.nextInt(45);
        BlockPos top = new BlockPos((origin.getX() & ~15) + 8, y, (origin.getZ() & ~15) + 8);
        double radius = 4 + random.nextDouble() * 3; // stays inside this chunk
        int depth = 4 + random.nextInt(5);

        for (int dy = 0; dy < depth; dy++) {
            double r = radius * (1 - (double) dy / depth);
            for (int dx = -7; dx <= 7; dx++) {
                for (int dz = -7; dz <= 7; dz++) {
                    if (Math.sqrt(dx * dx + dz * dz) > r + random.nextDouble() * 0.6) continue;
                    BlockPos pos = top.offset(dx, -dy, dz);
                    if (level.isEmptyBlock(pos)) level.setBlock(pos, Blocks.END_STONE.defaultBlockState(), 2);
                }
            }
        }
        return true;
    }
}
