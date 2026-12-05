package cn.moonhades.dominionaddon;

import org.bukkit.entity.AbstractWindCharge;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;
import java.util.List;

/**
 * Dominion 4.9.4 treats every Fireball subtype as a destructive fireball.
 * Paper's AbstractWindCharge extends Fireball too, but its block trigger must
 * not depend on fireball block-damage permission. Filter only that exact
 * native listener, preserving its priority, cancellation and all other events.
 */
final class DominionWindChargeBridge {

    private static final String LISTENER_CLASS =
            "cn.lunadeer.dominion.v1_20_1.events.environment.Explosions.FireballExplode";

    private RegisteredListener original;
    private RegisteredListener replacement;

    void install(JavaPlugin dominion) {
        if (original != null) {
            throw new IllegalStateException("风弹与火球监听桥接已经安装。");
        }
        HandlerList handlers = EntityExplodeEvent.getHandlerList();
        List<RegisteredListener> matches = Arrays.stream(handlers.getRegisteredListeners())
                .filter(listener -> listener.getPlugin() == dominion
                        && listener.getListener().getClass().getName().equals(LISTENER_CLASS))
                .toList();
        if (matches.size() != 1) {
            throw new IllegalStateException("Dominion 4.9.4 火球爆炸监听器数量应为 1，实际为 "
                    + matches.size() + "；拒绝在未知结构上桥接。");
        }
        RegisteredListener nativeListener = matches.getFirst();
        RegisteredListener filtered = new RegisteredListener(
                nativeListener.getListener(),
                (listener, event) -> {
                    if (!isWindChargeExplosion(event)) {
                        nativeListener.callEvent(event);
                    }
                },
                nativeListener.getPriority(),
                nativeListener.getPlugin(),
                nativeListener.isIgnoringCancelled()
        );
        handlers.unregister(nativeListener);
        handlers.register(filtered);
        original = nativeListener;
        replacement = filtered;
    }

    static boolean isWindChargeExplosion(Event event) {
        return event instanceof EntityExplodeEvent explosion
                && explosion.getEntity() instanceof AbstractWindCharge;
    }

    void restore() {
        if (original == null) {
            return;
        }
        HandlerList handlers = EntityExplodeEvent.getHandlerList();
        handlers.unregister(replacement);
        if (original.getPlugin().isEnabled()) {
            handlers.register(original);
        }
        original = null;
        replacement = null;
    }
}
