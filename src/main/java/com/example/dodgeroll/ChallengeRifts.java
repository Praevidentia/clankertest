package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** After the Ender Dragon falls, rifts occasionally open near players, offering a fight for a reward. */
final class ChallengeRifts {
    private static final AttachmentType<Boolean> UNLOCKED =
            AttachmentRegistry.createPersistent(DodgeRoll.id("rifts_unlocked"), Codec.BOOL);
    private static final AttachmentType<List<Long>> RIFTS =
            AttachmentRegistry.createPersistent(DodgeRoll.id("rifts"), Codec.LONG.listOf());
    private static final AttachmentType<Boolean> CHALLENGER =
            AttachmentRegistry.createPersistent(DodgeRoll.id("rift_mob"), Codec.BOOL);

    private static final AttachmentType<Boolean> LABEL =
            AttachmentRegistry.createPersistent(DodgeRoll.id("rift_label"), Codec.BOOL);

    // Rarity: once a minute each player has a 1 in 40 chance, so about every 40 minutes.
    private static final int CHECK_TICKS = 1200;
    private static final int CHANCE = 40;
    private static final int MAX_PER_DIMENSION = 3;
    private static final String[] REWARDS = {"Enchanted Book", "32 Arrows", "3 Golden Apples",
            "Diamond Sword", "2 Netherite Scrap", "8 Diamonds", "Enchanted Golden Apple"};

    private static final Map<String, Challenge> ACTIVE = new HashMap<>();

    private static final class Challenge {
        ServerLevel level;
        BlockPos pos;
        int kind, reward;
        int unspawned;
        int wave;
        int alone;
        final List<Mob> mobs = new ArrayList<>();
    }

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0) checkDragon(server);
            if (server.getTickCount() % CHECK_TICKS == 0) maybeSpawn(server);
            if (server.getTickCount() % 10 == 0) ACTIVE.values().removeIf(ChallengeRifts::tick);
        });
        // Players can't punch the floating label away.
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) ->
                target.getAttachedOrElse(LABEL, false) ? InteractionResult.FAIL : InteractionResult.PASS);
        // Rift mobs never hurt each other.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.getEntity() != null && entity.getAttachedOrElse(CHALLENGER, false)
                        && source.getEntity().getAttachedOrElse(CHALLENGER, false)));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ACTIVE.values().forEach(c -> c.mobs.forEach(Entity::discard));
            ACTIVE.clear();
        });
    }

    private static void checkDragon(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        if (overworld.getAttachedOrElse(UNLOCKED, false)) return;
        ServerLevel end = server.getLevel(Level.END);
        boolean beaten = false;
        if (end != null) {
            for (Entity entity : Entities.all(end)) {
                if (entity instanceof EnderDragon dragon && dragon.getHealth() <= 1.5F) beaten = true;
            }
        }
        // Also counts dragons beaten before this was installed.
        var advancement = server.getAdvancements().get(Identifier.withDefaultNamespace("end/kill_dragon"));
        if (advancement != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.getAdvancements().getOrStartProgress(advancement).isDone()) beaten = true;
            }
        }
        if (beaten) overworld.setAttached(UNLOCKED, true);
    }

    private static void maybeSpawn(MinecraftServer server) {
        if (!server.overworld().getAttachedOrElse(UNLOCKED, false)) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = player.level();
            if (player.isSpectator() || level.getRandom().nextInt(CHANCE) != 0) continue;
            // Forget rifts that are gone (unloaded ones are kept).
            List<Long> rifts = new ArrayList<>(level.getAttachedOrElse(RIFTS, List.of()));
            rifts.removeIf(at -> level.isLoaded(BlockPos.of(at))
                    && !level.getBlockState(BlockPos.of(at)).is(ModItems.CHALLENGE_RIFT));
            BlockPos spot = rifts.size() < MAX_PER_DIMENSION ? findSpot(level, player.blockPosition()) : null;
            if (spot != null) {
                int kind = level.dimension() == Level.NETHER ? 1 : level.dimension() == Level.END ? 2 : 0;
                level.setBlock(spot, ModItems.CHALLENGE_RIFT.defaultBlockState()
                        .setValue(RiftBlock.KIND, kind)
                        .setValue(RiftBlock.SIZE, level.getRandom().nextInt(3))
                        .setValue(RiftBlock.REWARD, level.getRandom().nextInt(REWARDS.length)), 3);
                rifts.add(spot.asLong());
                player.sendSystemMessage(Component.literal("A challenge rift has torn open nearby..."));
                sound(level, spot, "block.portal.trigger", 1.6F);
            }
            level.setAttached(RIFTS, rifts);
        }
    }

    /** A free 3 x 3 x 3 space on solid ground, 20 to 44 blocks away. */
    private static BlockPos findSpot(ServerLevel level, BlockPos near) {
        for (int attempt = 0; attempt < 30; attempt++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            int distance = 20 + level.getRandom().nextInt(24);
            int x = near.getX() + (int) (Math.cos(angle) * distance);
            int z = near.getZ() + (int) (Math.sin(angle) * distance);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos pos;
            if (level.dimension() == Level.NETHER) { // under the roof, near the player's height
                pos = new BlockPos(x, near.getY() + 8, z);
                while (pos.getY() > near.getY() - 12 && level.isEmptyBlock(pos.below())) pos = pos.below();
            } else {
                pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            }
            if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)) {
                continue;
            }
            boolean clear = true;
            for (BlockPos each : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 2, 1))) {
                if (!level.isEmptyBlock(each)) clear = false;
            }
            if (clear) return pos;
        }
        return null;
    }

    /** The floating name tag that shows the reward. */
    static void label(ServerLevel level, BlockPos pos, BlockState state) {
        removeLabel(level, pos);
        Entity stand = type("armor_stand").create(level, EntitySpawnReason.TRIGGERED);
        if (stand == null) return;
        stand.setPos(pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        stand.setAttached(LABEL, true);
        stand.setCustomName(Component.literal((10 + state.getValue(RiftBlock.SIZE) * 5) + " foes - Reward: "
                + REWARDS[state.getValue(RiftBlock.REWARD)]));
        stand.setCustomNameVisible(true);
        level.addFreshEntity(stand);
    }

    /** Puts the label back if something else knocked it off. */
    static void ensureLabel(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).expandTowards(0, 2, 0),
                e -> e.getAttachedOrElse(LABEL, false)).isEmpty()) {
            label(level, pos, state);
        }
    }

    private static void removeLabel(ServerLevel level, BlockPos pos) {
        AABB area = new AABB(pos).expandTowards(0, 2, 0);
        level.getEntitiesOfClass(LivingEntity.class, area, e -> e.isInvisible() && e.hasCustomName()
                && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals("armor_stand"))
                .forEach(Entity::discard);
    }

    static void start(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
        String key = level.dimension() + "@" + pos.asLong();
        if (ACTIVE.containsKey(key)) {
            player.sendSystemMessage(Component.literal("The challenge is already under way."));
            return;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            player.sendSystemMessage(Component.literal("The rift is silent on Peaceful."));
            return;
        }
        // Clear out anything left from an earlier, abandoned attempt.
        level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(64), m -> m.getAttachedOrElse(CHALLENGER, false)
                && ACTIVE.values().stream().noneMatch(c -> c.mobs.contains(m))).forEach(Entity::discard);

        Challenge challenge = new Challenge();
        challenge.level = level;
        challenge.pos = pos;
        challenge.kind = state.getValue(RiftBlock.KIND);
        challenge.reward = state.getValue(RiftBlock.REWARD);
        challenge.unspawned = 10 + state.getValue(RiftBlock.SIZE) * 5;
        ACTIVE.put(key, challenge);
        wave(challenge);
    }

    private static boolean tick(Challenge c) {
        if (!c.level.getBlockState(c.pos).is(ModItems.CHALLENGE_RIFT)) {
            c.mobs.forEach(Entity::discard);
            return true;
        }
        List<ServerPlayer> fighters = c.level.players().stream()
                .filter(p -> p.isAlive() && !p.isSpectator() && p.blockPosition().closerThan(c.pos, 48))
                .toList();
        if (fighters.isEmpty()) { // 30 s with nobody here ends the attempt
            c.alone += 10;
            if (c.alone < 600) return false;
            c.mobs.forEach(Entity::discard);
            return true;
        }
        c.alone = 0;

        c.mobs.removeIf(mob -> !mob.isAlive() || mob.isRemoved());
        for (Mob mob : c.mobs) {
            ServerPlayer nearest = fighters.stream().filter(p -> !p.isCreative())
                    .min((a, b) -> Float.compare(a.distanceTo(mob), b.distanceTo(mob))).orElse(null);
            if (nearest != null) mob.setTarget(nearest);
        }
        if (!c.mobs.isEmpty()) return false;
        if (c.unspawned > 0) {
            wave(c);
            return false;
        }
        reward(c);
        return true;
    }

    private static void wave(Challenge c) {
        int count = Math.min(5, c.unspawned);
        c.unspawned -= count;
        c.wave++;
        sound(c.level, c.pos, "entity.evoker.prepare_summon", 0.8F);
        for (ServerPlayer player : c.level.players()) {
            if (player.blockPosition().closerThan(c.pos, 48)) {
                player.sendSystemMessage(Component.literal("Wave " + c.wave));
            }
        }
        for (int i = 0; i < count; i++) spawn(c);
    }

    private static void spawn(Challenge c) {
        var random = c.level.getRandom();
        String name = switch (c.kind) {
            case 1 -> new String[] {"wither_skeleton", "piglin_brute", "blaze"}[random.nextInt(3)];
            case 2 -> new String[] {"enderman", "enderman", "endermite"}[random.nextInt(3)];
            default -> new String[] {"zombie", "skeleton", "spider", "creeper"}[random.nextInt(4)];
        };
        if (!(type(name).create(c.level, EntitySpawnReason.TRIGGERED) instanceof Mob mob)) return;

        BlockPos spot = c.pos;
        for (int attempt = 0; attempt < 20; attempt++) {
            BlockPos tried = c.pos.offset(random.nextInt(13) - 6, random.nextInt(5) - 2, random.nextInt(13) - 6);
            if (c.level.isEmptyBlock(tried) && c.level.isEmptyBlock(tried.above())
                    && c.level.isEmptyBlock(tried.above(2)) && !c.level.isEmptyBlock(tried.below())) {
                spot = tried;
                break;
            }
        }
        mob.setPos(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        mob.setAttached(CHALLENGER, true);
        mob.setPersistenceRequired();

        switch (name) {
            case "zombie" -> {
                armor(c.level, mob);
                give(c.level, mob, EquipmentSlot.MAINHAND, Items.IRON_SWORD, Enchantments.SHARPNESS, 3);
            }
            case "skeleton" -> {
                armor(c.level, mob);
                give(c.level, mob, EquipmentSlot.MAINHAND, Items.BOW, Enchantments.POWER, 3);
            }
            case "spider" -> {
                effect(mob, MobEffects.SPEED, 1);
                effect(mob, MobEffects.STRENGTH, 0);
                effect(mob, MobEffects.REGENERATION, 0);
            }
            case "creeper" -> {
                effect(mob, MobEffects.SPEED, 1);
                effect(mob, MobEffects.RESISTANCE, 0);
            }
            case "wither_skeleton" -> {
                boost(mob, 2.0);
                give(c.level, mob, EquipmentSlot.MAINHAND, Items.STONE_SWORD, Enchantments.SHARPNESS, 3);
                effect(mob, MobEffects.SPEED, 0);
            }
            case "piglin_brute" -> {
                give(c.level, mob, EquipmentSlot.MAINHAND, Items.GOLDEN_AXE, Enchantments.SHARPNESS, 2);
                boost(mob, 1.2);
            }
            default -> { // blazes, endermen, endermites
                boost(mob, name.equals("endermite") ? 3.0 : 1.75);
                effect(mob, MobEffects.STRENGTH, 0);
            }
        }
        if (!c.level.addFreshEntity(mob)) return;
        c.mobs.add(mob); // the wave isn't over until every one of these is gone
        c.level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + 1, mob.getZ(),
                40, 0.3, 0.6, 0.3, 0.1);
    }

    private static void armor(ServerLevel level, Mob mob) {
        give(level, mob, EquipmentSlot.HEAD, Items.IRON_HELMET, Enchantments.PROTECTION, 3);
        give(level, mob, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE, Enchantments.PROTECTION, 3);
        give(level, mob, EquipmentSlot.LEGS, Items.IRON_LEGGINGS, Enchantments.PROTECTION, 2);
        give(level, mob, EquipmentSlot.FEET, Items.IRON_BOOTS, Enchantments.PROTECTION, 2);
    }

    private static void give(ServerLevel level, Mob mob, EquipmentSlot slot, Item item,
            ResourceKey<Enchantment> enchantment, int strength) {
        ItemStack stack = new ItemStack(item);
        enchant(level, stack, enchantment, strength);
        mob.setItemSlot(slot, stack);
        mob.setDropChance(slot, 0); // gear is never dropped
    }

    private static void enchant(ServerLevel level, ItemStack stack, ResourceKey<Enchantment> key, int strength) {
        level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key)
                .ifPresent(holder -> stack.enchant(holder, strength));
    }

    private static void effect(Mob mob, net.minecraft.core.Holder<MobEffect> effect, int amplifier) {
        mob.addEffect(new MobEffectInstance(effect, 20 * 60 * 10, amplifier));
    }

    private static void boost(Mob mob, double factor) {
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        health.setBaseValue(health.getBaseValue() * factor);
        mob.setHealth(mob.getMaxHealth());
    }

    private static void reward(Challenge c) {
        ItemStack prize = switch (c.reward) {
            case 0 -> {
                ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
                switch (c.level.getRandom().nextInt(4)) {
                    case 0 -> enchant(c.level, book, Enchantments.MENDING, 1);
                    case 1 -> enchant(c.level, book, Enchantments.SHARPNESS, 5);
                    case 2 -> enchant(c.level, book, Enchantments.PROTECTION, 4);
                    default -> enchant(c.level, book, Enchantments.EFFICIENCY, 5);
                }
                yield book;
            }
            case 1 -> new ItemStack(Items.ARROW, 32);
            case 2 -> new ItemStack(Items.GOLDEN_APPLE, 3);
            case 3 -> new ItemStack(Items.DIAMOND_SWORD);
            case 4 -> new ItemStack(Items.NETHERITE_SCRAP, 2);
            case 5 -> new ItemStack(Items.DIAMOND, 8);
            default -> new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
        };
        removeLabel(c.level, c.pos);
        c.level.setBlock(c.pos, Blocks.AIR.defaultBlockState(), 3);
        ItemEntity item = new ItemEntity(c.level, c.pos.getX() + 0.5, c.pos.getY() + 1, c.pos.getZ() + 0.5, prize);
        item.setDeltaMovement(Vec3.ZERO);
        c.level.addFreshEntity(item);
        sound(c.level, c.pos, "ui.toast.challenge_complete", 1.0F);
    }

    private static net.minecraft.world.entity.EntityType<?> type(String name) {
        return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(name));
    }

    private static void sound(ServerLevel level, BlockPos pos, String name, float pitch) {
        FinisherEffects.sound(level, Vec3.atCenterOf(pos), name, pitch);
    }
}
