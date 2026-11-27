package cn.lunadeer.dominion.protection;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HopperTransferTest {

    @Test
    void insideToOutsideChecksOutgoingOnly() {
        assertTrue(BlockProtectionListener.checksOutgoing(1, null));
        assertFalse(BlockProtectionListener.checksIncoming(1, null));
    }

    @Test
    void outsideToInsideChecksIncomingOnly() {
        assertFalse(BlockProtectionListener.checksOutgoing(null, 1));
        assertTrue(BlockProtectionListener.checksIncoming(null, 1));
    }

    @Test
    void betweenTwoDominionsChecksBothDirections() {
        assertTrue(BlockProtectionListener.checksOutgoing(1, 2));
        assertTrue(BlockProtectionListener.checksIncoming(1, 2));
    }

    @Test
    void insideSameDominionOrFullyOutsideChecksNothing() {
        assertFalse(BlockProtectionListener.checksOutgoing(1, 1));
        assertFalse(BlockProtectionListener.checksIncoming(1, 1));
        assertFalse(BlockProtectionListener.checksOutgoing(null, null));
        assertFalse(BlockProtectionListener.checksIncoming(null, null));
    }
}
