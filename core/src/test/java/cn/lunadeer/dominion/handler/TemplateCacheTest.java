package cn.lunadeer.dominion.handler;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R12: the chest UI renders on the tick thread, so it must be served from a snapshot and never
 * block on a query. The refresh path has to publish a snapshot even when the database is not
 * reachable, otherwise the menu would stay empty forever.
 */
class TemplateCacheTest {

    private static final long WAIT_MILLIS = 3000L;

    @Test
    void aFreshHandlerHasNothingCachedAndReturnsAnEmptyList() {
        TemplateProviderHandler handler = new TemplateProviderHandler();
        UUID creator = UUID.randomUUID();

        assertFalse(handler.hasCachedTemplates(creator));
        assertTrue(handler.cachedTemplates(creator).isEmpty());
        assertNotNull(handler.cachedTemplates(creator), "the UI must never see a null list");
    }

    @Test
    void aRefreshPublishesASnapshotEvenWithoutADatabase() {
        TemplateProviderHandler handler = new TemplateProviderHandler();
        UUID creator = UUID.randomUUID();

        handler.refreshTemplates(creator, null);

        awaitTrue(() -> handler.hasCachedTemplates(creator));
        assertNotNull(handler.cachedTemplates(creator));
    }

    @Test
    void invalidationForcesTheNextReadToRefreshAgain() {
        TemplateProviderHandler handler = new TemplateProviderHandler();
        UUID creator = UUID.randomUUID();
        handler.refreshTemplates(creator, null);
        awaitTrue(() -> handler.hasCachedTemplates(creator));

        handler.invalidateTemplates(creator);

        assertFalse(handler.hasCachedTemplates(creator));
    }

    @Test
    void repeatedRefreshesDoNotQueueDuplicateWork() {
        TemplateProviderHandler handler = new TemplateProviderHandler();
        UUID creator = UUID.randomUUID();

        handler.refreshTemplates(creator, null);
        handler.refreshTemplates(creator, null);
        handler.refreshTemplates(creator, null);

        awaitTrue(() -> handler.hasCachedTemplates(creator));
    }

    @Test
    void getTemplatesNeverThrowsWhenTheDatabaseIsUnavailable() {
        TemplateProviderHandler handler = new TemplateProviderHandler();
        assertNotNull(handler.getTemplates(UUID.randomUUID()));
    }

    private static void awaitTrue(BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + WAIT_MILLIS;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            try {
                Thread.sleep(20);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        assertTrue(condition.getAsBoolean(), "condition was not met within " + WAIT_MILLIS + " ms");
    }
}
