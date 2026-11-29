package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import io.papermc.paper.event.entity.EntityMoveEvent;
import org.bukkit.Location;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Applies the creature movement switches ({@code animal_move} / {@code monster_move}).
 * <p>
 * Paper's {@link EntityMoveEvent} is used because Bukkit has no equivalent per-entity move
 * event. The listener is only registered on Paper servers.
 */
public class CreatureMoveProtectionListener implements Listener {

    public CreatureMoveProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(EntityMoveEvent event) {
        // Movement events fire very often; nothing to do while both switches are hidden.
        if (!Flags.ANIMAL_MOVE.getEnable() && !Flags.MONSTER_MOVE.getEnable()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player) {
            return;
        }
        EnvFlag flag = moveFlag(entity);
        if (flag == null || !flag.getEnable()) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        ProtectionSupport.denyEnvironment(to, flag, event);
    }

    /** Returns the movement switch that governs this entity, or {@code null}. */
    static @Nullable EnvFlag moveFlag(@Nullable Entity entity) {
        if (entity instanceof Monster) {
            return Flags.MONSTER_MOVE;
        }
        if (entity instanceof Animals) {
            return Flags.ANIMAL_MOVE;
        }
        return null;
    }
}
