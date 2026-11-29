package cn.lunadeer.dominion.handler;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.events.PlayerMoveInDominionEvent;
import cn.lunadeer.dominion.events.PlayerMoveOutDominionEvent;
import cn.lunadeer.dominion.events.dominion.DominionCreateEvent;
import cn.lunadeer.dominion.events.dominion.modify.DominionReSizeEvent;
import cn.lunadeer.dominion.utils.BoundaryEffectRenderer;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Shows the boundary particle effects:
 * <ul>
 *   <li>a personal 15-block frame whenever the player enters or leaves a claim;</li>
 *   <li>the {@code show_border} ring, seen by nearby players, on the same crossing;</li>
 *   <li>a gold preview after creating or expanding a claim and a red preview after
 *   contracting it.</li>
 * </ul>
 * The preview callbacks complete on the database thread, so the actual drawing is scheduled
 * back onto the operator's own entity scheduler.
 */
public class BoundaryEffectListener implements Listener {

    public BoundaryEffectListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMoveIn(PlayerMoveInDominionEvent event) {
        if (event.getDominion() == null) {
            return;
        }
        BoundaryEffectRenderer.showCrossing(event.getPlayer(), event.getDominion(),
                isBorderEnabled(event.getDominion()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMoveOut(PlayerMoveOutDominionEvent event) {
        if (event.getDominion() == null) {
            return;
        }
        BoundaryEffectRenderer.showCrossing(event.getPlayer(), event.getDominion(),
                isBorderEnabled(event.getDominion()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreate(DominionCreateEvent event) {
        if (!(event.getOperator() instanceof Player operator)) {
            return;
        }
        event.afterCreated(created -> {
            if (created == null) {
                return;
            }
            Scheduler.runEntityTask(() -> BoundaryEffectRenderer.showCreationPreview(
                    operator, created.getWorld(), created.getCuboid()), operator);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onResize(DominionReSizeEvent event) {
        if (!(event.getOperator() instanceof Player operator)) {
            return;
        }
        DominionReSizeEvent.DIRECTION direction = event.getDirection();
        if (direction == DominionReSizeEvent.DIRECTION.UP
                || direction == DominionReSizeEvent.DIRECTION.DOWN) {
            // Vertical resizes are rejected by the provider handler; no horizontal strip.
            return;
        }
        boolean expand = event.getType() == DominionReSizeEvent.TYPE.EXPAND;
        var oldCuboid = event.getOldCuboid();
        event.afterModified(resized -> {
            if (resized == null) {
                return;
            }
            Scheduler.runEntityTask(() -> BoundaryEffectRenderer.showResizePreview(
                    operator, resized.getWorld(), oldCuboid, resized.getCuboid(), expand), operator);
        });
    }

    /**
     * Reads the border display flag with the flag's default applied when the dominion has no
     * stored value (older dominions never persisted this flag). A globally disabled flag
     * means "not restricted", so the ring stays visible.
     */
    private static boolean isBorderEnabled(DominionDTO dominion) {
        if (!Flags.SHOW_BORDER.getEnable()) {
            return true;
        }
        Boolean stored = dominion.getEnvironmentFlagValue().get(Flags.SHOW_BORDER);
        return stored == null ? Flags.SHOW_BORDER.getDefaultValue() : stored;
    }
}
