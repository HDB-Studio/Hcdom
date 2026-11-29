package cn.lunadeer.dominion.protection;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindChargeProtectionListenerTest {

    @Test
    void onlyPlayerWindChargesUseThePlayerSwitches() {
        assertTrue(WindChargeProtectionListener.isPlayerWindCharge("WIND_CHARGE"));
        assertFalse(WindChargeProtectionListener.isPlayerWindCharge("BREEZE_WIND_CHARGE"));
        assertFalse(WindChargeProtectionListener.isPlayerWindCharge("ARROW"));
    }
}
