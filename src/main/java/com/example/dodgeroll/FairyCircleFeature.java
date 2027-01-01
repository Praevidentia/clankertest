package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Grows one fairy circle that suits the biome. */
public record FairyCircleFeature() implements Feature {
    static final MapCodec<FairyCircleFeature> CODEC = MapCodec.unit(new FairyCircleFeature());
    private static final int CHANCE = 10; // chunks

    @Override
    public MapCodec<FairyCircleFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        boolean generating = origin.getY() == level.getMinY()
                && (origin.getX() & 15) == 0 && (origin.getZ() & 15) == 0;
        int x = origin.getX(), z = origin.getZ();
        if (generating) {
            if (random.nextInt(CHANCE) != 0) return false;
            x += 4 + random.nextInt(8);
            z += 4 + random.nextInt(8);
        }
        BlockPos center = ground(level, x, z);
        if (center == null) return false;

        List<FairyCircle> fitting = new ArrayList<>(FairyCircle.all().stream()
                .filter(circle -> circle.biomes().stream().anyMatch(key -> level.getBiome(center).is(key)))
                .toList());
        if (fitting.isEmpty()) {
            if (generating) return false;
            fitting.addAll(FairyCircle.all()); // /place elsewhere gives a random one
        }
        FairyCircle circle = fitting.get(random.nextInt(fitting.size()));

        // Only build a circle if every spot works.
        List<BlockPos> spots = new ArrayList<>();
        for (int[] offset : FairyCircle.RING) {
            BlockPos spot = ground(level, x + offset[0], z + offset[1]);
            if (spot == null || Math.abs(spot.getY() - center.getY()) > 1) return false;
            spots.add(spot);
        }
        for (int i = 0; i < spots.size(); i++) {
            plant(level, spots.get(i), i % 2 == 0 ? circle.first() : circle.second());
        }
        return true;
    }

    /** The free space on top of the grass here, looking down through any tree cover. */
    private BlockPos ground(WorldGenLevel level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        for (int y = top; y > top - 30; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (!level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) continue;
            boolean free = replaceable(level.getBlockState(pos)) && replaceable(level.getBlockState(pos.above()));
            return free ? pos : null;
        }
        return null;
    }

    private boolean replaceable(BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    private void plant(WorldGenLevel level, BlockPos pos, Block block) {
        BlockState state = block.defaultBlockState();
        // Clear the upper half of any tall grass that's in the way.
        if (level.getBlockState(pos.above()).getBlock() instanceof DoublePlantBlock) {
            level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
        }
        if (block == Blocks.WILDFLOWERS) state = state.setValue(BlockStateProperties.FLOWER_AMOUNT, 4);
        if (block == Blocks.LEAF_LITTER) state = state.setValue(BlockStateProperties.SEGMENT_AMOUNT, 4);

        if (block instanceof DoublePlantBlock) {
            level.setBlock(pos, state.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER), 2);
            level.setBlock(pos.above(), state.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), 2);
        } else {
            level.setBlock(pos, state, 2);
        }
    }
}
