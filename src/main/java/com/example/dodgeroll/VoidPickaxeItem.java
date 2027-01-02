package com.example.dodgeroll;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** An iron-speed pickaxe that tears through very tough blocks. */
public class VoidPickaxeItem extends Item {
    // Efficiency V netherite with Haste II reaches 49.
    private static final float TOUGH_SPEED = 70.0F;

    public VoidPickaxeItem(Properties properties) {
        super(properties);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN) || state.is(Blocks.REINFORCED_DEEPSLATE)
                || state.is(ModItems.METEORITE) || state.is(ModItems.GLOWING_OBSIDIAN) || state.is(ModItems.GRIMSLATE) || state.is(ModItems.RICH_GRIMSLATE)) {
            return TOUGH_SPEED;
        }
        return super.getDestroySpeed(stack, state);
    }
}
