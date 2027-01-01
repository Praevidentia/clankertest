package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/** A wide crater studded with ore, with a meteorite in the middle. Stays within 16 blocks of its center. */
public record MeteorStrikeFeature() implements Feature {
    static final MapCodec<MeteorStrikeFeature> CODEC = MapCodec.unit(new MeteorStrikeFeature());
    private static final int CHANCE = 400; // chunks
    private static final float BLASTED_CHANCE = 0.25F;

    @Override
    public MapCodec<MeteorStrikeFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        boolean generating = origin.getY() == level.getMinY()
                && (origin.getX() & 15) == 0 && (origin.getZ() & 15) == 0;
        int cx = origin.getX(), cz = origin.getZ();
        if (generating) {
            if (random.nextInt(CHANCE) != 0) return false;
            cx += 8;
            cz += 8;
        }
        Holder<Biome> biome = level.getBiome(new BlockPos(cx, 64, cz));
        boolean nether = biome.is(BiomeTags.IS_NETHER);
        int groundY = ground(level, cx, cz, nether);
        if (groundY <= level.getMinY() + 20) return false; // void, or nothing to hit

        int radius = 12 + random.nextInt(4);
        int depth = 6 + random.nextInt(3);
        boolean underwater = level.getBlockState(new BlockPos(cx, groundY + 1, cz)).is(Blocks.WATER);
        BlockState empty = (underwater ? Blocks.WATER : Blocks.AIR).defaultBlockState();

        // Dig the bowl.
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz) / radius;
                if (d > 1) continue;
                int x = cx + dx, z = cz + dz;
                int surface = ground(level, x, z, nether);
                if (surface <= level.getMinY() + 1) continue;
                int floor = groundY - (int) Math.round(depth * (1 - d * d));
                // Clear the ground, and any trees standing on it.
                for (int y = floor + 1; y <= Math.max(surface, groundY) + (nether ? 6 : 18); y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!state.isAir() && !state.is(Blocks.BEDROCK) && !state.is(Blocks.WATER)) {
                        level.setBlock(pos, y <= groundY || !underwater ? empty : Blocks.WATER.defaultBlockState(), 2);
                    }
                }
                // Scorched rock lining.
                for (int y = Math.min(floor, surface); y > Math.min(floor, surface) - 2; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.getBlockState(pos).isAir()) level.setBlock(pos, lining(biome, random), 2);
                }
            }
        }

        veins(level, random, biome, cx, cz, groundY, radius, depth);
        // Some strikes were already blasted apart: no rubies, just what the miners left behind.
        boolean blasted = random.nextFloat() < BLASTED_CHANCE;
        meteor(level, random, new BlockPos(cx, groundY - depth + 2, cz), blasted);
        if (blasted) leftovers(level, random, cx, cz, radius, nether);
        return true;
    }

    /** The top solid block of the terrain, ignoring trees and water. */
    private int ground(WorldGenLevel level, int x, int z, boolean nether) {
        if (nether) { // the heightmap would give the bedrock roof
            for (int y = 100; y > 8; y--) {
                if (!level.getBlockState(new BlockPos(x, y, z)).isAir()
                        && level.getBlockState(new BlockPos(x, y + 1, z)).isAir()) return y;
            }
            return level.getMinY();
        }
        int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
        while (y > level.getMinY()) {
            BlockState state = level.getBlockState(new BlockPos(x, y, z));
            boolean plant = state.isAir() || state.canBeReplaced()
                    || state.getBlock().getDescriptionId().endsWith("leaves")
                    || state.getBlock().getDescriptionId().endsWith("log");
            if (!plant) break;
            y--;
        }
        return y;
    }

    private BlockState lining(Holder<Biome> biome, RandomSource random) {
        int roll = random.nextInt(10);
        if (biome.is(BiomeTags.IS_NETHER)) {
            return (roll < 5 ? Blocks.NETHERRACK : roll < 8 ? Blocks.BLACKSTONE : Blocks.MAGMA_BLOCK).defaultBlockState();
        }
        if (biome.is(BiomeTags.IS_END)) return Blocks.END_STONE.defaultBlockState();
        return (roll < 5 ? Blocks.STONE : roll < 8 ? Blocks.TUFF : Blocks.COBBLESTONE).defaultBlockState();
    }

    /** Which ores the impact exposes in each kind of biome. */
    private Block[] ores(Holder<Biome> biome) {
        if (biome.is(BiomeTags.IS_NETHER)) return new Block[] {Blocks.NETHER_QUARTZ_ORE, Blocks.NETHER_GOLD_ORE};
        if (biome.is(BiomeTags.IS_END)) return new Block[] {ModItems.VOID_CRYSTAL_ORE};
        if (biome.is(BiomeTags.IS_JUNGLE)) return new Block[] {Blocks.EMERALD_ORE};
        if (biome.is(BiomeTags.IS_BADLANDS) || biome.is(Biomes.DESERT)) return new Block[] {Blocks.GOLD_ORE};
        if (biome.is(BiomeTags.IS_MOUNTAIN)) return new Block[] {Blocks.IRON_ORE, Blocks.IRON_ORE, Blocks.DIAMOND_ORE};
        if (biome.is(BiomeTags.IS_FOREST)) return new Block[] {Blocks.COAL_ORE, Blocks.COPPER_ORE};
        if (biome.is(BiomeTags.IS_TAIGA) || biome.is(Biomes.SNOWY_PLAINS)) {
            return new Block[] {Blocks.IRON_ORE, Blocks.LAPIS_ORE};
        }
        if (biome.is(BiomeTags.IS_OCEAN)) return new Block[] {Blocks.COPPER_ORE, Blocks.LAPIS_ORE};
        if (biome.is(BiomeTags.IS_SAVANNA)) return new Block[] {Blocks.COPPER_ORE, Blocks.GOLD_ORE};
        if (biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP) || biome.is(Biomes.MUSHROOM_FIELDS)) {
            return new Block[] {Blocks.REDSTONE_ORE, Blocks.COAL_ORE};
        }
        return new Block[] {Blocks.IRON_ORE, Blocks.COAL_ORE};
    }

    private void veins(WorldGenLevel level, RandomSource random, Holder<Biome> biome,
            int cx, int cz, int groundY, int radius, int depth) {
        Block[] ores = ores(biome);
        int count = 18 + random.nextInt(8);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double d = 0.25 + random.nextDouble() * 0.65;
            BlockPos pos = new BlockPos(cx + (int) (Math.cos(angle) * d * radius),
                    groundY - (int) Math.round(depth * (1 - d * d)),
                    cz + (int) (Math.sin(angle) * d * radius));
            Block ore = ores[random.nextInt(ores.length)];
            int size = 3 + random.nextInt(ore == Blocks.DIAMOND_ORE ? 2 : 5);
            for (int n = 0; n < size; n++) {
                // Only the vein's first few steps wander, so it stays close to where it began.
                BlockState state = level.getBlockState(pos);
                if (!state.isAir() && !state.is(Blocks.WATER) && !state.is(Blocks.BEDROCK)) {
                    level.setBlock(pos, ore.defaultBlockState(), 2);
                }
                pos = pos.relative(Direction.getRandom(random));
            }
        }
    }

    /** TNT piles and supply barrels around the crater, and sometimes a dud inside it. */
    private void leftovers(WorldGenLevel level, RandomSource random, int cx, int cz, int radius, boolean nether) {
        int piles = 2 + random.nextInt(2);
        for (int i = 0; i < piles; i++) {
            BlockPos pos = around(level, random, cx, cz, radius * 0.9, nether);
            if (pos == null) continue;
            level.setBlock(pos, Blocks.TNT.defaultBlockState(), 2);
            if (random.nextBoolean()) level.setBlock(pos.east(), Blocks.TNT.defaultBlockState(), 2);
            if (random.nextBoolean()) level.setBlock(pos.above(), Blocks.TNT.defaultBlockState(), 2);
        }
        int barrels = 2 + random.nextInt(2);
        for (int i = 0; i < barrels; i++) {
            BlockPos pos = around(level, random, cx, cz, radius * 0.85, nether);
            if (pos == null) continue;
            level.setBlock(pos, Blocks.BARREL.defaultBlockState(), 2);
            if (level.getBlockEntity(pos) instanceof Container barrel) {
                stock(barrel, random, Items.GUNPOWDER, 3, 8);
                stock(barrel, random, Items.SAND, 4, 12);
                stock(barrel, random, Items.FLINT, 1, 4);
                stock(barrel, random, Items.IRON_NUGGET, 3, 9);
            }
        }
        if (random.nextBoolean()) {
            BlockPos pos = around(level, random, cx, cz, radius * 0.5, nether);
            if (pos != null) level.setBlock(pos, Blocks.TNT.defaultBlockState(), 2);
        }
    }

    /** A spot on the ground at this distance from the center. */
    private BlockPos around(WorldGenLevel level, RandomSource random, int cx, int cz, double distance,
            boolean nether) {
        double angle = random.nextDouble() * Math.PI * 2;
        int x = cx + (int) Math.round(Math.cos(angle) * Math.min(distance, 14));
        int z = cz + (int) Math.round(Math.sin(angle) * Math.min(distance, 14));
        int y = ground(level, x, z, nether);
        return y <= level.getMinY() + 1 ? null : new BlockPos(x, y + 1, z);
    }

    private void stock(Container barrel, RandomSource random, Item item, int min, int max) {
        int slot = random.nextInt(barrel.getContainerSize());
        while (!barrel.getItem(slot).isEmpty()) slot = (slot + 1) % barrel.getContainerSize();
        barrel.setItem(slot, new ItemStack(item, min + random.nextInt(max - min + 1)));
    }

    private void meteor(WorldGenLevel level, RandomSource random, BlockPos center, boolean blasted) {
        double radius = 3.5 + random.nextDouble();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -5, -5), center.offset(5, 5, 5))) {
            if (Math.sqrt(pos.distSqr(center)) > radius + random.nextDouble() * 0.7) continue;
            if (blasted && random.nextFloat() < 0.65F) continue; // only scattered chunks remain
            level.setBlock(pos, ModItems.METEORITE.defaultBlockState(), 2);
        }
        if (blasted) return;
        // A few ruby deposits hidden near the core.
        int rubies = 3 + random.nextInt(3);
        for (int i = 0; i < rubies; i++) {
            BlockPos pos = center.offset(random.nextInt(3) - 1, random.nextInt(3) - 1, random.nextInt(3) - 1);
            level.setBlock(pos, ModItems.UNREFINED_RUBY_BLOCK.defaultBlockState(), 2);
        }
    }
}
