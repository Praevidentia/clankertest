package com.example.dodgeroll;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.storage.loot.LootParams;

/** Sapphire ore, the gems, and helmets with a sapphire set into them. */
final class Sapphires {
    static final Item SAPPHIRE = item("sapphire", Item::new, new Item.Properties());
    static final Item REFINED = item("refined_sapphire", Item::new, new Item.Properties());
    static final Block ORE = ore("sapphire_ore", 3.0F, SoundType.STONE);
    static final Block DEEPSLATE_ORE = ore("deepslate_sapphire_ore", 4.5F, SoundType.DEEPSLATE);

    private static final List<Item> HELMETS = List.of(
            helmet("copper", ArmorMaterials.COPPER, new Item.Properties()),
            helmet("iron", ArmorMaterials.IRON, new Item.Properties()),
            helmet("golden", ArmorMaterials.GOLD, new Item.Properties()),
            helmet("diamond", ArmorMaterials.DIAMOND, new Item.Properties()),
            helmet("netherite", ArmorMaterials.NETHERITE, new Item.Properties().fireResistant()));

    private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, DodgeRoll.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
    }

    private static Block ore(String name, float hardness, SoundType sound) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, DodgeRoll.id(name));
        Block block = Registry.register(BuiltInRegistries.BLOCK, key, new Block(BlockBehaviour.Properties.of()
                .setId(key).strength(hardness, 3.0F).sound(sound).requiresCorrectToolForDrops()) {
            @Override
            protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
                return List.of(new ItemStack(SAPPHIRE));
            }
        });
        item(name, props -> new BlockItem(block, props), new Item.Properties().useBlockDescriptionPrefix());
        return block;
    }

    /** Same stats as the vanilla helmet, with its own worn texture. */
    private static Item helmet(String metal, ArmorMaterial base, Item.Properties properties) {
        String name = metal + "_helmet_sapphire";
        ArmorMaterial material = new ArmorMaterial(base.durability(), Map.copyOf(base.defense()),
                base.enchantmentValue(), base.equipSound(), base.toughness(), base.knockbackResistance(),
                base.repairIngredient(), ResourceKey.create(EquipmentAssets.ROOT_ID, DodgeRoll.id(name)));
        return item(name, Item::new, properties.humanoidArmor(material, ArmorType.HELMET));
    }

    static void register() {
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES,
                ResourceKey.create(Registries.PLACED_FEATURE, DodgeRoll.id("sapphire_ore")));

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> {
            tab.accept(ORE);
            tab.accept(DEEPSLATE_ORE);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab -> {
            tab.accept(SAPPHIRE);
            tab.accept(REFINED);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT)
                .register(tab -> HELMETS.forEach(tab::accept));
    }
}
