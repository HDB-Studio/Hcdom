package cn.moonhades.dominionaddon;

import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;

/**
 * Replaces Dominion 4.9.4's landing-only gravity-block listener while this
 * add-on is enabled.
 *
 * <p>The original LOWEST listener converts a denied falling block into an item
 * before a later listener can preserve the entity. The add-on owns the same
 * native {@code gravity_block} flag, tracks the whole flight and cancels a
 * denied landing without deleting the falling-block entity. Only this exact
 * versioned Dominion listener is detached; it is restored if the add-on is
 * disabled while Dominion remains enabled.</p>
 */
final class DominionGravityBlockBridge {

    private static final String DOMINION_LISTENER_CLASS =
            "cn.lunadeer.dominion.v1_20_1.events.environment.NaturalChanges.GravityBlock";

    private JavaPlugin dominion;
    private Listener originalListener;
    private boolean takenOver;

    void takeOver(JavaPlugin dominionPlugin) {
        Objects.requireNonNull(dominionPlugin, "dominionPlugin");
        if (takenOver) {
            throw new IllegalStateException("Dominion 下落方块监听器已经由附属接管。");
        }

        Set<Listener> matches = Collections.newSetFromMap(new IdentityHashMap<>());
        for (RegisteredListener registered
                : EntityChangeBlockEvent.getHandlerList().getRegisteredListeners()) {
            if (registered.getPlugin() == dominionPlugin
                    && registered.getListener().getClass().getName()
                    .equals(DOMINION_LISTENER_CLASS)) {
                matches.add(registered.getListener());
            }
        }
        if (matches.size() != 1) {
            throw new IllegalStateException("Dominion 4.9.4 下落方块监听器数量应为 1，实际为 "
                    + matches.size() + "；拒绝在未知结构上接管。");
        }

        dominion = dominionPlugin;
        originalListener = matches.iterator().next();
        HandlerList.unregisterAll(originalListener);
        takenOver = true;
    }

    void restore() {
        if (!takenOver) {
            return;
        }
        takenOver = false;
        if (dominion != null && dominion.isEnabled() && originalListener != null) {
            dominion.getServer().getPluginManager().registerEvents(originalListener, dominion);
        }
        dominion = null;
        originalListener = null;
    }
}
