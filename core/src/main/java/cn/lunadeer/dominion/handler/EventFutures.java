package cn.lunadeer.dominion.handler;

import java.util.concurrent.CompletableFuture;

/**
 * Helpers for the result future that a {@code *Event} exposes through
 * {@code getFutureToComplete()}.
 */
final class EventFutures {

    private EventFutures() {
    }

    /**
     * Completes the event's own future with {@code null} and returns it.
     * <p>
     * A cancelled operation must settle the same future the provider returns; otherwise
     * listeners waiting in {@code afterCreated}/{@code afterModified} would never be called
     * while the caller already received a completed result.
     *
     * @param future the event future owned by the event instance
     * @param <T>    the result type
     * @return the same future, completed with {@code null}
     */
    static <T> CompletableFuture<T> completeCancelled(CompletableFuture<T> future) {
        future.complete(null);
        return future;
    }
}
