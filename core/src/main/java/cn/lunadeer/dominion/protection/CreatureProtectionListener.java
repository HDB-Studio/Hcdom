package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Guards creature lifecycle behavior inside a dominion: spawning, breeding, allay item pickup
 * and items dropped by creatures.
 * <p>
 * These flags previously had no listener at all, so enabling or disabling them in the menu had
 * no effect. Spawn reasons are matched by name because {@code TRIAL_SPAWNER} only exists on
 * newer server versions than the lowest API this module compiles against.
 */
public class CreatureProtectionListener implements Listener {

    public CreatureProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        LivingEntity entity = event.getEntity();
        String reason = event.getSpawnReason().name();
        // The spawner switch is a master gate: disabling it stops every spawner in the
        // dominion, including creatures that have no dedicated spawn switch.
        if (isSpawnerReason(reason)) {
            ProtectionSupport.denyEnvironment(entity.getLocation(), Flags.SPAWNER_SPAWN, event);
            if (event.isCancelled()) return;
        }
        EnvFlag flag = spawnFlag(entity, reason);
        if (flag == null) return;
        ProtectionSupport.denyEnvironment(entity.getLocation(), flag, event);
    }

    /** Returns whether the spawn reason comes from a normal or trial spawner block. */
    static boolean isSpawnerReason(String spawnReason) {
        return "SPAWNER".equals(spawnReason) || "TRIAL_SPAWNER".equals(spawnReason);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAllayPickup(EntityPickupItemEvent event) {
        // Player pickups are handled by PlayerAttemptPickupItemEvent with the player privilege.
        if (!(event.getEntity() instanceof Allay allay)) return;
        ProtectionSupport.denyEnvironment(allay.getLocation(), Flags.ALLAY_PICKUP_ITEM, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreatureDropItem(EntityDropItemEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof Player) return;
        ProtectionSupport.denyEnvironment(entity.getLocation(), Flags.MOB_DROP_ITEM, event);
    }

    /**
     * Guards projectiles launched by non-player creatures.
     * <p>
     * A breeze wind charge has its own switch, which wins over the generic mob projectile
     * switch; every other creature projectile uses {@code mob_projectile}.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        if (!(projectile.getShooter() instanceof LivingEntity shooter) || shooter instanceof Player) {
            return;
        }
        String projectileType = projectile.getType().name();
        String shooterType = shooter.getType().name();
        ProtectionSupport.denyEnvironment(projectile.getLocation(),
                projectileLaunchFlag(projectileType, shooterType), event);
    }

    /**
     * Returns the switch guarding a non-player projectile launch.
     * <p>
     * A breeze wind charge has its own switch, which wins over the generic mob projectile
     * switch; every other creature projectile uses {@code mob_projectile}.
     */
    static @Nullable EnvFlag projectileLaunchFlag(String projectileType, String shooterType) {
        if ("BREEZE_WIND_CHARGE".equals(projectileType)
                || ("WIND_CHARGE".equals(projectileType) && "BREEZE".equals(shooterType))) {
            return Flags.BREEZE_SHOOT_WIND_CHARGE;
        }
        return Flags.MOB_PROJECTILE;
    }

    /** Guards copper golems interacting with containers. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCopperGolemInteract(EntityInteractEvent event) {
        if (!"COPPER_GOLEM".equals(event.getEntity().getType().name())) {
            return;
        }
        ProtectionSupport.denyEnvironment(event.getBlock().getLocation(), Flags.COPPER_GOLEM_CHEST, event);
    }

    /** Guards ominous item spawner entities. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOminousSpawn(EntitySpawnEvent event) {
        if (!"OMINOUS_ITEM_SPAWNER".equals(event.getEntity().getType().name())) {
            return;
        }
        ProtectionSupport.denyEnvironment(event.getLocation(), Flags.OMINOUS_SPAWN, event);
    }

    /**
     * Maps a spawning creature and its spawn reason to the matching environment flag.
     *
     * @return the flag guarding this spawn, or {@code null} for reasons that are not configurable
     */
    static @Nullable EnvFlag spawnFlag(LivingEntity entity, String spawnReason) {
        // Bosses are not part of the generic monster rule; each has its own switch.
        if (entity instanceof EnderDragon) return Flags.DRAGON_SPAWN;
        if (entity instanceof Wither) return Flags.WITHER_SPAWN;
        // Endermen are monsters but keep their own switch, so they can be controlled
        // independently from the generic monster spawning rules.
        boolean enderman = entity instanceof Enderman;
        boolean animal = entity instanceof Animals;
        boolean villager = entity instanceof AbstractVillager;
        boolean monster = entity instanceof Monster;
        if (!animal && !villager && !monster) return null;
        // Spawner-driven spawns follow the same per-creature switch as natural spawning;
        // the separate spawner master switch is checked before this mapping runs.
        return switch (spawnReason) {
            case "NATURAL", "JOCKEY", "CHUNK_GEN", "LIGHTNING", "PATROL", "RAID",
                 "VILLAGE_INVASION", "VILLAGE_DEFENSE", "REINFORCEMENTS",
                 "SPAWNER", "TRIAL_SPAWNER" ->
                    enderman ? Flags.ENDER_MAN_SPAWN
                            : animal ? Flags.ANIMAL_SPAWN
                            : villager ? Flags.VILLAGER_SPAWN : Flags.MONSTER_SPAWN;
            // Animals are no longer guarded here: an egg is a player action, not an
            // environmental spawn, and the animal switch duplicated the breeding rules.
            case "SPAWNER_EGG" ->
                    enderman ? Flags.ENDER_MAN_SPAWN
                            : villager ? Flags.VILLAGER_SPAWN_EGG
                            : monster ? Flags.MONSTER_SPAWN_EGG : null;
            case "BREEDING" ->
                    animal ? Flags.ANIMAL_BREED : villager ? Flags.VILLAGER_BREED : null;
            default -> null;
        };
    }
}
