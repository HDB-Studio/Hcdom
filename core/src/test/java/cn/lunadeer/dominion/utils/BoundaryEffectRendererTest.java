package cn.lunadeer.dominion.utils;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BoundaryEffectRendererTest {

    @Test
    void eastExpansionHighlightsTheGainedStrip() {
        CuboidDTO old = new CuboidDTO(0, 0, 0, 32, 64, 32);
        CuboidDTO expanded = new CuboidDTO(0, 0, 0, 48, 64, 32);

        CuboidDTO strip = BoundaryEffectRenderer.changedStrip(old, expanded);

        assertEquals(32, strip.x1());
        assertEquals(48, strip.x2());
        assertEquals(0, strip.z1());
        assertEquals(32, strip.z2());
    }

    @Test
    void westContractionHighlightsTheLostStrip() {
        CuboidDTO old = new CuboidDTO(0, 0, 0, 48, 64, 32);
        CuboidDTO contracted = new CuboidDTO(16, 0, 0, 48, 64, 32);

        CuboidDTO strip = BoundaryEffectRenderer.changedStrip(old, contracted);

        assertEquals(0, strip.x1());
        assertEquals(16, strip.x2());
    }

    @Test
    void northExpansionHighlightsTheGainedStrip() {
        CuboidDTO old = new CuboidDTO(-32, 0, 0, 32, 64, 32);
        CuboidDTO expanded = new CuboidDTO(-32, 0, -16, 32, 64, 32);

        CuboidDTO strip = BoundaryEffectRenderer.changedStrip(old, expanded);

        assertEquals(-16, strip.z1());
        assertEquals(0, strip.z2());
        assertEquals(-32, strip.x1());
        assertEquals(32, strip.x2());
    }

    @Test
    void unchangedCuboidsProduceNoStrip() {
        CuboidDTO cuboid = new CuboidDTO(0, 0, 0, 32, 64, 32);
        assertNull(BoundaryEffectRenderer.changedStrip(cuboid, new CuboidDTO(cuboid)));
    }

}
