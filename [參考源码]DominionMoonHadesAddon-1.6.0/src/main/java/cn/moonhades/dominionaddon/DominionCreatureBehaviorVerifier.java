package cn.moonhades.dominionaddon;

import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;

/** Verifies that every retained Dominion creature behavior still has its native listener. */
final class DominionCreatureBehaviorVerifier {

    private static final String CREATURE_BEHAVIOR_PACKAGE =
            "cn.lunadeer.dominion.v1_20_1.events.environment.CreatureBehavior.";
    private static final String EXPLOSIONS_PACKAGE =
            "cn.lunadeer.dominion.v1_20_1.events.environment.Explosions.";

    private DominionCreatureBehaviorVerifier() {
    }

    static void verify(JavaPlugin dominion) {
        requireRegistered(
                EntityTeleportEvent.getHandlerList(),
                dominion,
                CREATURE_BEHAVIOR_PACKAGE + "EnderManTeleport"
        );
        requireRegistered(
                EntityChangeBlockEvent.getHandlerList(),
                dominion,
                CREATURE_BEHAVIOR_PACKAGE + "WitherBreakBlock"
        );
        requireRegistered(
                EntityExplodeEvent.getHandlerList(),
                dominion,
                EXPLOSIONS_PACKAGE + "DragonBreakBlock"
        );
        requireRegistered(
                EntityDeathEvent.getHandlerList(),
                dominion,
                CREATURE_BEHAVIOR_PACKAGE + "MobDropItem.MobDropItemPaper"
        );
        requireRegistered(
                EntityInteractEvent.getHandlerList(),
                dominion,
                CREATURE_BEHAVIOR_PACKAGE + "MobTrample"
        );
    }

    private static void requireRegistered(
            HandlerList handlers,
            JavaPlugin dominion,
            String listenerClassName
    ) {
        boolean registeredByDominion = HandlerList.getRegisteredListeners(dominion).stream()
                .map(RegisteredListener::getListener)
                .anyMatch(listener -> listener.getClass().getName().equals(listenerClassName));
        if (!registeredByDominion) {
            throw new IllegalStateException(
                    "Dominion 生物行为监听器没有注册，不能保留对应权限：" + listenerClassName
            );
        }

        boolean registeredForExpectedEvent = Arrays.stream(handlers.getRegisteredListeners())
                .filter(listener -> listener.getPlugin() == dominion)
                .map(RegisteredListener::getListener)
                .anyMatch(listener -> listener.getClass().getName().equals(listenerClassName));
        if (!registeredForExpectedEvent) {
            throw new IllegalStateException(
                    "Dominion 生物行为监听器的事件类型与 4.9.4 不一致：" + listenerClassName
            );
        }
    }
}
