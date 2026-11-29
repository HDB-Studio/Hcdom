package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Applies the projectile-driven mechanism switches.
 * <p>
 * Bukkit has no "which projectile pressed this button/target" event, so a redstone change is
 * correlated with nearby projectiles (same best-effort approach as the pressure-plate switch).
 * Wind-charge interactions are blocked by cancelling the block hit; the server skips the
 * block interaction when the hit is cancelled.
 */
public class MechanismTriggerProtectionListener implements Listener {

    /** Projectiles that can activate a target block, matched by type name. */
    private static final Set<String> TARGET_PROJECTILES = Set.of(
            "ARROW", "SPECTRAL_ARROW", "TRIDENT", "SNOWBALL", "EGG", "ENDER_PEARL",
            "EXPERIENCE_BOTTLE", "SPLASH_POTION", "LINGERING_POTION", "FIREBALL",
            "FIREWORK", "LLAMA_SPIT", "EYE_OF_ENDER");

    public MechanismTriggerProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRedstone(BlockRedstoneEvent event) {
        // Only the rising edge can be a new activation.
        if (event.getNewCurrent() <= event.getOldCurrent()) {
            return;
        }
        Block block = event.getBlock();
        if (isButton(block.getType())) {
            denyButton(event, block);
        } else if (block.getType() == Material.TARGET) {
            denyTarget(event, block);
        }
    }

    private void denyButton(BlockRedstoneEvent event, Block block) {
        if (!Flags.BUTTON_PROJECTILE.getEnable()) {
            return;
        }
        if (!hasNearbyProjectile(block)) {
            return;
        }
        if (ProtectionSupport.isAllowed(block, Flags.BUTTON_PROJECTILE)) {
            return;
        }
        event.setNewCurrent(event.getOldCurrent());
        XLogger.debug("Blocked projectile button press at {0}", block.getLocation());
    }

    private void denyTarget(BlockRedstoneEvent event, Block block) {
        if (!Flags.TARGET_PROJECTILE.getEnable()) {
            return;
        }
        if (!hasNearbyTargetTrigger(block)) {
            return;
        }
        if (ProtectionSupport.isAllowed(block, Flags.TARGET_PROJECTILE)) {
            return;
        }
        event.setNewCurrent(event.getOldCurrent());
        XLogger.debug("Blocked target block activation at {0}", block.getLocation());
    }

    /**
     * Handles projectile hits on target blocks and wind-charge interactions with buttons,
     * doors and similar blocks.
     * <p>
     * The target-block check uses the actual hit block instead of guessing from nearby
     * entities. Cancelling a block hit makes the server skip the interaction with the hit
     * block; the explosion and its damage still run.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Block block = event.getHitBlock();
        if (block == null) {
            return;
        }
        Projectile projectile = event.getEntity();
        if (block.getType() == Material.TARGET && isTargetProjectile(projectile.getType().name())) {
            if (Flags.TARGET_PROJECTILE.getEnable()
                    && !ProtectionSupport.isAllowed(block, Flags.TARGET_PROJECTILE)) {
                event.setCancelled(true);
                XLogger.debug("Blocked projectile target hit at {0}", block.getLocation());
            }
            return;
        }
        if (!isInteractable(block.getType())) {
            return;
        }
        EnvFlag flag = windChargeFlag(projectile.getType().name(), shooterType(projectile));
        if (flag == null || !flag.getEnable()) {
            return;
        }
        if (ProtectionSupport.isAllowed(block, flag)) {
            return;
        }
        event.setCancelled(true);
        XLogger.debug("Blocked wind-charge interaction at {0}", block.getLocation());
    }

    private static boolean hasNearbyProjectile(Block block) {
        for (Entity entity : block.getWorld().getNearbyEntities(block.getBoundingBox().expand(2.0))) {
            if (entity instanceof Projectile) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasNearbyTargetTrigger(Block block) {
        for (Entity entity : block.getWorld().getNearbyEntities(block.getBoundingBox().expand(2.0))) {
            if (entity instanceof Projectile projectile
                    && isTargetProjectile(projectile.getType().name())) {
                return true;
            }
            if (entity instanceof Player player && player.isGliding()) {
                return true;
            }
        }
        return false;
    }

    /** Returns the wind-charge interaction switch for this projectile/shooter pair. */
    static @Nullable EnvFlag windChargeFlag(String projectileType, @Nullable String shooterType) {
        if ("BREEZE_WIND_CHARGE".equals(projectileType)) {
            return Flags.BREEZE_WIND_CHARGE_INTERACT;
        }
        if (!"WIND_CHARGE".equals(projectileType)) {
            return null;
        }
        return "BREEZE".equals(shooterType)
                ? Flags.BREEZE_WIND_CHARGE_INTERACT
                : Flags.WIND_CHARGE_INTERACT;
    }

    /** Returns whether the projectile type can activate a target block. */
    static boolean isTargetProjectile(String projectileType) {
        return TARGET_PROJECTILES.contains(projectileType);
    }

    /** Returns whether a wind charge can interact with this block type. */
    static boolean isInteractable(Material type) {
        if (type == Material.LEVER || type == Material.BELL
                || type == Material.CANDLE || isButton(type)
                || type.name().endsWith("_DOOR") || type.name().endsWith("_TRAPDOOR")
                || type.name().endsWith("_FENCE_GATE") || type.name().endsWith("_PRESSURE_PLATE")
                || type.name().endsWith("_CANDLE") || type.name().endsWith("_CANDLE_CAKE")) {
            return true;
        }
        return false;
    }

    /** Returns whether the material is a button; matched by name so no server registry is needed. */
    static boolean isButton(Material type) {
        return type.name().endsWith("_BUTTON");
    }

    private static @Nullable String shooterType(Projectile projectile) {
        if (projectile.getShooter() instanceof Entity shooter) {
            return shooter.getType().name();
        }
        return null;
    }
}
