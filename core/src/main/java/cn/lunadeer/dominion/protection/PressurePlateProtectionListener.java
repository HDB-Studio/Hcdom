package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Applies the pressure-plate switches for projectiles, mobs and dropped items.
 * <p>
 * Bukkit has no "who triggered this pressure plate" event, so the redstone change is
 * correlated with the entities currently standing on the plate. This is an approximation and
 * is documented as such; player activation keeps using {@code PlayerInteractEvent}.
 */
public class PressurePlateProtectionListener implements Listener {

    public PressurePlateProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRedstone(BlockRedstoneEvent event) {
        // Only the rising edge can be a new activation.
        if (event.getNewCurrent() <= event.getOldCurrent()) {
            return;
        }
        if (!Flags.TRIG_PRESSURE_PROJ.getEnable() && !Flags.TRIG_PRESSURE_MOB.getEnable()
                && !Flags.TRIG_PRESSURE_DROP.getEnable()) {
            return;
        }
        Block block = event.getBlock();
        if (!Tag.PRESSURE_PLATES.isTagged(block.getType())) {
            return;
        }
        // Only look upwards: an entity under the plate (minecart, item) must not be treated as
        // its activator.
        for (Entity entity : block.getWorld().getNearbyEntities(
                block.getBoundingBox().expand(0.15, 1.0, 0.15, 0.15, 0, 0.15))) {
            EnvFlag flag = pressureFlagFor(entity);
            if (flag == null || !flag.getEnable()) {
                continue;
            }
            if (!ProtectionSupport.isAllowed(block, flag)) {
                event.setNewCurrent(event.getOldCurrent());
                XLogger.debug("Blocked {0} pressure plate activation by {1} at {2}",
                        flag.getFlagName(), entity.getType(), block.getLocation());
                return;
            }
        }
    }

    /** Returns the switch that governs this entity on a pressure plate, or {@code null}. */
    static @Nullable EnvFlag pressureFlagFor(@Nullable Entity entity) {
        if (entity == null || entity instanceof Player) {
            return null;
        }
        if (entity instanceof Projectile) {
            return Flags.TRIG_PRESSURE_PROJ;
        }
        if (entity instanceof Item) {
            return Flags.TRIG_PRESSURE_DROP;
        }
        if (entity instanceof LivingEntity) {
            return Flags.TRIG_PRESSURE_MOB;
        }
        return null;
    }
}
