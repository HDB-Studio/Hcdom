package cn.lunadeer.dominion.configuration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class LimitationTest {

    @Test
    void newLimitationFallsBackToDefaultWorldSettings() {
        Limitation limitation = new Limitation();

        Limitation.WorldLimitationSetting defaultSettings = limitation.getWorldSettings((String) null);

        assertNotNull(defaultSettings);
        assertSame(defaultSettings, limitation.getWorldSettings("unconfigured-world"));
    }

    @Test
    void missingDefaultWorldSettingsIsRepaired() {
        Limitation limitation = new Limitation();
        limitation.worldLimitations.clear();

        Limitation.WorldLimitationSetting settings = limitation.getWorldSettings("world");

        assertNotNull(settings);
        assertSame(settings, limitation.worldLimitations.get("default"));
    }

    @Test
    void nonFiniteEconomyValuesAreRejected() {
        Limitation limitation = new Limitation();
        limitation.economy.pricePerChunk = Double.NaN;
        limitation.economy.refundRate = Double.POSITIVE_INFINITY;

        limitation.checkLimitationParams();

        assertEquals(0.0, limitation.economy.pricePerChunk,
                "a NaN price must be replaced instead of poisoning every calculation");
        assertEquals(0.0, limitation.economy.refundRate,
                "an infinite refund rate must not survive the range check");
    }

    @Test
    void negativeAndOversizedEconomyValuesAreClamped() {
        Limitation limitation = new Limitation();
        limitation.economy.pricePerChunk = -5;
        limitation.economy.refundRate = 2.5;

        limitation.checkLimitationParams();

        assertEquals(0.0, limitation.economy.pricePerChunk);
        assertEquals(1.0, limitation.economy.refundRate);
    }
}
