package cn.moonhades.dominionaddon;

import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;

/** Verifies that the pinned Dominion build still owns the restored native flags. */
final class DominionIceSnowVerifier {

    private static final String NATURAL_CHANGES_PACKAGE =
            "cn.lunadeer.dominion.v1_20_1.events.environment.NaturalChanges.";

    private DominionIceSnowVerifier() {
    }

    static void verify(JavaPlugin dominion) {
        requireRegistered(
                BlockFadeEvent.getHandlerList(),
                dominion,
                NATURAL_CHANGES_PACKAGE + "IceMelt"
        );
        requireRegistered(
                BlockFadeEvent.getHandlerList(),
                dominion,
                NATURAL_CHANGES_PACKAGE + "SnowMelt"
        );
        requireRegistered(
                BlockFormEvent.getHandlerList(),
                dominion,
                NATURAL_CHANGES_PACKAGE + "IceForm"
        );
        requireRegistered(
                BlockFormEvent.getHandlerList(),
                dominion,
                NATURAL_CHANGES_PACKAGE + "SnowAccumulation"
        );
    }

    private static void requireRegistered(
            HandlerList handlers,
            JavaPlugin dominion,
            String listenerClassName
    ) {
        boolean registered = Arrays.stream(handlers.getRegisteredListeners())
                .filter(listener -> listener.getPlugin() == dominion)
                .map(RegisteredListener::getListener)
                .anyMatch(listener -> listener.getClass().getName().equals(listenerClassName));
        if (!registered) {
            throw new IllegalStateException(
                    "Dominion 冰雪监听器没有注册，不能恢复对应权限：" + listenerClassName
            );
        }
    }
}
