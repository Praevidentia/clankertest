package com.example.dodgeroll;

import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.Codec;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** Below half health the Wither slams into the ground, summons skeletons and blights the land. */
final class WitherSlam {
    private static final int REPEAT_TICKS = 30 * 20;  // time between slams
    private static final int RISE_TICKS = 12;
    private static final int STAY_TICKS = 20;         // pause on the ground
    private static final int REACH = 3;               // 7 x 7 x 7 around the impact
    private static final int SKELETONS = 3;
    private static final int MAX_SKELETONS = 12;      // nearby, so they don't pile up forever

    // Set once it has been above half health, so the charge-up when summoned doesn't count.
    private static final AttachmentType<Boolean> ARMED =
            AttachmentRegistry.createPersistent(DodgeRoll.id("wither_slam_armed"), Codec.BOOL);

    private static final Map<LivingEntity, Slam> SLAMS = new HashMap<>();
    private static final Map<LivingEntity, Long> NEXT = new HashMap<>();

    private static final class Slam {
        int ticks;
        int landed = -1;
        double groundY;
    }

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerLevel level : server.getAllLevels()) {
                for (Entity entity : level.getAllEntities()) {
                    if (entity instanceof LivingEntity wither && wither.isAlive() && isType(wither, "wither")) {
                        watch(level, wither);
                    }
                }
            }
            SLAMS.keySet().removeIf(Entity::isRemoved);
            NEXT.keySet().removeIf(Entity::isRemoved);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            SLAMS.clear();
            NEXT.clear();
        });
    }

    private static boolean isType(Entity entity, String name) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals(name);
    }

    private static void watch(ServerLevel level, LivingEntity wither) {
        Slam slam = SLAMS.get(wither);
        if (slam != null) {
            if (tick(level, wither, slam)) SLAMS.remove(wither);
            return;
        }
        if (wither.getHealth() > wither.getMaxHealth() / 2) {
            wither.setAttached(ARMED, true);
            NEXT.remove(wither);
            return;
        }
        if (!wither.getAttachedOrElse(ARMED, false) || level.getGameTime() < NEXT.getOrDefault(wither, 0L)) return;

        BlockPos ground = groundBelow(level, wither.blockPosition());
        if (ground == null) return; // over the void: wait
        Slam started = new Slam();
        started.groundY = ground.getY();
        SLAMS.put(wither, started);
        NEXT.put(wither, level.getGameTime() + REPEAT_TICKS);
        FinisherEffects.sound(level, wither.position(), "entity.wither.ambient", 0.6F);
    }

    /** The first free block above solid ground, or null. */
    private static BlockPos groundBelow(ServerLevel level, BlockPos from) {
        for (int down = 0; down < 48; down++) {
            BlockPos pos = from.below(down);
            if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) return pos;
        }
        return null;
    }

    /** Rise, dive, land. Returns true when the slam is over. */
    private static boolean tick(ServerLevel level, LivingEntity wither, Slam slam) {
        slam.ticks++;
        double y = wither.getY();
        if (slam.landed >= 0) {
            y = slam.groundY;
        } else if (slam.ticks <= RISE_TICKS) {
            y += 0.25;
        } else {
            y = Math.max(slam.groundY, y - 1.5);
            if (y == slam.groundY || slam.ticks > RISE_TICKS + 60) {
                slam.landed = slam.ticks;
                impact(level, wither, BlockPos.containing(wither.getX(), slam.groundY, wither.getZ()));
            }
        }
        wither.teleportTo(wither.getX(), y, wither.getZ());
        wither.setDeltaMovement(Vec3.ZERO);
        return slam.landed >= 0 && slam.ticks - slam.landed >= STAY_TICKS;
    }

    private static void impact(ServerLevel level, LivingEntity wither, BlockPos center) {
        FinisherEffects.sound(level, Vec3.atCenterOf(center), "entity.generic.explode", 0.7F);
        level.sendParticles(ParticleTypes.EXPLOSION, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
                12, 2.0, 0.5, 2.0, 0);
        blight(level, center);
        summon(level, wither, center);
    }

    private static void blight(ServerLevel level, BlockPos center) {
        // Soil first, so the new plants have something to stand on.
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-REACH, -REACH, -REACH),
                center.offset(REACH, REACH, REACH))) {
            if (level.getBlockState(pos).is(Blocks.GRASS_BLOCK)) {
                level.setBlock(pos, Blocks.COARSE_DIRT.defaultBlockState(), 2 | 16);
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-REACH, -REACH, -REACH),
                center.offset(REACH, REACH, REACH))) {
            BlockState state = level.getBlockState(pos);
            Block replacement;
            if (state.is(Blocks.SHORT_GRASS)) replacement = Blocks.SHORT_DRY_GRASS;
            else if (state.is(Blocks.TALL_GRASS)) replacement = Blocks.TALL_DRY_GRASS;
            else if (isFlower(state)) replacement = Blocks.WITHER_ROSE;
            else continue;

            if (state.getBlock() instanceof DoublePlantBlock) {
                // Handle tall plants from their lower half, removing the top without dropping items.
                if (state.getValue(DoublePlantBlock.HALF) != DoubleBlockHalf.LOWER) continue;
                level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            level.setBlock(pos, replacement.defaultBlockState(), 2 | 16);
        }
    }

    private static boolean isFlower(BlockState state) {
        if (state.is(Blocks.WITHER_ROSE)) return false;
        return state.is(BlockTags.SMALL_FLOWERS) || state.is(Blocks.SUNFLOWER) || state.is(Blocks.LILAC)
                || state.is(Blocks.ROSE_BUSH) || state.is(Blocks.PEONY) || state.is(Blocks.PITCHER_PLANT)
                || state.is(Blocks.WILDFLOWERS) || state.is(Blocks.PINK_PETALS);
    }

    private static void summon(ServerLevel level, LivingEntity wither, BlockPos center) {
        int nearby = level.getEntitiesOfClass(LivingEntity.class, wither.getBoundingBox().inflate(32),
                e -> isType(e, "wither_skeleton")).size();
        int wanted = Math.min(SKELETONS, MAX_SKELETONS - nearby);

        for (int i = 0; i < wanted; i++) {
            BlockPos spot = center;
            for (int attempt = 0; attempt < 20; attempt++) {
                BlockPos tried = groundBelow(level, center.offset(
                        level.getRandom().nextInt(9) - 4, 3, level.getRandom().nextInt(9) - 4));
                // Wither Skeletons need three blocks of headroom.
                if (tried != null && level.isEmptyBlock(tried.above()) && level.isEmptyBlock(tried.above(2))) {
                    spot = tried;
                    break;
                }
            }
            Entity skeleton = BuiltInRegistries.ENTITY_TYPE
                    .getValue(Identifier.withDefaultNamespace("wither_skeleton"))
                    .create(level, EntitySpawnReason.MOB_SUMMONED);
            if (!(skeleton instanceof LivingEntity living)) return;
            living.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
            living.setPos(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
            level.addFreshEntity(living);
        }
    }
}
