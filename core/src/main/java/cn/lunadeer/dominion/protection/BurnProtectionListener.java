package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Applies the non-player burn switches: {@code burn_entity_fire} and {@code burn_entity_lava}.
 */
public class BurnProtectionListener implements Listener {

    public BurnProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) {
        if (!Flags.BURN_ENTITY_FIRE.getEnable()) {
            return;
        }
        if (event.getEntity() instanceof Player) {
            return;
        }
        ProtectionSupport.denyEnvironment(event.getEntity().getLocation(), Flags.BURN_ENTITY_FIRE, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBurnDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player) {
            return;
        }
        EnvFlag flag = burnFlagFor(event.getCause());
        if (flag == null || !flag.getEnable()) {
            return;
        }
        ProtectionSupport.denyEnvironment(event.getEntity().getLocation(), flag, event);
    }

    /** Maps a damage cause to the burn switch, or {@code null} for unrelated damage. */
    static @Nullable EnvFlag burnFlagFor(EntityDamageEvent.DamageCause cause) {
        return switch (cause) {
            case FIRE, FIRE_TICK -> Flags.BURN_ENTITY_FIRE;
            case LAVA, HOT_FLOOR -> Flags.BURN_ENTITY_LAVA;
            default -> null;
        };
    }
}
