package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * Reshapes the Overworld in "Fantastical" worlds: sheer cliffs with ridges and overhangs,
 * land bridges and floating islands. Only touches its own chunk, and every height comes from
 * the world seed and position, so neighboring chunks always line up.
 */
public record FantasticalTerrainFeature() implements Feature {
    static final MapCodec<FantasticalTerrainFeature> CODEC = MapCodec.unit(new FantasticalTerrainFeature());

    // The world type adds this otherwise unused dimension, which is how we recognize it.
    private static final ResourceKey<LevelStem> MARKER =
            ResourceKey.create(Registries.LEVEL_STEM, DodgeRoll.id("fantastical_marker"));

    private static final double CLIFF_EDGE = 0.12;   // lower = more cliffs
    private static final double SECOND_TIER = 0.36;

    @Override
    public MapCodec<FantasticalTerrainFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        ServerLevel server = level.getLevel();
        if (server.dimension() != Level.OVERWORLD || server.getServer().registryAccess()
                .lookupOrThrow(Registries.LEVEL_STEM).get(MARKER).isEmpty()) {
            return false;
        }
        long seed = level.getSeed();
        int minX = origin.getX() & ~15;
        int minZ = origin.getZ() & ~15;
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                column(level, seed, x, z);
            }
        }
        return true;
    }

    private void column(WorldGenLevel level, long seed, int x, int z) {
        // The ground, ignoring anything a neighboring chunk has already grown here.
        int surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, surface, z);
        while (surface > level.getMinY() + 5 && !isGround(level.getBlockState(pos.setY(surface)))) surface--;
        BlockState top = level.getBlockState(pos.setY(surface));
        BlockState filler = level.getBlockState(pos.setY(surface - 2));
        if (!isGround(filler)) filler = Blocks.STONE.defaultBlockState();

        // A little fine noise on the outline gives the cliff faces their ridges.
        double mask = fbm(seed, x / 130.0, z / 130.0) + 0.09 * noise(seed + 1, x / 11.0, z / 11.0);
        double ridge = 1 - Math.abs(fbm(seed + 2, x / 55.0, z / 55.0));
        int height = 18 + (int) (ridge * ridge * 24);

        if (mask > CLIFF_EDGE) {
            // A straight step up, so the cliff doesn't slope into the land around it.
            if (mask > SECOND_TIER) height += 16;
            for (int y = surface - 2; y <= surface + height; y++) {
                int below = surface + height - y;
                BlockState state = below == 0 ? top : below < 4 ? filler : rock(seed, x, y, z);
                level.setBlock(pos.setY(y), state, 2);
            }
        } else {
            // Beta-style ledges jutting out from the cliff faces.
            if (mask > CLIFF_EDGE - 0.07) {
                for (int y = surface + height / 2; y <= surface + height; y++) {
                    if (noise3(seed + 3, x / 9.0, y / 6.0, z / 9.0) > 0.3 && level.isEmptyBlock(pos.setY(y))) {
                        level.setBlock(pos, y == surface + height ? top : rock(seed, x, y, z), 2);
                    }
                }
            }
            // Thin strips of land that span the gaps between cliffs.
            if (mask > CLIFF_EDGE - 0.22 && Math.abs(fbm(seed + 4, x / 85.0, z / 85.0)) < 0.028) {
                int deck = level.getSeaLevel() + 36 + (int) (noise(seed + 5, x / 70.0, z / 70.0) * 7);
                if (deck > surface + 8) {
                    int thickness = 3 + (int) (Math.abs(noise(seed + 6, x / 7.0, z / 7.0)) * 4);
                    land(level, pos, deck, thickness, top, filler, seed, x, z);
                }
            }
        }

        double island = fbm(seed + 7, x / 60.0, z / 60.0);
        if (island > 0.38) {
            double strength = island - 0.38;
            int deck = 172 + (int) (noise(seed + 8, x / 160.0, z / 160.0) * 20 + noise(seed + 9, x / 18.0, z / 18.0) * 3);
            // Deeper toward the middle, which makes a ragged cone underneath.
            int thickness = 2 + (int) (strength * 55 + Math.abs(noise(seed + 10, x / 6.0, z / 6.0)) * 5);
            land(level, pos, deck, thickness, top, filler, seed, x, z);
        }
    }

    private void land(WorldGenLevel level, BlockPos.MutableBlockPos pos, int deck, int thickness,
            BlockState top, BlockState filler, long seed, int x, int z) {
        for (int below = 0; below < thickness; below++) {
            pos.setY(deck - below);
            if (!level.isEmptyBlock(pos)) continue;
            level.setBlock(pos, below == 0 ? top : below < 4 ? filler : rock(seed, x, deck - below, z), 2);
        }
    }

    /** Stone with uneven bands, so tall faces read as layered ridges. */
    private BlockState rock(long seed, int x, int y, int z) {
        int band = Math.floorMod(y + (int) (noise(seed + 11, x / 23.0, z / 23.0) * 5), 13);
        return (band < 2 ? Blocks.ANDESITE : band == 7 ? Blocks.TUFF : Blocks.STONE).defaultBlockState();
    }

    private boolean isGround(BlockState state) {
        String id = state.getBlock().getDescriptionId();
        return !state.isAir() && !state.canBeReplaced() && state.getFluidState().isEmpty()
                && !id.endsWith("leaves") && !id.endsWith("log") && !id.contains("mushroom")
                && !id.endsWith("bamboo") && !id.endsWith("cactus");
    }

    // ---- smooth noise, roughly -1 to 1 ----

    private static double value(long seed, int x, int y, int z) {
        long h = seed + x * 341873128712L + y * 42317861L + z * 132897987541L;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53 * 2 - 1;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    private static double noise3(long seed, double x, double y, double z) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double tx = smooth(x - xi), ty = smooth(y - yi), tz = smooth(z - zi);
        return lerp(ty,
                lerp(tz, lerp(tx, value(seed, xi, yi, zi), value(seed, xi + 1, yi, zi)),
                        lerp(tx, value(seed, xi, yi, zi + 1), value(seed, xi + 1, yi, zi + 1))),
                lerp(tz, lerp(tx, value(seed, xi, yi + 1, zi), value(seed, xi + 1, yi + 1, zi)),
                        lerp(tx, value(seed, xi, yi + 1, zi + 1), value(seed, xi + 1, yi + 1, zi + 1))));
    }

    private static double noise(long seed, double x, double z) {
        return noise3(seed, x, 0, z);
    }

    /** Three layers of noise for a more natural outline. */
    private static double fbm(long seed, double x, double z) {
        return (noise(seed, x, z) + 0.5 * noise(seed + 101, x * 2, z * 2)
                + 0.25 * noise(seed + 202, x * 4, z * 4)) / 1.4;
    }
}
