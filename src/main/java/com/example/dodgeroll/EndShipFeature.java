package com.example.dodgeroll;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/** A lone End Ship, using the vanilla template with its loot, Shulkers and Elytra. */
public record EndShipFeature() implements Feature {
    static final MapCodec<EndShipFeature> CODEC = MapCodec.unit(new EndShipFeature());
    private static final int CHANCE = 1200; // chunks

    @Override
    public MapCodec<EndShipFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        // World generation passes the chunk's bottom corner; /place always builds.
        boolean generating = origin.getY() == level.getMinY()
                && (origin.getX() & 15) == 0 && (origin.getZ() & 15) == 0;
        BlockPos start = origin;
        if (generating) {
            if (random.nextInt(CHANCE) != 0) return false;
            // The ship is 13 x 29, so this keeps it within the chunks we may write to.
            start = new BlockPos(origin.getX() + 2, 120 + random.nextInt(50), origin.getZ() - 6);
        }

        ServerLevel server = level.getLevel();
        StructureTemplate ship = server.getStructureTemplateManager()
                .getOrCreate(Identifier.withDefaultNamespace("end_city/ship"));
        StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true);
        ship.placeInWorld(level, start, start, settings, random, 2);

        // The template marks where the loot, guards and Elytra go.
        for (StructureTemplate.StructureBlockInfo marker : ship.filterBlocks(start, settings, Blocks.STRUCTURE_BLOCK)) {
            if (marker.nbt() == null) continue;
            String name = marker.nbt().getStringOr("metadata", "");
            BlockPos pos = marker.pos();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);

            if (name.startsWith("Chest")) {
                if (level.getBlockEntity(pos.below()) instanceof RandomizableContainer chest) {
                    chest.setLootTable(BuiltInLootTables.END_CITY_TREASURE, random.nextLong());
                }
            } else if (name.startsWith("Sentry")) {
                Entity shulker = BuiltInRegistries.ENTITY_TYPE
                        .getValue(Identifier.withDefaultNamespace("shulker"))
                        .create(server, EntitySpawnReason.STRUCTURE);
                if (shulker != null) {
                    shulker.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                    level.addFreshEntity(shulker);
                }
            } else if (name.startsWith("Elytra")) {
                ItemFrame frame = new ItemFrame(server, pos, Direction.SOUTH);
                frame.setItem(new ItemStack(Items.ELYTRA), false);
                level.addFreshEntity(frame);
            }
        }
        return true;
    }
}
