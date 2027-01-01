package com.example.dodgeroll;

import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Every kind of fairy circle: where it grows, its two plants and what it gives. */
record FairyCircle(List<ResourceKey<Biome>> biomes, Block first, Block second,
        Holder<MobEffect> effect, int seconds, int amplifier) {

    /** Ring positions around the center, in order, so the two plants alternate. */
    static final int[][] RING = {{0, -3}, {2, -2}, {3, 0}, {2, 2}, {0, 3}, {-2, 2}, {-3, 0}, {-2, -2}};

    static List<FairyCircle> all() {
        List<ResourceKey<Biome>> forest = List.of(Biomes.FOREST);
        List<ResourceKey<Biome>> flower = List.of(Biomes.FLOWER_FOREST);
        List<ResourceKey<Biome>> dark = List.of(Biomes.DARK_FOREST);
        List<ResourceKey<Biome>> birch = List.of(Biomes.BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST);
        List<ResourceKey<Biome>> meadow = List.of(Biomes.MEADOW);
        return List.of(
                new FairyCircle(forest, Blocks.LILAC, Blocks.PEONY, MobEffects.REGENERATION, 5, 1),
                new FairyCircle(forest, Blocks.LILY_OF_THE_VALLEY, Blocks.ROSE_BUSH, MobEffects.HEALTH_BOOST, 30, 1),
                new FairyCircle(flower, Blocks.ORANGE_TULIP, Blocks.WHITE_TULIP, MobEffects.FIRE_RESISTANCE, 15, 0),
                new FairyCircle(flower, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, MobEffects.NIGHT_VISION, 10, 0),
                new FairyCircle(dark, Blocks.LEAF_LITTER, Blocks.SHORT_GRASS, MobEffects.SATURATION, 5, 1),
                new FairyCircle(dark, Blocks.LEAF_LITTER, Blocks.ROSE_BUSH, MobEffects.STRENGTH, 15, 0),
                new FairyCircle(birch, Blocks.WILDFLOWERS, Blocks.BUSH, MobEffects.JUMP_BOOST, 10, 0),
                new FairyCircle(birch, Blocks.WILDFLOWERS, Blocks.LILAC, MobEffects.SPEED, 10, 0),
                new FairyCircle(meadow, Blocks.CORNFLOWER, Blocks.POPPY, MobEffects.WATER_BREATHING, 15, 0),
                new FairyCircle(meadow, Blocks.DANDELION, Blocks.ALLIUM, MobEffects.SLOW_FALLING, 30, 0));
    }
}
