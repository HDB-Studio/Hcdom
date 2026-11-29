package cn.lunadeer.dominion.handler;

import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.events.PlayerCrossDominionBorderEvent;
import cn.lunadeer.dominion.events.PlayerMoveInDominionEvent;
import cn.lunadeer.dominion.events.PlayerMoveOutDominionEvent;
import cn.lunadeer.dominion.managers.PlayerSkinRefreshManager;
import cn.lunadeer.dominion.utils.MessageDisplay;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import static cn.lunadeer.dominion.managers.HooksManager.setPlaceholder;

public class CacheEventHandler implements Listener {

    @EventHandler
    public void onPlayerMoveInDominion(PlayerMoveInDominionEvent event) {
        XLogger.debug("PlayerMoveInDominionEvent called.");
        // show message
        MessageDisplay.show(event.getPlayer(), MessageDisplay.Place.valueOf(Configuration.pluginMessage.enterLeaveDisplayPlace.toUpperCase()),
                setPlaceholder(
                        event.getPlayer(),
                        event.getDominion().getJoinMessage()
                                .replace("{DOM}", event.getDominion().getName())
                                .replace("{OWNER}", CacheManager.instance.getPlayerName(event.getDominion().getOwner()))
                                .replace("{PLAYER}", event.getPlayer().getName())
                )
        );
        playBorderSound(event.getPlayer(), Configuration.pluginMessage.enterSound);
        // The boundary particles are drawn by BoundaryEffectListener so the frame and the
        // show_border ring share one implementation.
    }

    @EventHandler
    public void onPlayerMoveOutDominion(PlayerMoveOutDominionEvent event) {
        XLogger.debug("PlayerMoveOutDominionEvent called.");
        if (event.getDominion() == null) return;
        // show message
        MessageDisplay.show(event.getPlayer(), MessageDisplay.Place.valueOf(Configuration.pluginMessage.enterLeaveDisplayPlace.toUpperCase()),
                setPlaceholder(
                        event.getPlayer(),
                        event.getDominion().getLeaveMessage()
                                .replace("{DOM}", event.getDominion().getName())
                                .replace("{OWNER}", CacheManager.instance.getPlayerName(event.getDominion().getOwner()))
                                .replace("{PLAYER}", event.getPlayer().getName())
                )
        );
        playBorderSound(event.getPlayer(), Configuration.pluginMessage.leaveSound);
        // The boundary particles are drawn by BoundaryEffectListener.
    }

    private static void playBorderSound(Player player, String soundKey) {
        if (soundKey == null || soundKey.isBlank()) {
            return;
        }
        player.playSound(player.getLocation(), soundKey,
                (float) Configuration.pluginMessage.enterLeaveSoundVolume,
                (float) Configuration.pluginMessage.enterLeaveSoundPitch);
    }

    @EventHandler
    public void onPlayerCrossDominionBorderEvent(PlayerCrossDominionBorderEvent event) {
        XLogger.debug("PlayerCrossDominionBorderEvent called.");
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // The player row may have to be created or updated, which hits the database. Doing it
        // on the join thread would block the tick for the duration of a slow query.
        Scheduler.runTaskAsync(() -> {
            try {
                CacheManager.instance.updatePlayerName(player);
            } catch (Exception e) {
                XLogger.error(e);
                return;
            }
            if (PlayerSkinRefreshManager.instance != null) {
                PlayerSkinRefreshManager.instance.enqueue(player);
            }
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        CacheManager.instance.resetPlayerCurrentDominionId(event.getPlayer());
    }

}
