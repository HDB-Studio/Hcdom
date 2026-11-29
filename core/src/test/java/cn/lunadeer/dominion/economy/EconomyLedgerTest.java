package cn.lunadeer.dominion.economy;

import cn.lunadeer.dominion.storage.repository.EconomyOperationRepository;
import cn.lunadeer.dominion.utils.VaultConnect.VaultConnect;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * R05: money may only move when the ledger can record it, and every failure must leave an
 * auditable status instead of an unexplained balance change.
 */
class EconomyLedgerTest {

    private VaultConnect previousVault;
    private VaultConnect vault;
    private Player player;

    @BeforeEach
    void setUp() {
        previousVault = VaultConnect.instance;
        vault = mock(VaultConnect.class);
        VaultConnect.instance = vault;
        player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getName()).thenReturn("tester");
        when(player.isOnline()).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        VaultConnect.instance = previousVault;
    }

    @Test
    void chargeRecordsPendingBeforeWithdrawingAndSettlesAfterwards() throws Exception {
        try (MockedStatic<EconomyOperationRepository> repository = mockStatic(EconomyOperationRepository.class)) {
            String operationId = EconomyLedger.charge(player, EconomyLedger.Kind.CLAIM, 4, 40.0, null);

            assertNotNull(operationId);
            repository.verify(() -> EconomyOperationRepository.insert(anyString(),
                    eq(EconomyLedger.Kind.CLAIM.name()), any(), isNull(), eq(4L), eq(40.0),
                    eq(EconomyLedger.STATUS_PENDING)));
            verify(vault).withdrawPlayer(player, 40.0);
            repository.verify(() -> EconomyOperationRepository.transitionStatus(anyString(),
                    eq(EconomyLedger.STATUS_PENDING), eq(EconomyLedger.STATUS_SETTLED), isNull()));
        }
    }

    @Test
    void chargeMarksFailedWhenTheProviderRejects() throws Exception {
        try (MockedStatic<EconomyOperationRepository> repository = mockStatic(EconomyOperationRepository.class)) {
            org.mockito.Mockito.doThrow(new Exception("rejected"))
                    .when(vault).withdrawPlayer(player, 40.0);

            assertThrows(Exception.class, () ->
                    EconomyLedger.charge(player, EconomyLedger.Kind.CLAIM, 4, 40.0, null));
            repository.verify(() -> EconomyOperationRepository.transitionStatus(anyString(),
                    eq(EconomyLedger.STATUS_PENDING), eq(EconomyLedger.STATUS_FAILED), eq("rejected")));
        }
    }

    @Test
    void ledgerFailurePreventsAnyMoneyMovement() throws Exception {
        try (MockedStatic<EconomyOperationRepository> repository = mockStatic(EconomyOperationRepository.class)) {
            repository.when(() -> EconomyOperationRepository.insert(anyString(), anyString(), any(),
                    any(), anyLong(), anyDouble(), anyString())).thenThrow(new java.sql.SQLException("down"));

            assertThrows(Exception.class, () ->
                    EconomyLedger.charge(player, EconomyLedger.Kind.CLAIM, 4, 40.0, null));
            verify(vault, never()).withdrawPlayer(any(), anyDouble());
        }
    }

    @Test
    void bestEffortRefundRecordsManualSettlementInsteadOfThrowing() throws Exception {
        try (MockedStatic<EconomyOperationRepository> repository = mockStatic(EconomyOperationRepository.class);
             MockedStatic<cn.lunadeer.dominion.utils.XLogger> logger =
                     mockStatic(cn.lunadeer.dominion.utils.XLogger.class)) {
            org.mockito.Mockito.doThrow(new Exception("rejected"))
                    .when(vault).depositPlayer(player, 34.0);

            String operationId = EconomyLedger.refund(player, EconomyLedger.Kind.DELETE,
                    4, 34.0, null, true);

            org.junit.jupiter.api.Assertions.assertNull(operationId,
                    "an unsettled refund must not be reported as successful");
            repository.verify(() -> EconomyOperationRepository.transitionStatus(anyString(),
                    eq(EconomyLedger.STATUS_PENDING), eq(EconomyLedger.STATUS_MANUAL), anyString()));
        }
    }

    @Test
    void reversePaysBackASettledCharge() throws Exception {
        UUID playerId = player.getUniqueId();
        try (MockedStatic<EconomyOperationRepository> repository = mockStatic(EconomyOperationRepository.class);
             MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            repository.when(() -> EconomyOperationRepository.select("op-1"))
                    .thenReturn(new EconomyOperationRepository.OperationRow("op-1", "CLAIM", playerId,
                            null, 4, 40.0, EconomyLedger.STATUS_SETTLED, null));
            repository.when(() -> EconomyOperationRepository.transitionStatus(eq("op-1"),
                    eq(EconomyLedger.STATUS_SETTLED), eq(EconomyLedger.STATUS_REVERSING), anyString()))
                    .thenReturn(1);
            bukkit.when(() -> Bukkit.getPlayer(playerId)).thenReturn(player);

            EconomyLedger.reverse("op-1", "insert failed");

            verify(vault).depositPlayer(player, 40.0);
            repository.verify(() -> EconomyOperationRepository.transitionStatus(eq("op-1"),
                    eq(EconomyLedger.STATUS_REVERSING), eq(EconomyLedger.STATUS_REVERSED), eq("insert failed")));
        }
    }

    @Test
    void reverseDoesNotPayTwiceWhenAnotherCallerAlreadyClaimedTheRow() throws Exception {
        UUID playerId = player.getUniqueId();
        try (MockedStatic<EconomyOperationRepository> repository = mockStatic(EconomyOperationRepository.class);
             MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            repository.when(() -> EconomyOperationRepository.select("op-4"))
                    .thenReturn(new EconomyOperationRepository.OperationRow("op-4", "CLAIM", playerId,
                            null, 4, 40.0, EconomyLedger.STATUS_SETTLED, null));
            // Another thread won the SETTLED -> REVERSING claim.
            repository.when(() -> EconomyOperationRepository.transitionStatus(eq("op-4"),
                    eq(EconomyLedger.STATUS_SETTLED), eq(EconomyLedger.STATUS_REVERSING), anyString()))
                    .thenReturn(0);
            bukkit.when(() -> Bukkit.getPlayer(playerId)).thenReturn(player);

            EconomyLedger.reverse("op-4", "insert failed");

            verify(vault, never()).depositPlayer(any(), anyDouble());
            repository.verify(() -> EconomyOperationRepository.transitionStatus(anyString(),
                    anyString(), eq(EconomyLedger.STATUS_REVERSED), anyString()), never());
        }
    }

    @Test
    void reverseIgnoresAnOperationThatWasNeverSettled() throws Exception {
        UUID playerId = player.getUniqueId();
        try (MockedStatic<EconomyOperationRepository> repository = mockStatic(EconomyOperationRepository.class);
             MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            repository.when(() -> EconomyOperationRepository.select("op-2"))
                    .thenReturn(new EconomyOperationRepository.OperationRow("op-2", "CLAIM", playerId,
                            null, 4, 40.0, EconomyLedger.STATUS_FAILED, "rejected"));
            bukkit.when(() -> Bukkit.getPlayer(playerId)).thenReturn(player);

            EconomyLedger.reverse("op-2", "insert failed");

            verify(vault, never()).depositPlayer(any(), anyDouble());
            repository.verify(() -> EconomyOperationRepository.transitionStatus(anyString(),
                    anyString(), eq(EconomyLedger.STATUS_REVERSED), anyString()), never());
        }
    }

    @Test
    void reverseMarksManualWhenThePlayerIsOffline() throws Exception {
        UUID playerId = player.getUniqueId();
        try (MockedStatic<EconomyOperationRepository> repository = mockStatic(EconomyOperationRepository.class);
             MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<cn.lunadeer.dominion.utils.XLogger> logger =
                     mockStatic(cn.lunadeer.dominion.utils.XLogger.class)) {
            repository.when(() -> EconomyOperationRepository.select("op-3"))
                    .thenReturn(new EconomyOperationRepository.OperationRow("op-3", "EXPAND", playerId,
                            null, 4, 40.0, EconomyLedger.STATUS_SETTLED, null));
            bukkit.when(() -> Bukkit.getPlayer(playerId)).thenReturn(null);

            EconomyLedger.reverse("op-3", "resize failed");

            verify(vault, never()).depositPlayer(any(), anyDouble());
            repository.verify(() -> EconomyOperationRepository.transitionStatus(eq("op-3"),
                    eq(EconomyLedger.STATUS_SETTLED), eq(EconomyLedger.STATUS_MANUAL), anyString()));
        }
    }

    @Test
    void markManualCannotOverwriteAnAlreadyReversedOperation() throws Exception {
        try (MockedStatic<EconomyOperationRepository> repository = mockStatic(EconomyOperationRepository.class)) {
            repository.when(() -> EconomyOperationRepository.transitionStatus(eq("op-5"),
                    eq(EconomyLedger.STATUS_SETTLED), eq(EconomyLedger.STATUS_MANUAL), anyString()))
                    .thenReturn(0);

            EconomyLedger.markManual("op-5", "late retry");

            repository.verify(() -> EconomyOperationRepository.transitionStatus(eq("op-5"),
                    eq(EconomyLedger.STATUS_SETTLED), eq(EconomyLedger.STATUS_MANUAL), anyString()));
        }
    }

    @Test
    void reverseDoesNothingForANullOperationId() throws Exception {
        EconomyLedger.reverse(null, "nothing to do");
        verify(vault, never()).depositPlayer(any(), anyDouble());
        verify(vault, never()).withdrawPlayer(any(), anyDouble());
    }
}
