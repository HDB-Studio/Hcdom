package cn.lunadeer.dominion.providers;

import cn.lunadeer.dominion.api.dtos.PlayerDTO;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * API operations for player data.
 * <p>
 * Read operations return snapshots.
 */
public abstract class PlayerProvider {
    /** The provider instance initialized by Dominion. */
    protected static PlayerProvider instance;

    /**
     * Gets the initialized provider instance.
     *
     * @return the provider, or {@code null} before Dominion initialization
     */
    public static PlayerProvider getInstance() {
        return instance;
    }

    /**
     * Gets all player records known to Dominion.
     *
     * @return known players, sorted by last known name
     */
    public abstract @NotNull List<PlayerDTO> getKnownPlayers();
}
