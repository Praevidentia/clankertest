package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.phys.Vec3;

/** Totem pole generation and the curse for breaking one. */
final class TotemPoles {
    /** Saved with each chunk: the positions of the original totem blocks. */
    static final AttachmentType<List<Long>> CURSED =
            AttachmentRegistry.createPersistent(DodgeRoll.id("totem_blocks"), Codec.LONG.listOf());
    private static final int CURSE_TICKS = 2 * 60 * 20;

    static void register() {
        Registry.register(BuiltInRegistries.FEATURE_TYPE, DodgeRoll.id("totem_pole"), TotemPoleFeature.CODEC);
        BiomeModifications.addFeature(BiomeSelectors.includeByKey(
                        Biomes.FOREST, Biomes.FLOWER_FOREST, Biomes.PLAINS,
                        Biomes.BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.DARK_FOREST,
                        Biomes.TAIGA, Biomes.SNOWY_TAIGA, Biomes.GROVE,
                        Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA,
                        Biomes.JUNGLE, Biomes.SPARSE_JUNGLE, Biomes.BAMBOO_JUNGLE),
                GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
                ResourceKey.create(Registries.PLACED_FEATURE, DodgeRoll.id("totem_pole")));

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer breaker)) return;
            ChunkAccess chunk = server.getChunk(pos);
            List<Long> cursed = chunk.getAttachedOrElse(CURSED, List.of());
            if (!cursed.contains(pos.asLong())) return;

            // Forget this block, so a replacement put here isn't cursed.
            List<Long> rest = new ArrayList<>(cursed);
            rest.remove(Long.valueOf(pos.asLong()));
            chunk.setAttached(CURSED, rest);

            breaker.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, CURSE_TICKS));
            breaker.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, CURSE_TICKS));
            breaker.addEffect(new MobEffectInstance(MobEffects.NAUSEA, CURSE_TICKS));
            FinisherEffects.sound(server, Vec3.atCenterOf(pos), "block.bell.use", 0.1F);
        });
    }
}
