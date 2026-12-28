package com.example.dodgeroll;

import java.util.function.Function;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class ModItems {
    public static final Item PARIUM = register("parium", Item::new, new Item.Properties());

    // Netherite sword damage (3.0) with the netherite axe's attack speed (-3.0).
    public static final Item PARIUM_SWORD = register("parium_sword", Item::new,
            new Item.Properties().sword(ToolMaterial.NETHERITE, 3.0F, -3.0F).durability(250).fireResistant());

    public static final Block PARIUM_BLOCK = registerBlock("parium_block");

    private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, DodgeRoll.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
    }

    private static Block registerBlock(String name) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, DodgeRoll.id(name));
        Block block = Registry.register(BuiltInRegistries.BLOCK, key, new Block(BlockBehaviour.Properties.of()
                .setId(key).strength(5.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
        register(name, props -> new BlockItem(block, props), new Item.Properties().useBlockDescriptionPrefix());
        return block;
    }

    public static final Block CHORUS_LOG = registerWood("chorus_log", RotatedPillarBlock::new);
    public static final Block CHORUS_PLANKS = registerWood("chorus_planks", Block::new);

    private static Block registerWood(String name, Function<BlockBehaviour.Properties, Block> factory) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, DodgeRoll.id(name));
        Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(
                BlockBehaviour.Properties.of().setId(key).strength(2.0F, 3.0F).sound(SoundType.WOOD)));
        register(name, props -> new BlockItem(block, props), new Item.Properties().useBlockDescriptionPrefix());
        return block;
    }

    static void register() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS)
                .register(tab -> {
                    tab.accept(CHORUS_LOG);
                    tab.accept(CHORUS_PLANKS);
                });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS)
                .register(tab -> tab.accept(PARIUM_BLOCK));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
                .register(tab -> tab.accept(PARIUM));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT)
                .register(tab -> tab.accept(PARIUM_SWORD));
    }
}
