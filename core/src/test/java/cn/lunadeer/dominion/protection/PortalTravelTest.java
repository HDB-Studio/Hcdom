package cn.lunadeer.dominion.protection;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalTravelTest {

    @Test
    void outsideDominionIsAlwaysAllowed() {
        assertFalse(PortalProtectionListener.shouldBlock(false, false));
    }

    @Test
    void allowedFlagNeverBlocks() {
        assertFalse(PortalProtectionListener.shouldBlock(true, true));
    }

    @Test
    void blocksOnlyWhenRestrictionIsInsideAndDenied() {
        assertTrue(PortalProtectionListener.shouldBlock(true, false));
    }

    @Test
    void relocationOnlyNeededInsideADenyingDominion() {
        assertFalse(PortalProtectionListener.needsRelocation(false, false));
        assertFalse(PortalProtectionListener.needsRelocation(true, true));
        assertTrue(PortalProtectionListener.needsRelocation(true, false));
    }

    @Test
    void relocationSkipsCandidatesThePlayerMayNotEnter() {
        Location denied = new Location(null, 0, 64, 0);
        Location allowed = new Location(null, 32, 64, 32);

        assertEquals(allowed, PortalProtectionListener.pickAllowedCandidate(
                List.of(denied, allowed), candidate -> !candidate.equals(denied)));
        assertNull(PortalProtectionListener.pickAllowedCandidate(List.of(denied), candidate -> false));
    }
}
