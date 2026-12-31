package com.example.dodgeroll;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Slows anything walking on it, except endermites. */
public class VoidSludgeBlock extends Block {
    public VoidSludgeBlock(Properties properties) {
        super(properties);
    }

    // Sinking Endermen get a lower floor than everyone else.
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
            CollisionContext context) {
        if (context instanceof EntityCollisionContext entityContext && entityContext.getEntity() != null) {
            double depth = SludgeSink.depth(entityContext.getEntity());
            if (depth > 0) return Shapes.box(0, 0, 0, 1, 1 - depth, 1);
        }
        return Shapes.block();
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
