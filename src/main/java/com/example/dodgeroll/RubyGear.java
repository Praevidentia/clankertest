package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;

/** Ruby tools and armor: between iron and diamond, enchanting as well as gold. */
final class RubyGear {
    private static final TagKey<Item> REPAIR = TagKey.create(Registries.ITEM, DodgeRoll.id("ruby_materials"));

    // Iron mining level; 900 durability, speed 7, +2.5 damage, gold's tool enchantability (22).
    private static final ToolMaterial TOOL = new ToolMaterial(
            BlockTags.INCORRECT_FOR_IRON_TOOL, 900, 7.0F, 2.5F, 22, REPAIR);

    // Durability multiplier 24, 17 armor points, toughness 1, gold's armor enchantability (25).
    private static final ArmorMaterial ARMOR = new ArmorMaterial(24,
            Map.of(ArmorType.HELMET, 3, ArmorType.CHESTPLATE, 7, ArmorType.LEGGINGS, 5, ArmorType.BOOTS, 2),
            25, ArmorMaterials.IRON.equipSound(), 1.0F, 0.0F, REPAIR,
            ResourceKey.create(EquipmentAssets.ROOT_ID, DodgeRoll.id("ruby")));

    private static final List<Item> TOOLS = new ArrayList<>();
    private static final List<Item> ARMOR_PIECES = new ArrayList<>();

    private static Item item(String name, Item.Properties properties, List<Item> group) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, DodgeRoll.id(name));
        Item item = Registry.register(BuiltInRegistries.ITEM, key, new Item(properties.setId(key)));
        group.add(item);
        return item;
    }

    static void register() {
        item("ruby_sword", new Item.Properties().sword(TOOL, 3.0F, -2.4F), TOOLS);
        item("ruby_axe", new Item.Properties().axe(TOOL, 5.5F, -3.05F), TOOLS);
        item("ruby_pickaxe", new Item.Properties().pickaxe(TOOL, 1.0F, -2.8F), TOOLS);
        item("ruby_shovel", new Item.Properties().shovel(TOOL, 1.5F, -3.0F), TOOLS);
        item("ruby_hoe", new Item.Properties().hoe(TOOL, -2.5F, -0.5F), TOOLS);

        item("ruby_helmet", new Item.Properties().humanoidArmor(ARMOR, ArmorType.HELMET), ARMOR_PIECES);
        item("ruby_chestplate", new Item.Properties().humanoidArmor(ARMOR, ArmorType.CHESTPLATE), ARMOR_PIECES);
        item("ruby_leggings", new Item.Properties().humanoidArmor(ARMOR, ArmorType.LEGGINGS), ARMOR_PIECES);
        item("ruby_boots", new Item.Properties().humanoidArmor(ARMOR, ArmorType.BOOTS), ARMOR_PIECES);

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(tab -> TOOLS.forEach(tab::accept));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(tab -> {
            tab.accept(TOOLS.get(0));
            tab.accept(TOOLS.get(1));
            ARMOR_PIECES.forEach(tab::accept);
        });
    }
}
