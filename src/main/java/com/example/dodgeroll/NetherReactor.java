package com.example.dodgeroll;

import com.mojang.serialization.Codec;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** The reactor's 3x3x3 structure and the monolith it raises. All positions are relative to the core. */
final class NetherReactor {
    private static final AttachmentType<Long> REACTOR =
            AttachmentRegistry.createPersistent(DodgeRoll.id("reactor_mob"), Codec.LONG);

    private static final int INNER = 5;          // rooms are 11 x 11
    private static final int OUTER = INNER + 3;  // walls are 3 thick
    private static final int BOTTOM = -2;        // the floor under the structure
    private static final int SECOND_FLOOR = 4;
    private static final int THIRD_FLOOR = 9;
    private static final int ROOF = 14;

    /** What each structure position must hold: null means anything. */
    private static net.minecraft.world.level.block.Block wanted(int x, int y, int z) {
        boolean corner = Math.abs(x) == 1 && Math.abs(z) == 1;
        boolean plus = x == 0 || z == 0;
        if (y == -1) return corner ? Blocks.GOLD_BLOCK : Blocks.COBBLESTONE;
        if (y == 0) return corner ? Blocks.COBBLESTONE : null;
        return plus ? Blocks.COBBLESTONE : null;
    }

    static boolean isBuilt(ServerLevel level, BlockPos core) {
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    var block = wanted(x, y, z);
                    if (block != null && !level.getBlockState(core.offset(x, y, z)).is(block)) return false;
                }
            }
        }
        return true;
    }

    static void initialize(ServerLevel level, BlockPos core, BlockState state) {
        level.setBlock(core, state.setValue(NetherReactorBlock.PHASE, NetherReactorBlock.Phase.INITIALIZED), 3);

        for (int x = -OUTER; x <= OUTER; x++) {
            for (int z = -OUTER; z <= OUTER; z++) {
                boolean wall = Math.abs(x) > INNER || Math.abs(z) > INNER;
                for (int y = BOTTOM; y <= ROOF; y++) {
                    boolean structure = Math.abs(x) <= 1 && Math.abs(z) <= 1 && y >= -1 && y <= 1;
                    if (structure) continue;
                    boolean slab = y == BOTTOM || y == SECOND_FLOOR || y == THIRD_FLOOR || y == ROOF;
                    BlockPos pos = core.offset(x, y, z);
                    // Never destroys chests, spawners, bedrock and the like.
                    BlockState old = level.getBlockState(pos);
                    if (old.hasBlockEntity() || old.getBlock().defaultDestroyTime() < 0) continue;
                    level.setBlock(pos, (wall || slab ? Blocks.NETHERRACK : Blocks.AIR).defaultBlockState(), 3);
                }
            }
        }
        // The structure itself turns to glowing obsidian.
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (wanted(x, y, z) != null) {
                        level.setBlock(core.offset(x, y, z), ModItems.GLOWING_OBSIDIAN.defaultBlockState(), 3);
                    }
                }
            }
        }
        // A ladder up one side, through a gap in each floor.
        for (int y = -1; y < ROOF - 1; y++) {
            level.setBlock(core.offset(INNER, y, 0),
                    Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST), 3);
        }

        for (int i = 0; i < 6; i++) spawn(level, core, "zombified_piglin", corner(i, -1), Items.GOLDEN_SWORD);
        for (int i = 0; i < 4; i++) {
            spawn(level, core, "wither_skeleton", corner(i, SECOND_FLOOR + 1), Items.STONE_SWORD);
        }
        BlockPos spawner = core.offset(0, THIRD_FLOOR + 1, 0);
        level.setBlock(spawner, Blocks.SPAWNER.defaultBlockState(), 3);
        if (level.getBlockEntity(spawner) instanceof SpawnerBlockEntity blockEntity) {
            @SuppressWarnings("unchecked")
            EntityType<?> blaze = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("blaze"));
            blockEntity.setEntityId(blaze, level.getRandom());
        }

        FinisherEffects.sound(level, net.minecraft.world.phys.Vec3.atCenterOf(core), "block.end_portal.spawn", 0.6F);
        level.scheduleTick(core, level.getBlockState(core).getBlock(), 40);
    }

    /** Spread around a floor, away from the middle and the ladder. */
    private static BlockPos corner(int i, int y) {
        int[][] spots = {{-3, -3}, {3, 3}, {-3, 3}, {3, -3}, {-4, 0}, {0, 4}};
        return new BlockPos(spots[i][0], y, spots[i][1]);
    }

    private static void spawn(ServerLevel level, BlockPos core, String name, BlockPos offset,
            net.minecraft.world.item.Item weapon) {
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(name))
                .create(level, EntitySpawnReason.TRIGGERED);
        if (!(entity instanceof Mob mob)) return;
        BlockPos pos = core.offset(offset);
        mob.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
        mob.setPersistenceRequired();
        mob.setAttached(REACTOR, core.asLong());
        level.addFreshEntity(mob);
    }

    static boolean cleared(ServerLevel level, BlockPos core) {
        // Only judge while someone is close, so unloaded mobs don't count as dead.
        if (level.getNearestPlayer(core.getX(), core.getY(), core.getZ(), 40, false) == null) return false;
        if (level.getBlockState(core.offset(0, THIRD_FLOOR + 1, 0)).is(Blocks.SPAWNER)) return false;

        AABB area = new AABB(core).inflate(48);
        boolean ownMobs = !level.getEntitiesOfClass(Mob.class, area,
                mob -> mob.isAlive() && mob.getAttachedOrElse(REACTOR, Long.MIN_VALUE) == core.asLong()).isEmpty();
        AABB inside = new AABB(core).inflate(OUTER, ROOF, OUTER);
        boolean blazes = !level.getEntitiesOfClass(LivingEntity.class, inside, e -> e.isAlive()
                && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals("blaze")).isEmpty();
        return !ownMobs && !blazes;
    }

    static void deactivated(ServerLevel level, BlockPos core) {
        FinisherEffects.sound(level, net.minecraft.world.phys.Vec3.atCenterOf(core), "block.beacon.deactivate", 0.8F);
    }
}
