package com.example.dodgeroll;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Slows anything walking on it, except endermites. */
public class VoidSludgeBlock extends Block {
    public VoidSludgeBlock(Properties properties) {
        super(properties);
    }

    static boolean isEndermite(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals("endermite");
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (!isEndermite(entity)) {
            Vec3 v = entity.getDeltaMovement();
            entity.setDeltaMovement(v.x * 0.4, v.y, v.z * 0.4);
        }
        super.stepOn(level, pos, state, entity);
    }
}
