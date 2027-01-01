package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.TheEndBiomes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;

/** The End Wastelands biome and the island features. */
final class Wastelands {
    static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, DodgeRoll.id("end_wastelands"));

    static void register() {
        feature("floating_island", FloatingIslandFeature.CODEC);
        feature("wastelands", WastelandsFeature.CODEC);

        feature("mega_chorus_tree", MegaChorusTreeFeature.CODEC);
        feature("obsidian_chunk", ObsidianChunkFeature.CODEC);
        WastelandsEvents.register();
        feature("fantastical_terrain", FantasticalTerrainFeature.CODEC);
        add("fantastical_terrain", GenerationStep.Decoration.RAW_GENERATION, BiomeSelectors.all());
        feature("meteor_strike", MeteorStrikeFeature.CODEC);
        add("meteor_strike", GenerationStep.Decoration.TOP_LAYER_MODIFICATION, BiomeSelectors.all());
        feature("sapphire_ore", SapphireOreFeature.CODEC);
        feature("end_ship", EndShipFeature.CODEC);
        add("end_ship", GenerationStep.Decoration.SURFACE_STRUCTURES, BiomeSelectors.includeByKey(Biomes.THE_END,
                Biomes.END_HIGHLANDS, Biomes.END_MIDLANDS, Biomes.END_BARRENS, Biomes.SMALL_END_ISLANDS, BIOME));

        // Highlands weight compared with vanilla's 1.0; its edges and barrens stay wasteland too.
        TheEndBiomes.addHighlandsBiome(BIOME, 1.5);
        TheEndBiomes.addMidlandsBiome(BIOME, BIOME, 1.0);
        TheEndBiomes.addBarrensBiome(BIOME, BIOME, 1.0);

        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOME), MobCategory.MONSTER,
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("endermite")), 10, 1, 3);

        add("floating_island", GenerationStep.Decoration.RAW_GENERATION, BiomeSelectors.includeByKey(
                Biomes.END_HIGHLANDS, Biomes.END_MIDLANDS, Biomes.END_BARRENS, Biomes.SMALL_END_ISLANDS, BIOME));
        add("obsidian_chunk", GenerationStep.Decoration.RAW_GENERATION, BiomeSelectors.includeByKey(
                Biomes.END_HIGHLANDS, Biomes.END_MIDLANDS, Biomes.END_BARRENS, Biomes.SMALL_END_ISLANDS, BIOME));
        add("wastelands", GenerationStep.Decoration.TOP_LAYER_MODIFICATION, BiomeSelectors.includeByKey(BIOME));
    }

    private static void feature(String name, MapCodec<? extends Feature> codec) {
        Registry.register(BuiltInRegistries.FEATURE_TYPE, DodgeRoll.id(name), codec);
    }

    private static void add(String name, GenerationStep.Decoration step,
            java.util.function.Predicate<net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext> biomes) {
        BiomeModifications.addFeature(biomes, step,
                ResourceKey.create(Registries.PLACED_FEATURE, DodgeRoll.id(name)));
    }
}
