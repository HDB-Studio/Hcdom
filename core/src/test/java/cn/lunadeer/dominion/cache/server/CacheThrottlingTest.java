package cn.lunadeer.dominion.cache.server;

import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mockStatic;

/**
 * R09: single-record loads and deletions are security-relevant and must apply immediately,
 * while the expensive full reload is allowed to be throttled and deferred to the scheduler.
 */
class CacheThrottlingTest {

    private static class RecordingCache extends Cache {
        final AtomicInteger fullLoads = new AtomicInteger();
        final AtomicInteger singleLoads = new AtomicInteger();
        final AtomicInteger deletes = new AtomicInteger();

        @Override
        void loadExecution() {
            fullLoads.incrementAndGet();
        }

        @Override
        void loadExecution(Integer idToLoad) {
            singleLoads.incrementAndGet();
        }

        @Override
        void deleteExecution(Integer idToDelete) {
            deletes.incrementAndGet();
        }
    }

    @Test
    void deleteAndSingleLoadApplyImmediatelyInsideThrottleWindow() {
        RecordingCache cache = new RecordingCache();
        // First touch resets the throttle timestamp so the following calls are inside the window.
        cache.load(1);
        cache.delete(2);
        cache.load(3);

        assertEquals(2, cache.singleLoads.get(), "single-record loads must never be coalesced");
        assertEquals(1, cache.deletes.get(), "deletions must take effect immediately");
        assertEquals(0, cache.fullLoads.get(), "single-record work must not degrade into a full reload");
    }

    @Test
    void fullLoadInsideThrottleWindowIsDeferredToScheduler() {
        try (MockedStatic<Scheduler> scheduler = mockStatic(Scheduler.class);
             MockedStatic<XLogger> logger = mockStatic(XLogger.class)) {
            RecordingCache cache = new RecordingCache();
            cache.load(1); // reset timestamp so we are now inside the throttle window
            cache.load();  // full reload must be deferred, not run synchronously

            assertEquals(0, cache.fullLoads.get(),
                    "full reload must not run synchronously inside the throttle window");
            scheduler.verify(() -> Scheduler.runTaskLaterAsync(any(Runnable.class), anyLong()));
        }
    }

    @Test
    void firstFullLoadRunsImmediately() {
        try (MockedStatic<XLogger> logger = mockStatic(XLogger.class)) {
            RecordingCache cache = new RecordingCache();
            // The timestamp starts at 0, so the very first full reload is not throttled.
            cache.load();

            assertEquals(1, cache.fullLoads.get());
        }
    }
}
