package cn.lunadeer.dominion.utils.chestui;

import cn.lunadeer.dominion.utils.chestui.config.ChestUiConfig;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.scheduler.CancellableTask;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Chat based text input.
 * <p>
 * The player types the answer in chat; any movement cancels the pending input.
 */
final class ChatInputService implements Listener {
    static final long TIMEOUT_TICKS = 20L * 60L;

    private record Request(Consumer<String> success, Runnable cancel, CancellableTask timeout) {
    }

    private final Map<UUID, Request> requests = new ConcurrentHashMap<>();
    private final ChestUiConfig config;

    ChatInputService(ChestUiConfig config) {
        this.config = config;
    }

    void request(Player player, String hint, Consumer<String> success, Runnable cancel) {
        cancel(player.getUniqueId(), false);
        Notification.info(player, hint + " " + config.text("input.cancel-hint"));
        CancellableTask timeout = Scheduler.runTaskLater(() -> {
            Request removed = requests.remove(player.getUniqueId());
            if (removed == null) return;
            Scheduler.runEntityTask(() -> {
                Notification.warn(player, config.text("input.timeout"));
                removed.cancel().run();
            }, player);
        }, TIMEOUT_TICKS);
        requests.put(player.getUniqueId(), new Request(success, cancel, timeout));
    }

    void cancel(UUID player, boolean invoke) {
        Request request = requests.remove(player);
        if (request == null) return;
        if (request.timeout() != null) request.timeout().cancel();
        if (invoke) request.cancel().run();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Request request = requests.remove(event.getPlayer().getUniqueId());
        if (request == null) return;
        event.setCancelled(true);
        if (request.timeout() != null) request.timeout().cancel();
        Scheduler.runEntityTask(() -> request.success().accept(event.getMessage()), event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Request request = requests.get(player.getUniqueId());
        if (request == null) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) return;
        // Only a block-level move cancels, so tiny head/cursor shakes do not abort the input.
        if (Objects.equals(from.getWorld(), to.getWorld())
                && from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        requests.remove(player.getUniqueId());
        if (request.timeout() != null) request.timeout().cancel();
        Notification.warn(player, config.text("input.cancelled"));
        request.cancel().run();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancel(event.getPlayer().getUniqueId(), false);
    }
}
