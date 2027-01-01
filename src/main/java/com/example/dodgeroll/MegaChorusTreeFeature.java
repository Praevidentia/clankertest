package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/** A huge Chorus tree with hanging spheres of wart. Stays within 17 blocks of its trunk. */
public record MegaChorusTreeFeature() implements Feature {
    static final MapCodec<MegaChorusTreeFeature> CODEC = MapCodec.unit(new MegaChorusTreeFeature());

    @Override
    public MapCodec<MegaChorusTreeFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos base) {
        int height = 26 + random.nextInt(6);

        // Trunk: 5x5 with rounded corners at the bottom, narrowing to 3x3.
        for (int y = 0; y < height; y++) {
            int r = y < 8 ? 2 : 1;
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if (r == 2 && Math.abs(x) == 2 && Math.abs(z) == 2) continue;
                    log(level, base.offset(x, y, z), Direction.Axis.Y);
                }
            }
        }

        // One great branch in each direction.
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos pos = base.above(height - 2 - random.nextInt(7)).relative(dir);
            int length = 9 + random.nextInt(3);
            for (int i = 1; i <= length; i++) {
                pos = pos.relative(dir);
                if (i % 2 == 0) pos = pos.above();
                log(level, pos, dir.getAxis());
                log(level, pos.below(), dir.getAxis());
                if (i < length / 2) log(level, pos.relative(dir.getClockWise()), dir.getAxis());
            }
            int hang = 3 + random.nextInt(4);
            for (int i = 2; i < 2 + hang; i++) root(level, pos.below(i));
            int radius = 4 + random.nextInt(2);
            sphere(level, random, pos.below(1 + hang + radius), radius);
        }
        sphere(level, random, base.above(height + 2), 4); // crown

        // Roots that wander down into the island.
        for (int i = 0; i < 12; i++) {
            BlockPos pos = base.offset(random.nextInt(5) - 2, -1, random.nextInt(5) - 2);
            int length = 6 + random.nextInt(10);
            for (int n = 0; n < length; n++) {
                root(level, pos);
                pos = random.nextInt(3) == 0
                        ? pos.relative(Direction.Plane.HORIZONTAL.getRandomDirection(random)) : pos.below();
            }
        }
        return true;
    }

    private void log(WorldGenLevel level, BlockPos pos, Direction.Axis axis) {
        level.setBlock(pos, ModItems.CHORUS_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis), 2);
    }

    /** Roots replace air and island material, never the tree itself. */
    private void root(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.is(ModItems.VOID_SLUDGE) || state.is(Blocks.END_STONE)) {
            level.setBlock(pos, ModItems.CHORUS_ROOTS.defaultBlockState(), 2);
        }
    }

    private void sphere(WorldGenLevel level, RandomSource random, BlockPos center, int radius) {
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            if (pos.distSqr(center) > (radius + 0.4) * (radius + 0.4)) continue;
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !state.is(ModItems.CHORUS_ROOTS)) continue;
            Block block = random.nextFloat() < 0.05F
                    ? ModItems.BUDDING_CHORUS_WART_BLOCK : ModItems.CHORUS_WART_BLOCK;
            level.setBlock(pos, block.defaultBlockState(), 2);
        }
    }
}
