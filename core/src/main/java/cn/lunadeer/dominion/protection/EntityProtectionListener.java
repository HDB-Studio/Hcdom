package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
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
        if (!(event.getDamager() instanceof Player player)) {
            if (event.getDamager() instanceof Projectile projectile) {
                handleProjectileDamage(event, projectile);
            } else if (event.getDamager() instanceof Monster && event.getEntity() instanceof Player victim) {
                // Monster -> player damage was never checked before, so "Monster Kill Player"
                // could not protect anyone.
                ProtectionSupport.denyEnvironment(victim.getLocation(), Flags.MONSTER_DAMAGE, event);
            }
            return;
        }
        Entity victim = event.getEntity();
        if (victim instanceof Player) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.PVP, event);
        } else if (victim instanceof Monster) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.MONSTER_KILLING, event);
        } else if (victim instanceof AbstractVillager) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.VILLAGER_KILLING, event);
        } else if (victim instanceof Animals) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.ANIMAL_KILLING, event);
        } else if (victim instanceof ArmorStand) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.ARMOR_STAND_PLAYER_DAMAGE, event);
        } else if (victim instanceof ItemFrame) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.ITEM_FRAME_CONTENT, event);
        } else if (victim instanceof Hanging) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.HANGING_ENTITY_PLAYER_DAMAGE, event);
        }
    }

    /**
     * Projectiles are attributed to their shooter; a projectile without a player shooter
     * (dispenser, mob) cannot be judged by player flags and is left alone.
     */
    private static void handleProjectileDamage(EntityDamageByEntityEvent event, Projectile projectile) {
        if (!(projectile.getShooter() instanceof Player player)) return;
        Entity victim = event.getEntity();
        if (victim instanceof ArmorStand) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.ARMOR_STAND_PROJECTILE_BREAK, event);
        } else if (victim instanceof Hanging) {
            ProtectionSupport.denyPlayer(player, victim.getLocation(), Flags.HANGING_ENTITY_PROJECTILE_BREAK, event);
        }
    }

    /**
     * Applies the per-source explosion damage flags. Block damage is filtered by
     * {@link ExplosionProtectionListener}; entity damage is decided here.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplosionDamage(EntityDamageByEntityEvent event) {
        boolean armorStand = event.getEntity() instanceof ArmorStand;
        boolean hanging = event.getEntity() instanceof Hanging;
        EnvFlag flag = switch (event.getDamager().getType().name()) {
            // Creepers and wither skulls have a single switch covering every damage target.
            case "CREEPER", "SULFUR_CUBE" -> Flags.CREEPER_EXPLODE;
            case "TNT", "TNT_MINECART" -> armorStand ? Flags.TNT_DAMAGE_ARMOR_STAND
                    : hanging ? Flags.TNT_DAMAGE_HANGING_ENTITY : Flags.TNT_DAMAGE_ENTITY;
            case "WITHER_SKULL" -> Flags.WITHER_EXPLODE;
            case "ENDER_CRYSTAL" -> armorStand ? Flags.ENDER_CRYSTAL_DAMAGE_ARMOR_STAND
                    : hanging ? Flags.ENDER_CRYSTAL_DAMAGE_HANGING_ENTITY : Flags.ENDER_CRYSTAL_DAMAGE_ENTITY;
            case "FIREBALL", "SMALL_FIREBALL", "DRAGON_FIREBALL" -> armorStand ? Flags.FIREBALL_DAMAGE_ARMOR_STAND
                    : hanging ? Flags.FIREBALL_DAMAGE_HANGING_ENTITY : Flags.FIREBALL_DAMAGE_ENTITY;
            // Firework damage has no decorative-entity variant in the flag set.
            case "FIREWORK", "FIREWORK_ROCKET" -> armorStand || hanging ? null : Flags.FIREWORK_DAMAGE_ENTITY;
            default -> null;
        };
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
            // An explosion source can remove a hanging entity without a player being involved.
            EnvFlag flag = explosionHangingFlag(event.getRemover().getType().name());
            if (flag != null) {
                ProtectionSupport.denyEnvironment(hanging.getLocation(), flag, event);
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
            case "TNT", "TNT_MINECART" -> Flags.TNT_DAMAGE_HANGING_ENTITY;
            case "WITHER_SKULL" -> Flags.WITHER_EXPLODE;
            case "ENDER_CRYSTAL" -> Flags.ENDER_CRYSTAL_DAMAGE_HANGING_ENTITY;
            case "FIREBALL", "SMALL_FIREBALL", "DRAGON_FIREBALL" -> Flags.FIREBALL_DAMAGE_HANGING_ENTITY;
            default -> null;
        };
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleDestroy(VehicleDestroyEvent event) {
        if (!(event.getAttacker() instanceof Player player)) return;
        ProtectionSupport.denyPlayer(player, event.getVehicle().getLocation(), Flags.VEHICLE_DESTROY, event);
    }
}
