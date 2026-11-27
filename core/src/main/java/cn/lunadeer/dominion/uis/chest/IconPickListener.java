package cn.lunadeer.dominion.uis.chest;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.providers.DominionProvider;
import cn.lunadeer.dominion.utils.Notification;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles the "pick an icon from the world" step started from the icon picker menu.
 * <p>
 * Right click a block to use it as the icon, left click anywhere to cancel and return to the
 * appearance menu. The block is only inspected, never broken or modified.
 */
public final class IconPickListener implements Listener {

    private static final long TIMEOUT_MS = 30_000L;
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    private record Pending(Integer dominionId, long expiresAt) {
    }

    /**
     * Marks the player as waiting to pick a block in the world.
     *
     * @param player   the player
     * @param dominion the dominion whose icon will be replaced
     */
    public static void await(Player player, DominionDTO dominion) {
        PENDING.put(player.getUniqueId(), new Pending(dominion.getId(), System.currentTimeMillis() + TIMEOUT_MS));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Pending pending = PENDING.get(event.getPlayer().getUniqueId());
        if (pending == null) return;
        Action action = event.getAction();
        boolean leftClick = action == Action.LEFT_CLICK_BLOCK || action == Action.LEFT_CLICK_AIR;
        boolean rightClick = action == Action.RIGHT_CLICK_BLOCK;
        if (!leftClick && !rightClick) return;
        // Both clicks are consumed: left click must not start breaking the block.
        event.setCancelled(true);
        PENDING.remove(event.getPlayer().getUniqueId());
        Player player = event.getPlayer();
        if (pending.expiresAt() < System.currentTimeMillis()) {
            Notification.warn(player, Language.dominionProviderHandlerText.iconPickTimeout);
            reopen(player, pending);
            return;
        }
        if (leftClick) {
            Notification.warn(player, Language.dominionProviderHandlerText.iconPickCancelled);
            reopen(player, pending);
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null) {
            reopen(player, pending);
            return;
        }
        DominionAPI api = DominionAPI.getInstance();
        if (api == null) return;
        DominionDTO dominion = api.getDominion(pending.dominionId());
        if (dominion == null) return;
        Material material = block.getType();
        if (!material.isItem()) {
            Notification.error(player, Language.dominionProviderHandlerText.setIconFailed,
                    dominion.getName(), Language.dominionProviderHandlerText.iconNotItem);
            reopen(player, pending);
            return;
        }
        DominionProvider.getInstance().setDominionIcon(player, dominion, new ItemStack(material))
                .thenAccept(updated -> {
                    if (updated != null) DominionChestUi.openAppearance(player, updated.getId());
                });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        PENDING.remove(event.getPlayer().getUniqueId());
    }

    private static void reopen(Player player, Pending pending) {
        DominionChestUi.openAppearance(player, pending.dominionId());
    }
}
