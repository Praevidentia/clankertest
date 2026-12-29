package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Small floating lumps of Obsidian and Crying Obsidian, high in the outer End. */
public record ObsidianChunkFeature() implements Feature {
    static final MapCodec<ObsidianChunkFeature> CODEC = MapCodec.unit(new ObsidianChunkFeature());

    @Override
    public MapCodec<ObsidianChunkFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (random.nextFloat() >= 0.1F) return false;
        BlockPos center = new BlockPos((origin.getX() & ~15) + 4 + random.nextInt(8),
                145 + random.nextInt(55), (origin.getZ() & ~15) + 4 + random.nextInt(8));
        float crying = random.nextBoolean() ? 0.15F : 0.8F; // mostly one kind or the other
        double radius = 1.2 + random.nextDouble() * 1.5;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -3, -3), center.offset(3, 3, 3))) {
            if (Math.sqrt(pos.distSqr(center)) > radius + random.nextDouble() * 0.6 || !level.isEmptyBlock(pos)) continue;
            level.setBlock(pos, (random.nextFloat() < crying ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN)
                    .defaultBlockState(), 2);
        }
        return true;
    }
}
