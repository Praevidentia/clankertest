package com.example.dodgeroll;

import java.util.function.Function;
import net.fabricmc.fabric.api.item.v1.BlockTransformerHelper;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.storage.loot.LootParams;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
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

    public static final Block CHORUS_STAIRS = registerWood("chorus_stairs",
            props -> new StairBlock(CHORUS_PLANKS.defaultBlockState(), props));
    public static final Block CHORUS_SLAB = registerWood("chorus_slab", props -> new SlabBlock(props) {
        @Override
        protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
            List<ItemStack> drops = super.getDrops(state, params);
            if (state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) drops.forEach(stack -> stack.setCount(2));
            return drops;
        }
    });
    public static final Block CHORUS_FENCE = registerWood("chorus_fence", FenceBlock::new);
    public static final Block CHORUS_FENCE_GATE = registerWood("chorus_fence_gate",
            props -> new FenceGateBlock(WoodType.OAK, props));
    public static final Block CHORUS_PRESSURE_PLATE = registerWood("chorus_pressure_plate",
            props -> new PressurePlateBlock(BlockSetType.OAK, props.noCollision()));
    public static final Block CHORUS_BUTTON = registerWood("chorus_button",
            props -> new ButtonBlock(BlockSetType.OAK, 30, props.noCollision()));

    public static final Block CHORUS_WOOD = registerWood("chorus_wood", RotatedPillarBlock::new);
    public static final Block STRIPPED_CHORUS_LOG = registerWood("stripped_chorus_log", RotatedPillarBlock::new);
    public static final Block STRIPPED_CHORUS_WOOD = registerWood("stripped_chorus_wood", RotatedPillarBlock::new);
    public static final Block CHORUS_TRAPDOOR = registerWood("chorus_trapdoor",
            props -> new TrapDoorBlock(BlockSetType.OAK, props.noOcclusion()));
    public static final Block CHORUS_DOOR = registerDoor("chorus_door");

    /** Doors use a two-block item and only drop from their lower half. */
    private static Block registerDoor(String name) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, DodgeRoll.id(name));
        Block block = Registry.register(BuiltInRegistries.BLOCK, key, new DoorBlock(BlockSetType.OAK,
                BlockBehaviour.Properties.of().setId(key).strength(3.0F).sound(SoundType.WOOD).noOcclusion()) {
            @Override
            protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
                return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                        ? super.getDrops(state, params) : List.of();
            }
        });
        register(name, props -> new DoubleHighBlockItem(block, props), new Item.Properties().useBlockDescriptionPrefix());
        return block;
    }

    private static Block registerWood(String name, Function<BlockBehaviour.Properties, Block> factory) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, DodgeRoll.id(name));
        Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(
                BlockBehaviour.Properties.of().setId(key).strength(2.0F, 3.0F).sound(SoundType.WOOD)));
        register(name, props -> new BlockItem(block, props), new Item.Properties().useBlockDescriptionPrefix());
        return block;
    }

    public static final Item VOID_CRYSTAL = register("void_crystal", Item::new, new Item.Properties());
    public static final Block VOID_CRYSTAL_ORE = registerBlock("void_crystal_ore");
    public static final Block VOID_CRYSTAL_BLOCK = registerBlock("void_crystal_block");

    // Grimslate hardness 25: a stone pickaxe takes as long as a diamond pickaxe does on obsidian.
    public static final Block GRIMSLATE = registerTerrain("grimslate", Block::new, BlockBehaviour.Properties.of()
            .strength(25.0F, 6.0F).sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops());
    // Half as tough as regular Grimslate. Drops Grimslate plus one bonus.
    public static final Block RICH_GRIMSLATE = registerTerrain("rich_grimslate", props -> new Block(props) {
        @Override
        protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
            var random = params.getLevel().getRandom();
            int roll = random.nextInt(100);
            ItemStack bonus = roll < 40 ? new ItemStack(Items.EMERALD, 3 + random.nextInt(2))   // 40%
                    : roll < 70 ? new ItemStack(Items.AMETHYST_SHARD, 1 + random.nextInt(2))    // 30%
                    : roll < 90 ? new ItemStack(Items.LAPIS_LAZULI, 5 + random.nextInt(2))      // 20%
                    : new ItemStack(Items.DIAMOND, 1 + random.nextInt(2));                      // 10%
            return List.of(new ItemStack(GRIMSLATE), bonus);
        }
    }, BlockBehaviour.Properties.of()
            .strength(12.5F, 6.0F).sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops());
    public static final Block VOID_SLUDGE = registerTerrain("void_sludge", VoidSludgeBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.MUD).dynamicShape());
    public static final Block SLUDGE_SPIKES = registerTerrain("sludge_spikes", SludgeSpikesBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.MUD).noOcclusion().randomTicks());

    private static Block registerTerrain(String name, Function<BlockBehaviour.Properties, Block> factory,
            BlockBehaviour.Properties properties) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, DodgeRoll.id(name));
        Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
        register(name, props -> new BlockItem(block, props), new Item.Properties().useBlockDescriptionPrefix());
        return block;
    }

    public static final Block CHORUS_WART_BLOCK = registerTerrain("chorus_wart_block", Block::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.WART_BLOCK));
    public static final Block CHORUS_ROOTS = registerTerrain("chorus_roots", Block::new,
            BlockBehaviour.Properties.of().instabreak().sound(SoundType.ROOTS).noCollision().noOcclusion());
    // The item for this block is what you plant.
    public static final Block CHORUS_BUDS = registerTerrain("chorus_buds", ChorusBudsBlock::new,
            BlockBehaviour.Properties.of().instabreak().sound(SoundType.CROP).noCollision().noOcclusion()
                    .randomTicks());
    public static final Block BUDDING_CHORUS_WART_BLOCK = registerTerrain("budding_chorus_wart_block",
            props -> new Block(props) {
                @Override
                protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
                    int buds = 1 + params.getLevel().getRandom().nextInt(2);
                    return List.of(new ItemStack(CHORUS_WART_BLOCK), new ItemStack(CHORUS_BUDS, buds));
                }
            }, BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.WART_BLOCK));

    public static final Item CHORUS_MEAL = register("chorus_meal", ChorusMealItem::new, new Item.Properties());
    public static final Item DECIMATOR = register("decimator", DecimatorItem::new,
            new Item.Properties().durability(384));

    public static final Item OVERCHARGED_VOID_CRYSTAL = register("overcharged_void_crystal", Item::new,
            new Item.Properties());

    // Diamond mining level and durability, iron speed.
    private static final ToolMaterial VOID_MATERIAL = new ToolMaterial(BlockTags.INCORRECT_FOR_DIAMOND_TOOL,
            1561, 6.0F, 2.0F, 14, TagKey.create(Registries.ITEM, DodgeRoll.id("void_tool_materials")));
    public static final Item VOID_PICKAXE = register("void_pickaxe", VoidPickaxeItem::new,
            new Item.Properties().pickaxe(VOID_MATERIAL, 1.0F, -2.8F));

    public static final Item UNREFINED_RUBY = register("unrefined_ruby", Item::new, new Item.Properties());
    public static final Item RUBY = register("ruby", Item::new, new Item.Properties());
    public static final Block METEORITE = registerTerrain("meteorite", Block::new, BlockBehaviour.Properties.of()
            .strength(50.0F, 0.5F).sound(SoundType.DEEPSLATE) // hard to mine, easy to blow up
            .requiresCorrectToolForDrops());
    public static final Block RUBY_BLOCK = registerTerrain("ruby_block", Block::new, BlockBehaviour.Properties.of()
            .strength(5.0F, 6.0F).sound(SoundType.AMETHYST).requiresCorrectToolForDrops());
    public static final Block UNREFINED_RUBY_BLOCK = registerTerrain("unrefined_ruby_block", props -> new Block(props) {
        @Override
        protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
            return List.of(new ItemStack(UNREFINED_RUBY, 4 + params.getLevel().getRandom().nextInt(2)));
        }
    }, BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());

    public static final Block GLOWING_OBSIDIAN = registerTerrain("glowing_obsidian", Block::new,
            BlockBehaviour.Properties.of().strength(50.0F, 1200.0F).sound(SoundType.STONE)
                    .lightLevel(state -> 12).requiresCorrectToolForDrops());
    public static final Block NETHER_REACTOR_CORE = registerTerrain("nether_reactor_core", NetherReactorBlock::new,
            BlockBehaviour.Properties.of().strength(3.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());

    // Unbreakable and without an item: rifts only appear on their own (or with /setblock).
    public static final Block CHALLENGE_RIFT = registerRift();

    private static Block registerRift() {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, DodgeRoll.id("challenge_rift"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new RiftBlock(BlockBehaviour.Properties.of()
                .setId(key).strength(-1.0F, 3600000.0F).noCollision().noOcclusion().lightLevel(state -> 10)));
    }

    static void register() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(tab -> {
            tab.accept(NETHER_REACTOR_CORE);
            tab.accept(GLOWING_OBSIDIAN);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab -> {
            tab.accept(UNREFINED_RUBY);
            tab.accept(RUBY);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(tab -> {
            tab.accept(RUBY_BLOCK);
            tab.accept(UNREFINED_RUBY_BLOCK);
            tab.accept(METEORITE);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(tab -> tab.accept(VOID_PICKAXE));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
                .register(tab -> tab.accept(OVERCHARGED_VOID_CRYSTAL));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
                .register(tab -> tab.accept(CHORUS_MEAL));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT)
                .register(tab -> tab.accept(DECIMATOR));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> {
            tab.accept(CHORUS_WART_BLOCK);
            tab.accept(BUDDING_CHORUS_WART_BLOCK);
            tab.accept(CHORUS_ROOTS);
            tab.accept(CHORUS_BUDS);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> {
            tab.accept(VOID_SLUDGE);
            tab.accept(SLUDGE_SPIKES);
            tab.accept(GRIMSLATE);
            tab.accept(RICH_GRIMSLATE);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS)
                .register(tab -> tab.insertAfter(Blocks.ANCIENT_DEBRIS, VOID_CRYSTAL_ORE));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
                .register(tab -> tab.accept(VOID_CRYSTAL));
        BlockTransformerHelper.registerStripping(CHORUS_LOG, STRIPPED_CHORUS_LOG);
        BlockTransformerHelper.registerStripping(CHORUS_WOOD, STRIPPED_CHORUS_WOOD);

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(tab -> {
            tab.insertAfter(Blocks.EMERALD_BLOCK, PARIUM_BLOCK, VOID_CRYSTAL_BLOCK);
            // With the other wood types, after the warped set.
            tab.insertAfter(Items.WARPED_BUTTON, CHORUS_LOG, CHORUS_WOOD,
                    STRIPPED_CHORUS_LOG, STRIPPED_CHORUS_WOOD, CHORUS_PLANKS, CHORUS_STAIRS, CHORUS_SLAB,
                    CHORUS_FENCE, CHORUS_FENCE_GATE, CHORUS_DOOR, CHORUS_TRAPDOOR, CHORUS_PRESSURE_PLATE, CHORUS_BUTTON);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
                .register(tab -> tab.accept(PARIUM));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT)
                .register(tab -> tab.accept(PARIUM_SWORD));
    }
}
