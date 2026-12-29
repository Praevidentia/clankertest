package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/** A leafless, branching tree of Chorus Logs. */
public record ChorusTreeFeature() implements Feature {
    private static final int CHANCE = 3; // about one tree per 3 chunks
    private static final MapCodec<ChorusTreeFeature> CODEC = MapCodec.unit(new ChorusTreeFeature());

    @Override
    public MapCodec<ChorusTreeFeature> codec() {
        return CODEC;
    }

    static void register() {
        Registry.register(BuiltInRegistries.FEATURE_TYPE, DodgeRoll.id("chorus_tree"), CODEC);
        BiomeModifications.addFeature(
                BiomeSelectors.includeByKey(Biomes.END_HIGHLANDS, Biomes.END_MIDLANDS),
                GenerationStep.Decoration.VEGETAL_DECORATION,
                ResourceKey.create(Registries.PLACED_FEATURE, DodgeRoll.id("chorus_tree")));
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        BlockPos base = origin;
        // World generation passes the chunk's bottom corner: pick a spot on the surface.
        // Anywhere else (such as /place) grows the tree right there.
        if (origin.getY() == level.getMinY() && (origin.getX() & 15) == 0 && (origin.getZ() & 15) == 0) {
            if (random.nextInt(CHANCE) != 0) return false;
            int x = origin.getX() + random.nextInt(16);
            int z = origin.getZ() + random.nextInt(16);
            base = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
        }
        boolean soil = level.getBlockState(base.below()).is(Blocks.END_STONE)
                || level.getBlockState(base.below()).is(ModItems.VOID_SLUDGE);
        if (!soil || !level.isEmptyBlock(base)) return false;

        BlockPos top = grow(level, base, Direction.UP, 3 + random.nextInt(3));
        branch(level, random, top, 2);
        return true;
    }

    private void branch(WorldGenLevel level, RandomSource random, BlockPos from, int depth) {
        if (depth == 0) return;
        int count = depth == 2 ? 2 + random.nextInt(2) : random.nextInt(3);
        Direction dir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        for (int i = 0; i < count; i++, dir = dir.getClockWise()) {
            BlockPos elbow = grow(level, from.relative(dir), dir, 1 + random.nextInt(depth));
            // grow() returns the last log, so start the upward part just above it.
            BlockPos end = grow(level, elbow.above(), Direction.UP, 1 + random.nextInt(3));
            branch(level, random, end, depth - 1);
        }
    }

    /** Places up to length logs in a line and returns the last position reached. */
    private BlockPos grow(WorldGenLevel level, BlockPos start, Direction dir, int length) {
        BlockPos last = start.relative(dir.getOpposite());
        for (int i = 0; i < length; i++) {
            BlockPos pos = start.relative(dir, i);
            if (!level.isEmptyBlock(pos)) break;
            level.setBlock(pos, ModItems.CHORUS_LOG.defaultBlockState()
                    .setValue(RotatedPillarBlock.AXIS, dir.getAxis()), 2);
            last = pos;
        }
        return last;
    }
}
