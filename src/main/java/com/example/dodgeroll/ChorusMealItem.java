package com.example.dodgeroll;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Fully grows plants in one use. Also the only fertilizer that works on Chorus Buds. */
public class ChorusMealItem extends Item {
    public ChorusMealItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        ItemStack stack = context.getItemInHand();

        if (state.is(ModItems.CHORUS_BUDS)) { // one stage per use, like bone meal
            if (!level.isClientSide()) {
                int age = state.getValue(ChorusBudsBlock.AGE);
                if (age < 3) level.setBlock(pos, state.setValue(ChorusBudsBlock.AGE, age + 1), 2);
                else if (level.isEmptyBlock(pos.above())) ChorusTreeFeature.growFromBuds(
                        (net.minecraft.server.level.ServerLevel) level, level.getRandom(), pos);
                else return InteractionResult.PASS;
                level.levelEvent(1505, pos, 15); // bone meal sparkles
                stack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }

        if (state.is(ModItems.VOID_SLUDGE)) { // grows a Sludge Spike on top
            if (!level.isEmptyBlock(pos.above())) return InteractionResult.PASS;
            if (!level.isClientSide()) {
                level.setBlock(pos.above(), ModItems.SLUDGE_SPIKES.defaultBlockState(), 3);
                level.levelEvent(1505, pos.above(), 15);
                stack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }

        if (state.is(Blocks.NETHER_WART)) { // normal bone meal ignores it
            if (state.getValue(NetherWartBlock.AGE) >= 3) return InteractionResult.PASS;
            if (!level.isClientSide()) {
                level.setBlock(pos, state.setValue(NetherWartBlock.AGE, 3), 2);
                level.levelEvent(1505, pos, 15);
                stack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }

        // Plants only: not grass blocks and other full blocks.
        if (state.isAir() || state.isCollisionShapeFullBlock(level, pos)) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        boolean grew = false;
        for (int i = 0; i < 64; i++) {
            BlockState now = level.getBlockState(pos);
            if (now.isAir() || now.isCollisionShapeFullBlock(level, pos)) break; // a sapling became a tree
            stack.grow(1); // vanilla bone meal uses up this spare one
            if (!Items.BONE_MEAL.useOn(context).consumesAction()) {
                stack.shrink(1);
                break;
            }
            grew = true;
        }
        if (!grew) return InteractionResult.PASS;
        stack.shrink(1);
        return InteractionResult.SUCCESS;
    }
}
