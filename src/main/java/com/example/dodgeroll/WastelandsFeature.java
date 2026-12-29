package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Turns the islands to Void Sludge and decorates them. Runs once per chunk, after everything else. */
public record WastelandsFeature() implements Feature {
    static final MapCodec<WastelandsFeature> CODEC = MapCodec.unit(new WastelandsFeature());
    private static final int MEGA_TREE_CHANCE = 100; // chunks
    private static final int END_STONE_LAYERS = 2; // left at the very bottom of each island

    @Override
    public MapCodec<WastelandsFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        int minX = origin.getX() & ~15;
        int minZ = origin.getZ() & ~15;
        coverInSludge(level, minX, minZ);

        // Rarely, a single Mega Chorus Tree takes the middle of a chunk.
        if (random.nextInt(MEGA_TREE_CHANCE) == 0) {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int y = level.getMinY() + 130; y > level.getMinY(); y--) {
                if (level.isEmptyBlock(pos.set(minX + 8, y, minZ + 8))) continue;
                if (onSludge(level, pos.above())) {
                    return new MegaChorusTreeFeature().place(level, generator, random, pos.above().immutable());
                }
                break;
            }
        }

        if (random.nextFloat() < 0.75F) boulder(level, random, surface(level, random, minX, minZ));
        for (int i = 0; i < 3; i++) {
            BlockPos base = surface(level, random, minX, minZ);
            if (base != null) new ChorusTreeFeature().place(level, generator, random, base);
        }
        if (random.nextFloat() < 0.2F) chorusPlant(level, random, surface(level, random, minX, minZ));
        for (int i = 0; i < 2; i++) spikes(level, random, surface(level, random, minX, minZ));
        return true;
    }

    private void coverInSludge(WorldGenLevel level, int minX, int minZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                if (!level.getBiome(pos.set(x, 64, z)).is(Wastelands.BIOME)) continue;
                int run = 0;
                for (int y = level.getMinY(); y < level.getMinY() + 180; y++) {
                    boolean stone = level.getBlockState(pos.set(x, y, z)).is(Blocks.END_STONE);
                    run = stone ? run + 1 : 0;
                    if (run > END_STONE_LAYERS) level.setBlock(pos, ModItems.VOID_SLUDGE.defaultBlockState(), 2);
                }
            }
        }
    }

    /** A free spot on top of the sludge, or null if none turns up. */
    private BlockPos surface(WorldGenLevel level, RandomSource random, int minX, int minZ) {
        // Much of a chunk can be void, so try several columns.
        for (int attempt = 0; attempt < 16; attempt++) {
            int x = minX + random.nextInt(16);
            int z = minZ + random.nextInt(16);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            // Look down from the sky for the first block.
            for (int y = level.getMinY() + 180; y > level.getMinY(); y--) {
                if (level.isEmptyBlock(pos.set(x, y, z))) continue;
                BlockPos above = pos.above();
                if (onSludge(level, above)) return above;
                break;
            }
        }
        return null;
    }

    private boolean onSludge(WorldGenLevel level, BlockPos pos) {
        return level.isEmptyBlock(pos) && level.getBlockState(pos.below()).is(ModItems.VOID_SLUDGE)
                && level.getBiome(pos).is(Wastelands.BIOME);
    }

    private void boulder(WorldGenLevel level, RandomSource random, BlockPos center) {
        if (center == null) return;
        double radius = 2 + random.nextDouble() * 2;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-4, -3, -4), center.offset(4, 4, 4))) {
            if (Math.sqrt(pos.distSqr(center)) > radius + random.nextDouble() * 0.6) continue;
            if (level.isEmptyBlock(pos) || level.getBlockState(pos).is(ModItems.VOID_SLUDGE)) {
                boolean rich = random.nextFloat() < 0.15F;
                level.setBlock(pos, (rich ? ModItems.RICH_GRIMSLATE : ModItems.GRIMSLATE).defaultBlockState(), 2);
            }
        }
    }

    private void chorusPlant(WorldGenLevel level, RandomSource random, BlockPos base) {
        if (base == null) return;
        // Chorus plants need End Stone to stay alive.
        level.setBlock(base.below(), Blocks.END_STONE.defaultBlockState(), 2);
        ChorusFlowerBlock.generatePlant(level, base, random, 8);
    }

    private void spikes(WorldGenLevel level, RandomSource random, BlockPos center) {
        if (center == null) return;
        int tries = 6 + random.nextInt(8);
        for (int i = 0; i < tries; i++) {
            BlockPos pos = center.offset(random.nextInt(5) - 2, random.nextInt(3) - 1, random.nextInt(5) - 2);
            if (onSludge(level, pos)) level.setBlock(pos, ModItems.SLUDGE_SPIKES.defaultBlockState(), 2);
        }
    }
}
