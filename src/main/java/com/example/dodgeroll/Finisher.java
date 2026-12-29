package com.example.dodgeroll;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.example.dodgeroll.mixin.LivingEntityInvoker;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Soften up a creature or player with a weapon, then land a fatal axe crit to unlock a finisher. */
final class Finisher {
    private static final int HITS_NEEDED = 3;
    private static final int PROMPT_TICKS = 100;      // 5 s to choose
    private static final double XP_BONUS = 0.2;
    private static final float EXTRA_LOOT_CHANCE = 0.3F;

    private static final Map<String, Integer> HITS = new HashMap<>();   // player + mob
    private static final Map<UUID, Attack> ATTACKS = new HashMap<>();   // last melee per player
    private static final Map<UUID, Pending> PENDING = new HashMap<>();  // per player
    private static LivingEntity executing; // the one currently allowed to die
    private static final Map<UUID, Long> SAFE_UNTIL = new HashMap<>(); // performer protection

    private record Attack(UUID target, long time, float healthBefore, boolean axeCrit) {}

    private static final class Pending {
        ServerPlayer player;
        LivingEntity mob; // the victim
        boolean hadNoAi;
        Vec3 spot;        // where the victim is held
        FinisherType type;
        long expires;
        long startedAt = -1; // set once the finisher is chosen
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(FinisherPromptPayload.TYPE, FinisherPromptPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FinisherPlayPayload.TYPE, FinisherPlayPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(FinisherChoosePayload.TYPE, FinisherChoosePayload.CODEC);

        AttackEntityCallback.EVENT.register((user, level, hand, target, hit) -> {
            if (!(user instanceof ServerPlayer player) || player.isSpectator()) return InteractionResult.PASS;

            Pending pending = PENDING.get(player.getUUID());
            if (pending != null && pending.mob == target) {
                // A second left-click kills it the normal way.
                if (pending.startedAt < 0) {
                    PENDING.remove(player.getUUID());
                    kill(pending);
                    send(player, new FinisherPromptPayload(-1));
                }
                return InteractionResult.SUCCESS;
            }

            if (target instanceof LivingEntity living) {
                ItemStack held = player.getMainHandItem();
                boolean crit = player.getAttackStrengthScale(0.5F) > 0.9F && player.fallDistance > 0
                        && !player.onGround() && !player.onClimbable() && !player.isInWater()
                        && !player.hasEffect(MobEffects.BLINDNESS) && !player.isPassenger()
                        && !player.isSprinting();
                ATTACKS.put(player.getUUID(), new Attack(target.getUUID(), player.level().getGameTime(),
                        living.getHealth(), crit && held.is(ItemTags.AXES)));
            }
            return InteractionResult.PASS;
        });

        // Count melee hits with any weapon, and arrows or thrown tridents.
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (taken <= 0 || !(source.getEntity() instanceof ServerPlayer player)) return;
            boolean melee = source.getDirectEntity() == player && typeFor(player.getMainHandItem()) != null
                    && !player.getMainHandItem().is(ItemTags.AXES);
            if (melee || source.getDirectEntity() instanceof Projectile) {
                HITS.merge(key(player, entity), 1, Integer::sum);
            }
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity == executing || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
            // No damage to someone while they perform a finisher (or from its landing).
            if (entity.level().getGameTime() < SAFE_UNTIL.getOrDefault(entity.getUUID(), 0L)) return false;
            for (Pending p : PENDING.values()) {
                if (p.mob != entity) continue;
                // A normal hit from the prompted player (spears too) means "just kill it".
                if (p.startedAt < 0 && source.getDirectEntity() == p.player) p.expires = 0;
                return false;
            }
            return true;
        });

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity == executing) return true;
            // Mobs and players only, so armor stands don't count.
            if (!(entity instanceof Mob || entity instanceof ServerPlayer)
                    || !(source.getEntity() instanceof ServerPlayer player)) return true;

            LivingEntity mob = entity;
            Attack attack = attackOn(player, mob, source);
            boolean earned = attack != null && attack.axeCrit()
                    && HITS.getOrDefault(key(player, mob), 0) >= HITS_NEEDED
                    && attack.healthBefore() <= mob.getMaxHealth() / 2
                    && !PENDING.containsKey(player.getUUID())
                    && ServerPlayNetworking.canSend(player, FinisherPromptPayload.TYPE);
            if (!earned) return true;

            Pending pending = new Pending();
            pending.player = player;
            pending.mob = mob;
            pending.hadNoAi = mob instanceof Mob m && m.isNoAi();
            pending.spot = mob.position();
            pending.expires = mob.level().getGameTime() + PROMPT_TICKS;
            PENDING.put(player.getUUID(), pending);
            mob.setHealth(1);
            stun(mob, true); // held still while you decide
            send(player, new FinisherPromptPayload(mob.getId()));
            return false;
        });

        ServerPlayNetworking.registerGlobalReceiver(FinisherChoosePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            Pending pending = PENDING.get(player.getUUID());
            if (pending == null || pending.startedAt >= 0 || !player.isAlive()
                    || pending.mob.level() != player.level() || player.distanceTo(pending.mob) > 6) return;
            FinisherType type = typeFor(player.getMainHandItem());
            if (type == null) return;

            long now = player.level().getGameTime();
            pending.type = type;
            pending.startedAt = now;
            SAFE_UNTIL.put(player.getUUID(), now + type.length + 40);
            FinisherPlayPayload play = new FinisherPlayPayload(player.getId(), pending.mob.getId(), type.ordinal());
            send(player, play);
            for (ServerPlayer other : PlayerLookup.tracking(player)) {
                if (other != player) send(other, play);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> PENDING.values().removeIf(pending -> {
            LivingEntity mob = pending.mob;
            if (mob.isRemoved() || !mob.isAlive()) {
                stun(mob, pending.hadNoAi);
                return true;
            }
            long now = mob.level().getGameTime();
            boolean gone = pending.player.hasDisconnected() || !pending.player.isAlive()
                    || pending.player.level() != mob.level();
            if (mob instanceof ServerPlayer victim) victim.teleportTo(pending.spot.x, pending.spot.y, pending.spot.z);

            if (pending.startedAt >= 0 && !gone) {
                int tick = (int) (now - pending.startedAt);
                pending.player.resetFallDistance();
                FinisherEffects.tick(pending.type, pending.player, mob, tick);
                if (tick < pending.type.killAt) return false;
                finish(pending);
            } else if (gone || now >= pending.expires) {
                kill(pending);
                send(pending.player, new FinisherPromptPayload(-1));
            } else {
                return false;
            }
            return true;
        }));

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) ->
                HITS.keySet().removeIf(k -> k.endsWith(entity.getUUID().toString())));

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            PENDING.values().forEach(p -> stun(p.mob, p.hadNoAi));
            SAFE_UNTIL.clear();
            PENDING.clear();
            HITS.clear();
            ATTACKS.clear();
        });
    }

    static boolean isPerforming(ServerPlayer player) {
        Pending pending = PENDING.get(player.getUUID());
        return pending != null && pending.startedAt >= 0;
    }

    private static FinisherType typeFor(ItemStack held) {
        if (held.is(ItemTags.AXES)) return FinisherType.AXE;
        if (held.is(ItemTags.SWORDS)) return FinisherType.SWORD;
        if (held.is(ItemTags.SPEARS)) return FinisherType.SPEAR;
        if (held.is(Items.TRIDENT)) return FinisherType.TRIDENT;
        if (held.is(Items.MACE)) return FinisherType.MACE;
        if (held.is(Items.BOW) || held.is(Items.CROSSBOW)) return FinisherType.RANGED;
        return null; // fists and everything else
    }

    private static void stun(LivingEntity entity, boolean noAi) {
        if (entity instanceof Mob mob) mob.setNoAi(noAi);
    }

    private static Attack attackOn(ServerPlayer player, LivingEntity target, DamageSource source) {
        Attack attack = ATTACKS.get(player.getUUID());
        boolean matches = attack != null && source.getDirectEntity() == player
                && attack.target().equals(target.getUUID())
                && attack.time() == player.level().getGameTime();
        return matches ? attack : null;
    }

    private static String key(ServerPlayer player, LivingEntity mob) {
        return player.getUUID() + ":" + mob.getUUID();
    }

    private static void kill(Pending pending) {
        LivingEntity mob = pending.mob;
        ServerLevel level = (ServerLevel) mob.level();
        ServerPlayer player = pending.player;
        DamageSource source = player.hasDisconnected() || player.level() != level
                ? level.damageSources().generic()
                : level.damageSources().playerAttack(player);
        stun(mob, pending.hadNoAi);
        executing = mob;
        mob.hurtServer(level, source, 10000);
        executing = null;
    }

    private static void finish(Pending pending) {
        LivingEntity mob = pending.mob;
        ServerPlayer player = pending.player;
        ServerLevel level = (ServerLevel) mob.level();

        if (pending.type == FinisherType.AXE) {
            FinisherEffects.sound(level, mob.position(), "entity.player.attack.sweep", 0.6F);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, mob.getX(), mob.getEyeY(), mob.getZ(), 1, 0, 0, 0, 0);
            dropHead(level, mob);
        }

        int bonus = (int) Math.ceil(mob.getExperienceReward(level, player) * XP_BONUS);
        ExperienceOrb.award(level, mob.position(), bonus);
        if (level.getRandom().nextFloat() < EXTRA_LOOT_CHANCE) {
            ((LivingEntityInvoker) mob).dodgeroll$dropLoot(level, level.damageSources().playerAttack(player), true);
        }
        kill(pending);
    }

    /** A head that flies off and vanishes. It's only a visual and can't be picked up. */
    private static void dropHead(ServerLevel level, LivingEntity mob) {
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
        Item head = switch (type) {
            case "zombie", "zombie_villager", "husk", "drowned" -> Items.ZOMBIE_HEAD;
            case "skeleton", "stray", "bogged", "parched" -> Items.SKELETON_SKULL;
            case "wither_skeleton" -> Items.WITHER_SKELETON_SKULL;
            case "zombified_piglin" -> Items.PIGLIN_HEAD;
            case "player" -> Items.PLAYER_HEAD;
            default -> null;
        };
        if (head == null) return;

        ItemEntity flying = new ItemEntity(level, mob.getX(), mob.getEyeY(), mob.getZ(), new ItemStack(head));
        flying.setDeltaMovement(level.getRandom().nextDouble() * 0.3 - 0.15, 0.45,
                level.getRandom().nextDouble() * 0.3 - 0.15);
        flying.setNeverPickUp();
        level.addFreshEntity(flying);
        HEADS.put(flying, level.getGameTime() + 30);
    }

    private static final Map<ItemEntity, Long> HEADS = new HashMap<>();

    static {
        ServerTickEvents.END_SERVER_TICK.register(server -> HEADS.entrySet().removeIf(entry -> {
            ItemEntity head = entry.getKey();
            if (head.level().getGameTime() < entry.getValue()) return false;
            head.discard();
            return true;
        }));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            HEADS.keySet().forEach(ItemEntity::discard);
            HEADS.clear();
        });
    }

    private static void send(ServerPlayer to, CustomPacketPayload payload) {
        if (!to.hasDisconnected()) ServerPlayNetworking.send(to, payload);
    }
}
