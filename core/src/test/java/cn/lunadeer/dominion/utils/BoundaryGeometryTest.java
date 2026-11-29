package cn.lunadeer.dominion.utils;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoundaryGeometryTest {

    private static final CuboidDTO CUBOID = new CuboidDTO(0, 0, 0, 16, 64, 16);

    @Test
    void inclusiveContainmentTreatsBorderPlanesAsInside() {
        assertTrue(BoundaryGeometry.containsInclusive(CUBOID, new Location(null, 0, 0, 0)));
        assertTrue(BoundaryGeometry.containsInclusive(CUBOID, new Location(null, 16, 64, 16)));
        assertFalse(BoundaryGeometry.containsInclusive(CUBOID, new Location(null, 16.01, 64, 16)));
        assertFalse(BoundaryGeometry.containsInclusive(CUBOID, new Location(null, -0.01, 10, 10)));
    }

    @Test
    void verticalBoundaryDetectionIsExact() {
        assertTrue(BoundaryGeometry.onVerticalBoundary(CUBOID, new Location(null, 16, 10, 8)));
        assertTrue(BoundaryGeometry.onVerticalBoundary(CUBOID, new Location(null, 8, 10, 16)));
        assertFalse(BoundaryGeometry.onVerticalBoundary(CUBOID, new Location(null, 8, 10, 8)),
                "an inner position is not on a border line");
        assertFalse(BoundaryGeometry.onVerticalBoundary(CUBOID, new Location(null, 16, 70, 8)),
                "a position above the claim is not on a vertical border");
    }

    @Test
    void onOrInsideAcceptsUpperBorderCorner() {
        assertTrue(BoundaryGeometry.onOrInside(CUBOID, new Location(null, 16, 32, 16)));
        assertTrue(BoundaryGeometry.onOrInside(CUBOID, new Location(null, 8, 32, 8)));
        assertFalse(BoundaryGeometry.onOrInside(CUBOID, new Location(null, 20, 32, 8)));
    }

    @Test
    void pushOutsideMovesThroughTheNearestHorizontalFace() {
        Location west = BoundaryGeometry.pushOutside(new Location(null, 2, 70, 8), CUBOID, 2);
        assertEquals(-2.0, west.getX(), 0.001);
        assertEquals(8.0, west.getZ(), 0.001);

        Location south = BoundaryGeometry.pushOutside(new Location(null, 8, 70, 15), CUBOID, 2);
        assertEquals(18.0, south.getZ(), 0.001);
        assertEquals(8.0, south.getX(), 0.001);
    }

    @Test
    void nearestFacePointStaysOnTheClosestPlane() {
        Location east = BoundaryGeometry.nearestFacePoint(new Location(null, 17, 70, 8), CUBOID);
        assertEquals(16.0, east.getX(), 0.001);
        assertEquals(8.0, east.getZ(), 0.001);

        Location north = BoundaryGeometry.nearestFacePoint(new Location(null, 8, 70, -3), CUBOID);
        assertEquals(0.0, north.getZ(), 0.001);
        assertEquals(8.0, north.getX(), 0.001);
    }
}
