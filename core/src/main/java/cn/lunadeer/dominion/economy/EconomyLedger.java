package cn.lunadeer.dominion.economy;

import cn.lunadeer.dominion.storage.repository.EconomyOperationRepository;
import cn.lunadeer.dominion.storage.repository.EconomyOperationRepository.OperationRow;
import cn.lunadeer.dominion.utils.VaultConnect.VaultConnect;
import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Records every money movement before it happens and settles it afterwards.
 * <p>
 * The plugin database and the external economy provider cannot share a transaction, so the
 * ledger is the substitute for atomicity: a charge is written as {@code PENDING}, the provider
 * is called, and the row is then moved to a terminal status. When the business write fails
 * after a successful charge, {@link #reverse(String, String)} pays the money back and marks the
 * row {@code REVERSED}; if even that fails the row becomes {@code MANUAL} and is reported at
 * startup for reconciliation instead of being retried blindly.
 */
public final class EconomyLedger {

    public enum Kind {
        /** Creating a dominion. */
        CLAIM,
        /** Enlarging a dominion. */
        EXPAND,
        /** Shrinking a dominion. */
        CONTRACT,
        /** Deleting a dominion. */
        DELETE
    }

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SETTLED = "SETTLED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_REVERSING = "REVERSING";
    public static final String STATUS_REVERSED = "REVERSED";
    public static final String STATUS_MANUAL = "MANUAL";

    private EconomyLedger() {
    }

    /**
     * Withdraws money and records the transaction.
     * <p>
     * The ledger row is written first: when the ledger itself is unavailable the money is not
     * moved at all, because an untraceable charge is worse than a failed purchase.
     *
     * @return the operation id, used to compensate a later business failure
     * @throws Exception when the provider rejects the transaction
     */
    public static @NotNull String charge(@NotNull Player player, @NotNull Kind kind, long chunks,
                                         double amount, @Nullable Integer dominionId) throws Exception {
        String operationId = UUID.randomUUID().toString();
        EconomyOperationRepository.insert(operationId, kind.name(), player.getUniqueId(),
                dominionId, chunks, amount, STATUS_PENDING);
        try {
            VaultConnect.instance.withdrawPlayer(player, amount);
        } catch (Exception e) {
            mark(operationId, STATUS_PENDING, STATUS_FAILED, e.getMessage());
            throw e;
        }
        mark(operationId, STATUS_PENDING, STATUS_SETTLED, null);
        return operationId;
    }

    /**
     * Deposits money and records the transaction.
     *
     * @param bestEffort when true, a provider failure is recorded as {@code MANUAL} and swallowed
     *                   because the territory change already happened and cannot be rolled back
     * @return the operation id when the deposit succeeded, or {@code null} when a best-effort
     *         deposit could not be completed and needs manual settlement
     * @throws Exception when {@code bestEffort} is false and the provider rejects the deposit
     */
    public static @Nullable String refund(@NotNull Player player, @NotNull Kind kind, long chunks,
                                          double amount, @Nullable Integer dominionId,
                                          boolean bestEffort) throws Exception {
        String operationId = UUID.randomUUID().toString();
        EconomyOperationRepository.insert(operationId, kind.name(), player.getUniqueId(),
                dominionId, chunks, amount, STATUS_PENDING);
        try {
            VaultConnect.instance.depositPlayer(player, amount);
        } catch (Exception e) {
            if (!bestEffort) {
                mark(operationId, STATUS_PENDING, STATUS_FAILED, e.getMessage());
                throw e;
            }
            mark(operationId, STATUS_PENDING, STATUS_MANUAL, "refund rejected: " + e.getMessage());
            XLogger.error("Refund of {0} for {1} failed and needs manual settlement: {2}",
                    amount, player.getName(), e.getMessage());
            return null;
        }
        mark(operationId, STATUS_PENDING, STATUS_SETTLED, null);
        return operationId;
    }

    /**
     * Pays back a settled charge because the business write did not happen.
     * <p>
     * Never retries a charge and never refunds twice: the row is claimed with an atomic
     * {@code SETTLED -> REVERSING} transition first, so only one caller can ever reach the
     * deposit. A claimed row that is not moved to {@code REVERSED} is reported at startup and
     * needs manual review instead of an automatic retry.
     *
     * @param operationId the id returned by {@link #charge}; {@code null} is a no-op
     * @param reason      why the business write failed, stored in the ledger
     */
    public static void reverse(@Nullable String operationId, @NotNull String reason) {
        if (operationId == null) return;
        OperationRow row;
        try {
            row = EconomyOperationRepository.select(operationId);
        } catch (Exception e) {
            XLogger.error("Failed to read economy operation {0} for reversal", operationId);
            XLogger.error(e);
            return;
        }
        if (row == null || !STATUS_SETTLED.equals(row.status())) {
            return;
        }
        Player player = Bukkit.getPlayer(row.playerUuid());
        if (player == null || !player.isOnline()) {
            mark(operationId, STATUS_SETTLED, STATUS_MANUAL, "player offline during reversal: " + reason);
            XLogger.warn("Cannot reverse economy operation {0}: player {1} is offline", operationId, row.playerUuid());
            return;
        }
        try {
            if (EconomyOperationRepository.transitionStatus(operationId, STATUS_SETTLED,
                    STATUS_REVERSING, "reversal claimed: " + reason) == 0) {
                // Another thread or process already claimed this refund.
                return;
            }
        } catch (Exception e) {
            XLogger.error("Failed to claim economy operation {0} for reversal", operationId);
            XLogger.error(e);
            return;
        }
        try {
            VaultConnect.instance.depositPlayer(player, row.amount());
            mark(operationId, STATUS_REVERSING, STATUS_REVERSED, reason);
        } catch (Exception e) {
            mark(operationId, STATUS_REVERSING, STATUS_MANUAL, reason + " | reversal failed: " + e.getMessage());
            XLogger.error("Reversal of economy operation {0} failed and needs manual settlement", operationId);
            XLogger.error(e);
        }
    }

    /** Links the operation to the dominion it paid for, once the insert produced an id. */
    public static void attachDominion(@Nullable String operationId, @Nullable Integer dominionId) {
        if (operationId == null || dominionId == null) return;
        try {
            EconomyOperationRepository.updateDominion(operationId, dominionId);
        } catch (Exception e) {
            XLogger.warn("Failed to link economy operation {0} to dominion {1}", operationId, dominionId);
        }
    }

    /** Marks an operation as needing a human decision instead of an automatic retry. */
    public static void markManual(@Nullable String operationId, @NotNull String reason) {
        if (operationId == null) return;
        mark(operationId, STATUS_SETTLED, STATUS_MANUAL, reason);
    }

    /**
     * Logs every operation that never reached a terminal state. Called once at startup; it only
     * reports, because blindly retrying charges or refunds is exactly what must not happen.
     */
    public static void reportUnsettled() {
        try {
            List<OperationRow> unsettled = new ArrayList<>();
            unsettled.addAll(EconomyOperationRepository.selectByStatus(STATUS_PENDING));
            unsettled.addAll(EconomyOperationRepository.selectByStatus(STATUS_REVERSING));
            unsettled.addAll(EconomyOperationRepository.selectByStatus(STATUS_MANUAL));
            if (unsettled.isEmpty()) {
                return;
            }
            XLogger.warn("{0} economy operation(s) are not settled and need review:", unsettled.size());
            for (OperationRow row : unsettled) {
                XLogger.warn("  {0} | {1} | player={2} | amount={3} | chunks={4} | dominion={5} | status={6} | {7}",
                        row.operationId(), row.kind(), row.playerUuid(), row.amount(), row.chunks(),
                        row.dominionId(), row.status(), row.detail());
            }
        } catch (Exception e) {
            XLogger.error("Failed to report unsettled economy operations");
            XLogger.error(e);
        }
    }

    /**
     * Moves the ledger row with a compare-and-set, so a result written by one flow can never
     * overwrite the state another flow already reached.
     */
    private static void mark(String operationId, String fromStatus, String toStatus, String detail) {
        try {
            int updated = EconomyOperationRepository.transitionStatus(
                    operationId, fromStatus, toStatus, detail);
            if (updated == 0) {
                XLogger.warn("Economy operation {0} is no longer {1}; skipped transition to {2}",
                        operationId, fromStatus, toStatus);
            }
        } catch (Exception e) {
            XLogger.error("Failed to set economy operation {0} to {1}", operationId, toStatus);
            XLogger.error(e);
        }
    }
}
