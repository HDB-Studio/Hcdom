package cn.lunadeer.dominion.handler;

import cn.lunadeer.dominion.api.dtos.PlayerDTO;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.providers.PlayerProvider;
import org.jetbrains.annotations.NotNull;

import java.util.Comparator;
import java.util.List;

public final class PlayerProviderHandler extends PlayerProvider {
    public PlayerProviderHandler() {
        instance = this;
    }

    @Override
    public @NotNull List<PlayerDTO> getKnownPlayers() {
        return CacheManager.instance.getPlayerCache().getPlayers().stream()
                .sorted(Comparator.comparing(PlayerDTO::getLastKnownName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
