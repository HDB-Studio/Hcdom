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
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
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
        EnvFlag flag = spawnFlag(entity, event.getSpawnReason().name());
        if (flag == null) return;
        ProtectionSupport.denyEnvironment(entity.getLocation(), flag, event);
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
        // Spawners ("SPAWNER", "TRIAL_SPAWNER") are intentionally unrestricted, so they
        // are missing from this switch and fall through to the default branch.
        return switch (spawnReason) {
            case "NATURAL", "JOCKEY", "CHUNK_GEN", "LIGHTNING", "PATROL", "RAID",
                 "VILLAGE_INVASION", "VILLAGE_DEFENSE", "REINFORCEMENTS" ->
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
