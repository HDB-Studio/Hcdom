package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.misc.Others;
import org.bukkit.Location;
import org.bukkit.block.Block;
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
}
