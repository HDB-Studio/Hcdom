package cn.lunadeer.dominion.cache;

import cn.lunadeer.dominion.cache.server.DominionCache;
import cn.lunadeer.dominion.cache.server.ServerCache;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The consumer must refresh the cache of the server that owns the entity, which is not
 * necessarily the server that produced the change.
 */
class CacheSyncTargetTest {

    @Test
    void updateIsAppliedToTheOwningServersCache() {
        ServerCache cache = mock(ServerCache.class);
        DominionCache dominions = mock(DominionCache.class);
        when(cache.getDominionCache()).thenReturn(dominions);

        CacheSyncManager manager = new CacheSyncManager();

        manager.applyUpdate(cache, "dominion", 42, "UPSERT");
        verify(dominions).load(42);

        manager.applyUpdate(cache, "dominion", 42, "DELETE");
        verify(dominions).delete(42);
    }
}
