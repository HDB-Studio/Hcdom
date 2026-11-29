package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.misc.Others;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Shared helpers for the built-in protection listeners.
 * <p>
 * All checks go through {@link Others}, which already resolves the dominion at a location,
 * applies world-wide flags, honours administrator bypass and cancels the event on denial.
 */
public final class ProtectionSupport {

    private ProtectionSupport() {
    }

    /**
     * Cancels the event and notifies the player when they lack the privilege flag.
     *
     * @return {@code true} when the action was denied and the event cancelled
     */
    public static boolean denyPlayer(@Nullable Player player, @Nullable Location location,
                                     @NotNull PriFlag flag, @NotNull Cancellable event) {
        if (player == null || location == null || location.getWorld() == null) return false;
        return !Others.checkPrivilegeFlag(location, flag, player, event);
    }

    /**
     * Cancels the event silently when the environment flag is disabled at the location.
     * Used for non-player driven changes such as fire spread, flow, pistons and explosions.
     *
     * @return {@code true} when the action was denied and the event cancelled
     */
    public static boolean denyEnvironment(@Nullable Location location, @NotNull EnvFlag flag,
                                          @NotNull Cancellable event) {
        if (location == null || location.getWorld() == null) return false;
        return !Others.checkEnvironmentFlag(location, flag, event);
    }

    /**
     * Checks an environment flag without an event, for bulk filtering such as explosions.
     *
     * @return {@code true} when the change is allowed at that block
     */
    public static boolean isAllowed(@NotNull Block block, @NotNull EnvFlag flag) {
        return Others.checkEnvironmentFlag(block.getLocation(), flag, null);
    }

    /**
     * Applies the ghast branch switch on top of the general fireball switch.
     * <p>
     * Only a large fireball actually shot by a ghast counts as a ghast source. A fire charge
     * fired by a player is the same {@code LargeFireball} entity, so the shooter must be
     * inspected instead of the entity type name.
     *
     * @param location the affected location
     * @param source   the exploding or damaging entity
     * @return {@code true} when the ghast branch switch forbids the change here
     */
    public static boolean deniesGhast(@Nullable Location location, @Nullable Entity source) {
        if (!isGhastFireball(source)) return false;
        if (location == null || location.getWorld() == null) return false;
        return !Others.checkEnvironmentFlag(location, Flags.GHAST_DAMAGE, null);
    }

    /** Returns whether the entity is a large fireball whose shooter is a ghast. */
    public static boolean isGhastFireball(@Nullable Entity source) {
        return source instanceof Fireball fireball && fireball.getShooter() instanceof Ghast;
    }
}
