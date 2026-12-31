package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Small veins below Y 21: more the deeper you go, and three times as many in Lush Caves. */
public record SapphireOreFeature() implements Feature {
    static final MapCodec<SapphireOreFeature> CODEC = MapCodec.unit(new SapphireOreFeature());

    @Override
    public MapCodec<SapphireOreFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        int minY = level.getMinY() + 5;
        boolean placed = false;
        // Six candidates, so Lush Caves can get three times as many veins as everywhere else.
        for (int vein = 0; vein < 6; vein++) {
            BlockPos pos = new BlockPos((origin.getX() & ~15) + random.nextInt(16),
                    minY + random.nextInt(21 - minY),
                    (origin.getZ() & ~15) + random.nextInt(16));
            // Twice as likely at the very bottom as at Y 20.
            float depth = (float) (pos.getY() - minY) / (21 - minY);
            float chance = 0.667F * (1.0F - 0.5F * depth);
            if (!level.getBiome(pos).is(Biomes.LUSH_CAVES)) chance /= 3.0F;
            if (random.nextFloat() >= chance) continue;
            int size = 1 + random.nextInt(3);
            for (int i = 0; i < size && pos.getY() < 21; i++) {
                BlockState state = level.getBlockState(pos);
                if (state.is(Blocks.STONE) || state.is(Blocks.ANDESITE) || state.is(Blocks.DIORITE)
                        || state.is(Blocks.GRANITE)) {
                    level.setBlock(pos, Sapphires.ORE.defaultBlockState(), 2);
                    placed = true;
                } else if (state.is(Blocks.DEEPSLATE) || state.is(Blocks.TUFF)) {
                    level.setBlock(pos, Sapphires.DEEPSLATE_ORE.defaultBlockState(), 2);
                    placed = true;
                }
                pos = pos.relative(Direction.getRandom(random));
            }
        }
        return placed;
    }
}
