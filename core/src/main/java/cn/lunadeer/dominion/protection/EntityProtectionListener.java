package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import org.bukkit.Location;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.Guardian;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Protects players, animals, villagers, decorative entities and vehicles inside a dominion.
 */
public class EntityProtectionListener implements Listener {

    public EntityProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        Entity victim = event.getEntity();
        if (!(damager instanceof Player player)) {
            // A projectile fired by a player is still a player action: route it through the same
            // privilege flags as a direct hit, otherwise pvp/monster_killing can be bypassed.
            Player shooter = playerShooter(damager);
            if (shooter != null) {
                routeProjectileDamage(shooter, victim, event);
                return;
            }
            // Special creature attacks (evoker fangs, warden sonic boom, guardian laser) get
            // their own switches and win over the general monster/decoration switches.
            EnvFlag specialFlag = specialAttackDamageFlag(event.getCause(), damager);
            if (specialFlag != null) {
                ProtectionSupport.denyEnvironment(victim.getLocation(), specialFlag, event);
                return;
            }
            // A dedicated explosion switch always wins over the general creature switches;
            // otherwise a false MONSTER_DAMAGE / ARMOR_STAND_MOB_DAMAGE could cancel the
            // event before CREEPER_EXPLODE, TNT_* or FIREBALL_* was ever evaluated.
            EnvFlag explosionFlag = explosionDamageFlag(victim, damager);
            if (explosionFlag != null) {
                if (ProtectionSupport.deniesGhast(victim.getLocation(), damager)) {
                    event.setCancelled(true);
                    return;
                }
                ProtectionSupport.denyEnvironment(victim.getLocation(), explosionFlag, event);
                return;
            }
            if (damager instanceof Monster && victim instanceof Player victimPlayer) {
                // Monster -> player damage was never checked before, so "Monster Kill Player"
                // could not protect anyone.
                ProtectionSupport.denyEnvironment(victimPlayer.getLocation(), Flags.MONSTER_DAMAGE, event);
            }
            // One switch covers every creature and creature projectile damaging decorative
            // entities and vehicles: armor stands, hanging entities, displays and boats/minecarts.
            if (isProtectedDecoration(victim) && isCreatureDamageSource(damager)) {
                ProtectionSupport.denyEnvironment(victim.getLocation(),
                        Flags.ARMOR_STAND_MOB_DAMAGE, event);
            }
            return;
        }
        if (victim instanceof Player victimPlayer) {
            ProtectionSupport.denyPlayer(player, victimPlayer.getLocation(), Flags.PVP, event);
        } else if (victim instanceof Monster) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.MONSTER_KILLING, event);
        } else if (victim instanceof AbstractVillager) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.VILLAGER_KILLING, event);
        } else if (victim instanceof Animals) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.ANIMAL_KILLING, event);
        } else if (victim instanceof ArmorStand) {
            // "Directly break armor stand" is its own node; the generic damage switch stays as a
            // second gate so either one can protect the entity.
            if (ProtectionSupport.denyPlayer(player, victim.getLocation(),
                    Flags.ARMOR_STAND_DIRECT_BREAK, event)) {
                return;
            }
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.ARMOR_STAND_PLAYER_DAMAGE, event);
        } else if (victim instanceof ItemFrame) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.ITEM_FRAME_CONTENT, event);
        } else if (victim instanceof Hanging) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.HANGING_ENTITY_PLAYER_DAMAGE, event);
        }
    }

    /** Returns the player who fired this projectile, or {@code null} for other damage sources. */
    static @Nullable Player playerShooter(Entity damager) {
        if (damager instanceof Projectile projectile
                && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }

    /** Applies the same player privilege flags to projectile damage as to a direct hit. */
    private static void routeProjectileDamage(Player player, Entity victim,
                                              EntityDamageByEntityEvent event) {
        PriFlag flag = projectileDamageFlag(victim);
        if (flag != null) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), flag, event);
        }
    }

    /** Returns the privilege flag guarding projectile damage against this victim. */
    static @Nullable PriFlag projectileDamageFlag(Entity victim) {
        if (victim instanceof Player) return Flags.PVP;
        if (victim instanceof Monster) return Flags.MONSTER_KILLING;
        if (victim instanceof AbstractVillager) return Flags.VILLAGER_KILLING;
        if (victim instanceof Animals) return Flags.ANIMAL_KILLING;
        if (victim instanceof ArmorStand) return Flags.ARMOR_STAND_PROJECTILE_BREAK;
        if (victim instanceof ItemFrame) return Flags.ITEM_FRAME_CONTENT;
        if (victim instanceof Hanging) return Flags.HANGING_ENTITY_PROJECTILE_BREAK;
        if (victim instanceof Vehicle) return Flags.VEHICLE_DESTROY;
        return null;
    }

    /**
     * Maps an exploding damager to the explosion damage flag for this victim.
     * <p>
     * Block damage is filtered by {@link ExplosionProtectionListener}; entity damage is
     * decided in {@link #onDamage} so the dedicated switch is evaluated before the general
     * creature switches.
     *
     * @return the flag that guards this damage, or {@code null} when the damager is not a
     *         configurable explosion source
     */
    static @Nullable EnvFlag explosionDamageFlag(Entity victim, Entity damager) {
        if (victim == null || damager == null) return null;
        return switch (damager.getType().name()) {
            // Creepers and wither skulls have a single switch covering every damage target.
            case "CREEPER", "SULFUR_CUBE" -> Flags.CREEPER_EXPLODE;
            // Explosion damage to ordinary entities, hanging entities and armor stands is one switch.
            case "TNT", "TNT_MINECART" -> Flags.TNT_DAMAGE_ENTITY;
            case "WITHER_SKULL" -> Flags.WITHER_BREAK_BLOCK;
            case "ENDER_CRYSTAL" -> Flags.ENDER_CRYSTAL_DAMAGE_ENTITY;
            case "FIREBALL", "SMALL_FIREBALL", "DRAGON_FIREBALL" -> Flags.FIREBALL_DAMAGE_ENTITY;
            // Fireworks have no decorative-entity variant; the firework switch covers every
            // victim so armor stands and hanging entities are not silently unprotected.
            case "FIREWORK", "FIREWORK_ROCKET" -> Flags.FIREWORK_DAMAGE_ENTITY;
            default -> null;
        };
    }

    /**
     * Maps a special creature attack to its dedicated switch.
     * <p>
     * The switch covers every victim, including decorative entities and vehicles, so it is
     * checked before {@code monster_damage} and {@code armor_stand_mob_damage}.
     *
     * @return the flag that guards this attack, or {@code null} for ordinary damage
     */
    static @Nullable EnvFlag specialAttackDamageFlag(@Nullable EntityDamageEvent.DamageCause cause,
                                                     @Nullable Entity damager) {
        if (damager instanceof EvokerFangs) {
            return Flags.EVOKER_FANGS_DAMAGE;
        }
        if (cause == EntityDamageEvent.DamageCause.SONIC_BOOM) {
            return Flags.WARDEN_SONIC_BOOM_DAMAGE;
        }
        if (damager instanceof Guardian) {
            return Flags.GUARDIAN_LASER_DAMAGE;
        }
        return null;
    }

    /** Endermen teleporting inside a dominion are governed by their own switch. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof Enderman)) return;
        Location destination = event.getTo();
        if (destination == null) return;
        ProtectionSupport.denyEnvironment(destination, Flags.ENDER_MAN_TELEPORT, event);
    }

    /**
     * Bed and respawn-anchor explosions damage entities through a plain block-explosion
     * event with no source entity. The recent source is resolved by the explosion listener.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplosionDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) return;
        EnvFlag flag = ExplosionProtectionListener.entityDamageFlag(event.getEntity().getLocation());
        if (flag == null) return;
        ProtectionSupport.denyEnvironment(event.getEntity().getLocation(), flag, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        Hanging hanging = event.getEntity();
        if (event.getRemover() instanceof Player player) {
            ProtectionSupport.denyPlayer(player, hanging.getLocation(), Flags.HANGING_ENTITY_DIRECT_BREAK, event);
        } else if (event.getRemover() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player player) {
            ProtectionSupport.denyPlayer(player, hanging.getLocation(), Flags.HANGING_ENTITY_PROJECTILE_BREAK, event);
        } else {
            // A dedicated explosion switch must win over the general creature switch; a creeper
            // is a LivingEntity, so checking the general flag first would hide CREEPER_EXPLODE.
            EnvFlag explosionFlag = explosionHangingFlag(event.getRemover().getType().name());
            if (explosionFlag != null) {
                if (ProtectionSupport.deniesGhast(hanging.getLocation(), event.getRemover())) {
                    event.setCancelled(true);
                    return;
                }
                ProtectionSupport.denyEnvironment(hanging.getLocation(), explosionFlag, event);
                return;
            }
            EnvFlag specialFlag = specialAttackDamageFlag(null, event.getRemover());
            if (specialFlag != null) {
                ProtectionSupport.denyEnvironment(hanging.getLocation(), specialFlag, event);
                return;
            }
            // A creature or its projectile can remove a hanging entity without a player.
            if (isCreatureDamageSource(event.getRemover())) {
                ProtectionSupport.denyEnvironment(hanging.getLocation(),
                        Flags.ARMOR_STAND_MOB_DAMAGE, event);
            }
        }
    }

    /**
     * Maps an exploding entity to its hanging-entity damage flag.
     *
     * @return the flag that guards this removal, or {@code null} when the remover is not one
     *         of the configurable explosion sources
     */
    static @Nullable EnvFlag explosionHangingFlag(String entityType) {
        return switch (entityType) {
            case "CREEPER", "SULFUR_CUBE" -> Flags.CREEPER_EXPLODE;
            case "TNT", "TNT_MINECART" -> Flags.TNT_DAMAGE_ENTITY;
            case "WITHER_SKULL" -> Flags.WITHER_BREAK_BLOCK;
            case "ENDER_CRYSTAL" -> Flags.ENDER_CRYSTAL_DAMAGE_ENTITY;
            case "FIREBALL", "SMALL_FIREBALL", "DRAGON_FIREBALL" -> Flags.FIREBALL_DAMAGE_ENTITY;
            default -> null;
        };
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleDestroy(VehicleDestroyEvent event) {
        Entity attacker = event.getAttacker();
        if (attacker == null) return;
        if (attacker instanceof Player player) {
            ProtectionSupport.denyPlayer(player, event.getVehicle().getLocation(),
                    Flags.VEHICLE_DESTROY, event);
            return;
        }
        EnvFlag explosionFlag = explosionDamageFlag(event.getVehicle(), attacker);
        if (explosionFlag != null) {
            if (ProtectionSupport.deniesGhast(event.getVehicle().getLocation(), attacker)) {
                event.setCancelled(true);
                return;
            }
            ProtectionSupport.denyEnvironment(event.getVehicle().getLocation(), explosionFlag, event);
            return;
        }
        EnvFlag specialFlag = specialAttackDamageFlag(null, attacker);
        if (specialFlag != null) {
            ProtectionSupport.denyEnvironment(event.getVehicle().getLocation(), specialFlag, event);
            return;
        }
        if (isCreatureDamageSource(attacker)) {
            ProtectionSupport.denyEnvironment(event.getVehicle().getLocation(),
                    Flags.ARMOR_STAND_MOB_DAMAGE, event);
        }
    }

    /** Armor stands, hanging entities, displays and boats/minecarts share one damage switch. */
    static boolean isProtectedDecoration(Entity victim) {
        return victim instanceof ArmorStand
                || victim instanceof Hanging
                || victim instanceof Display
                || victim instanceof Vehicle;
    }

    /**
     * Returns whether the damager is a non-player creature, its projectile, evoker fangs or a
     * firework. Explosives such as TNT or end crystals keep their dedicated explosion switches.
     */
    static boolean isCreatureDamageSource(Entity damager) {
        if (damager == null || damager instanceof Player) return false;
        if (damager instanceof Projectile projectile) {
            return !(projectile.getShooter() instanceof Player);
        }
        return damager instanceof LivingEntity || damager instanceof EvokerFangs;
    }
}
