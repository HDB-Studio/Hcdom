package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import io.papermc.paper.event.entity.ItemTransportingEntityValidateTargetEvent;
import org.bukkit.Tag;
import org.bukkit.entity.CopperGolem;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;

/** Enforces the creature-behavior flags that Dominion 4.9.4 does not provide. */
final class CreatureBehaviorGuard implements Listener {

    private final DominionAPI api;

    CreatureBehaviorGuard(DominionAPI api) {
        this.api = api;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMobDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Mob)) {
            return;
        }
        if (!api.checkEnvironmentFlag(
                event.getEntity().getLocation(),
                CreatureBehaviorFlags.MOB_DROP_EXPERIENCE
        )) {
            event.setDroppedExp(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreatureChangeBlock(EntityChangeBlockEvent event) {
        EntityType entityType = event.getEntityType();
        EnvFlag flag = null;
        if (entityType == EntityType.ENDERMAN) {
            flag = CreatureBehaviorFlags.ENDER_MAN_MOVE_BLOCK;
        } else if (entityType == EntityType.VILLAGER
                && (Tag.CROPS.isTagged(event.getBlock().getType())
                || Tag.CROPS.isTagged(event.getTo()))) {
            flag = CreatureBehaviorFlags.VILLAGER_FARMING;
        } else if (entityType == EntityType.SHEEP
                && Tag.EDIBLE_FOR_SHEEP.isTagged(event.getBlock().getType())) {
            flag = CreatureBehaviorFlags.SHEEP_EAT_GRASS;
        }

        if (flag != null && !api.checkEnvironmentFlag(event.getBlock().getLocation(), flag)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMobPickupGroundItem(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) {
            return;
        }

        EntityType entityType = mob.getType();
        if (CreatureBehaviorFlags.doesNotUsePickupFallback(entityType)) {
            return;
        }
        EnvFlag flag = CreatureBehaviorFlags.pickupFlag(entityType);
        if (flag == null) {
            flag = CreatureBehaviorFlags.OTHER_MOB_PICKUP_ITEM;
        }
        if (!api.checkEnvironmentFlag(event.getItem().getLocation(), flag)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCopperGolemValidateContainer(ItemTransportingEntityValidateTargetEvent event) {
        if (!(event.getEntity() instanceof CopperGolem)) {
            return;
        }
        if (!api.checkEnvironmentFlag(
                event.getBlock().getLocation(),
                CreatureBehaviorFlags.COPPER_GOLEM_SORT_ITEMS
        )) {
            event.setAllowed(false);
        }
    }
}
