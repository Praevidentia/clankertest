package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Places the totem pole that matches the biome's wood, and remembers which blocks are cursed. */
public record TotemPoleFeature() implements Feature {
    static final MapCodec<TotemPoleFeature> CODEC = MapCodec.unit(new TotemPoleFeature());
    private static final int CHANCE = 250; // chunks

    @Override
    public MapCodec<TotemPoleFeature> codec() {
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
        BlockPos ground = ground(level, x, z);
        if (ground == null) return false;
        String wood = wood(level, ground);
        if (wood == null) {
            if (generating) return false;
            wood = "oak"; // /place in any other biome
        }

        StructureTemplate pole = level.getLevel().getStructureTemplateManager()
                .getOrCreate(DodgeRoll.id(wood + "totempole"));
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(Rotation.getRandom(random)).setIgnoreEntities(true);
        // The base log sits at (2, 0, 0) in the template; put it on the ground.
        BlockPos start = ground.subtract(
                StructureTemplate.calculateRelativePosition(settings, new BlockPos(2, 0, 0)));
        BoundingBox box = pole.getBoundingBox(settings, start);

        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !state.canBeReplaced() && !state.getBlock().getDescriptionId().endsWith("leaves")) {
                return false; // something solid is in the way
            }
        }
        pole.placeInWorld(level, start, start, settings, random, 2);

        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockState(pos).isAir()) continue;
            ChunkAccess chunk = level.getChunk(pos);
            List<Long> cursed = new ArrayList<>(chunk.getAttachedOrElse(TotemPoles.CURSED, List.of()));
            cursed.add(pos.asLong());
            chunk.setAttached(TotemPoles.CURSED, cursed);
        }
        return true;
    }

    private BlockPos ground(WorldGenLevel level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        for (int y = top; y > top - 40; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState below = level.getBlockState(pos.below());
            if (below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.DIRT) || below.is(Blocks.PODZOL)
                    || below.is(Blocks.COARSE_DIRT)) {
                BlockState here = level.getBlockState(pos);
                return here.isAir() || here.canBeReplaced() ? pos : null;
            }
        }
        return null;
    }

    private String wood(WorldGenLevel level, BlockPos pos) {
        var biome = level.getBiome(pos);
        if (biome.is(Biomes.FOREST) || biome.is(Biomes.FLOWER_FOREST) || biome.is(Biomes.PLAINS)) return "oak";
        if (biome.is(Biomes.BIRCH_FOREST) || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)) return "birch";
        if (biome.is(Biomes.DARK_FOREST)) return "darkoak";
        if (biome.is(Biomes.TAIGA) || biome.is(Biomes.SNOWY_TAIGA) || biome.is(Biomes.GROVE)
                || biome.is(Biomes.OLD_GROWTH_PINE_TAIGA) || biome.is(Biomes.OLD_GROWTH_SPRUCE_TAIGA)) return "spruce";
        if (biome.is(Biomes.JUNGLE) || biome.is(Biomes.SPARSE_JUNGLE) || biome.is(Biomes.BAMBOO_JUNGLE)) return "jungle";
        return null;
    }
}
