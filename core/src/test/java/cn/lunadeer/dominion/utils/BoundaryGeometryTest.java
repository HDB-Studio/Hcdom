package cn.lunadeer.dominion.utils;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    void clampBeforeEntryStopsOnTheEnteredVerticalFace() {
        Location clamped = BoundaryGeometry.clampBeforeEntry(
                new Location(null, 17, 10, 8), new Location(null, 15, 10, 8), CUBOID, 0.05);
        assertEquals(16.05, clamped.getX(), 0.001);
        assertEquals(10.0, clamped.getY(), 0.001);
        assertEquals(8.0, clamped.getZ(), 0.001);
    }

    @Test
    void clampBeforeEntryStopsOnTheTopFaceWhenFallingIn() {
        Location clamped = BoundaryGeometry.clampBeforeEntry(
                new Location(null, 8, 70, 8), new Location(null, 8, 60, 8), CUBOID, 0.05);
        assertEquals(8.0, clamped.getX(), 0.001);
        assertEquals(64.05, clamped.getY(), 0.001);
        assertEquals(8.0, clamped.getZ(), 0.001);
    }

    @Test
    void clampBeforeEntryIgnoresSegmentsThatDoNotEnter() {
        assertNull(BoundaryGeometry.clampBeforeEntry(
                new Location(null, 8, 10, 8), new Location(null, 7, 10, 8), CUBOID, 0.05),
                "a segment that starts inside is not an entry");
        assertNull(BoundaryGeometry.clampBeforeEntry(
                new Location(null, 17, 10, 8), new Location(null, 18, 10, 8), CUBOID, 0.05),
                "a segment outside the cuboid is not an entry");
    }

    @Test
    void horizontalClampKeepsTheYCoordinateAndAppliesPadding() {
        Location clamped = BoundaryGeometry.clampBeforeHorizontalEntry(
                new Location(null, 18, 70, 8), new Location(null, 15, 70, 8), CUBOID, 1.0, 1.0, 0.05);
        assertEquals(17.05, clamped.getX(), 0.001);
        assertEquals(70.0, clamped.getY(), 0.001);
        assertEquals(8.0, clamped.getZ(), 0.001);
    }

    @Test
    void horizontalPushKeepsAVehicleOutsideThePaddedBox() {
        Location pushed = BoundaryGeometry.pushOutsideHorizontally(
                new Location(null, 15.5, 70, 8), CUBOID, 1.0, 1.0, 0.05);
        assertEquals(17.05, pushed.getX(), 0.001);
        assertEquals(70.0, pushed.getY(), 0.001);
        assertEquals(8.0, pushed.getZ(), 0.001);
    }

    @Test
    void firstEntryUsesTheSwepthFootprintAndCrossedFace() {
        World world = mock(World.class);
        BoundaryGeometry.EntryIntersection hit = BoundaryGeometry.firstEntry(
                CUBOID, new Location(world, -2, 10, 8), new Location(world, 2, 10, 8),
                0.5, 0.5, 1.0E-4);
        assertNotNull(hit);
        assertTrue(hit.entryFaces().contains(BoundaryGeometry.BoundaryFace.MIN_X));
        assertTrue(hit.outside().getX() < -0.5);
        assertEquals(8.0, hit.outside().getZ(), 0.001);
    }

    @Test
    void firstEntryIgnoresEntitiesThatStartInsideTheClaim() {
        World world = mock(World.class);
        assertNull(BoundaryGeometry.firstEntry(
                CUBOID, new Location(world, 8, 10, 8), new Location(world, 9, 10, 8),
                0.5, 0.5, 1.0E-4));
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
