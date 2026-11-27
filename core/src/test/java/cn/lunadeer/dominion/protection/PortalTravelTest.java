package cn.lunadeer.dominion.protection;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalTravelTest {

    @Test
    void outsideDominionIsAlwaysAllowed() {
        assertFalse(PortalProtectionListener.shouldBlock(false, true, true));
    }

    @Test
    void disabledOrOffFlagIsAlwaysAllowed() {
        assertFalse(PortalProtectionListener.shouldBlock(true, false, true));
        assertFalse(PortalProtectionListener.shouldBlock(true, true, false));
    }

    @Test
    void blocksOnlyWhenRestrictionIsInsideAndEnabled() {
        assertTrue(PortalProtectionListener.shouldBlock(true, true, true));
    }
}
