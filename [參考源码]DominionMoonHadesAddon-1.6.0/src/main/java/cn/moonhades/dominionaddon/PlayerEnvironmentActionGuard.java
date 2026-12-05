package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.player.PlayerInteractEvent;

final class PlayerEnvironmentActionGuard implements Listener {

    private final DominionAPI api;

    PlayerEnvironmentActionGuard(DominionAPI api) {
        this.api = api;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFrostWalkerIce(EntityBlockFormEvent event) {
        if (!event.getNewState().getType().name().endsWith("ICE")) {
            return;
        }

        boolean allowed;
        if (event.getEntity() instanceof Player player) {
            allowed = api.checkPrivilegeFlagSilence(
                    event.getBlock().getLocation(),
                    AddonFlags.PLAYER_FROST_WALKER_ICE,
                    player
            );
        } else {
            allowed = api.checkEnvironmentFlag(
                    event.getBlock().getLocation(),
                    AddonFlags.NON_PLAYER_FROST_WALKER_ICE
            );
        }
        if (!allowed) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerTrample(PlayerInteractEvent event) {
        if (event.getAction() != Action.PHYSICAL) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.FARMLAND) {
            return;
        }
        if (!api.checkPrivilegeFlagSilence(
                block.getLocation(),
                AddonFlags.PLAYER_TRAMPLE_FARMLAND,
                event.getPlayer()
        )) {
            event.setCancelled(true);
        }
    }
}
