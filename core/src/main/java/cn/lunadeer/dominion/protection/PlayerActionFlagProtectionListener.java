package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.raid.RaidTriggerEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.block.Action;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Applies player action switches that are not covered by the block/entity interaction menus:
 * riding, vehicle placement, item placement, fishing, raids, cake, honey and tree planting.
 */
public class PlayerActionFlagProtectionListener implements Listener {

    public PlayerActionFlagProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (!(event.getEntered() instanceof Player player)) return;
        ProtectionSupport.denyPlayer(player, event.getVehicle().getLocation(), Flags.RIDING, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        Player player = event.getPlayer();
        if (player == null) return;
        PriFlag flag = placementFlag(event);
        if (flag == null) return;
        ProtectionSupport.denyPlayer(player, event.getEntity().getLocation(), flag, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.FISHING) return;
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getPlayer().getLocation(), Flags.HOOK, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRaidTrigger(RaidTriggerEvent event) {
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getPlayer().getLocation(), Flags.RAID, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        Material type = event.getClickedBlock().getType();
        PriFlag flag = type == Material.CAKE ? Flags.CAKE : honeyFlag(type);
        if (flag == null) return;
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getClickedBlock().getLocation(), flag, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!isTreePlant(event.getBlockPlaced().getType())) return;
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getBlockPlaced().getLocation(),
                Flags.PLANT_TREE, event);
    }

    static @Nullable PriFlag placementFlag(EntityPlaceEvent event) {
        if (event.getEntity() instanceof ArmorStand) return Flags.PLACE_ARMOR_STAND;
        if (event.getEntity() instanceof Boat || event.getEntity() instanceof Minecart) {
            return Flags.VEHICLE_SPAWN;
        }
        return null;
    }

    static @Nullable PriFlag honeyFlag(Material type) {
        String name = type.name();
        return "BEEHIVE".equals(name) || "BEE_NEST".equals(name) ? Flags.HONEY : null;
    }

    static boolean isTreePlant(Material type) {
        String name = type.name();
        return name.endsWith("_SAPLING") || "MANGROVE_PROPAGULE".equals(name);
    }
}
