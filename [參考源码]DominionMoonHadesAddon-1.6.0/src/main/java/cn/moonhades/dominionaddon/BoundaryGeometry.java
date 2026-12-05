package cn.moonhades.dominionaddon;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Pure X/Z geometry for a dominion that protects the complete world height.
 *
 * <p>No Bukkit objects or world state are used here. A caller with an
 * inclusive block cuboid converts {@code minBlock..maxBlock} to physical
 * planes {@code minBlock..maxBlock + 1.0}. Dominion's {@code CuboidDTO}
 * already stores its maximum edge as an exclusive coordinate, so its
 * {@code x2/z2} values must be passed directly without adding another block.
 * Negative coordinates require no special handling.</p>
 */
final class BoundaryGeometry {

    static final double DEFAULT_OUTSIDE_EPSILON = 1.0E-4D;

    private BoundaryGeometry() {
    }

    /**
     * Finds the first point where a point-sized entity enters the full-height
     * protected prism.
     */
    static Optional<EntryIntersection> firstEntry(
            FullHeightBox protectedArea,
            XzPoint previous,
            XzPoint current
    ) {
        return firstEntry(
                protectedArea,
                previous,
                current,
                Footprint.POINT,
                DEFAULT_OUTSIDE_EPSILON
        );
    }

    /**
     * Finds the first entry of an entity footprint along one tick of movement.
     *
     * <p>The protected rectangle is expanded by the entity's half-width and
     * half-depth (a Minkowski sum), then the centre trajectory is clipped with
     * the slab algorithm. This catches both ordinary movement and an entity
     * that crosses the complete dominion between two samples at high speed.</p>
     */
    static Optional<EntryIntersection> firstEntry(
            FullHeightBox protectedArea,
            XzPoint previous,
            XzPoint current,
            Footprint footprint,
            double outsideEpsilon
    ) {
        Objects.requireNonNull(protectedArea, "protectedArea");
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(footprint, "footprint");
        requirePositiveFinite(outsideEpsilon, "outsideEpsilon");

        FullHeightBox centreForbiddenArea = protectedArea.expandedBy(footprint);
        if (centreForbiddenArea.containsInterior(previous)) {
            return Optional.empty();
        }

        double deltaX = current.x() - previous.x();
        double deltaZ = current.z() - previous.z();
        if (deltaX == 0.0D && deltaZ == 0.0D) {
            return Optional.empty();
        }

        Interval xInterval = interiorInterval(
                previous.x(), deltaX, centreForbiddenArea.minX(), centreForbiddenArea.maxX()
        );
        if (xInterval == null) {
            return Optional.empty();
        }
        Interval zInterval = interiorInterval(
                previous.z(), deltaZ, centreForbiddenArea.minZ(), centreForbiddenArea.maxZ()
        );
        if (zInterval == null) {
            return Optional.empty();
        }

        double entryT = Math.max(0.0D, Math.max(xInterval.start(), zInterval.start()));
        double exitT = Math.min(1.0D, Math.min(xInterval.end(), zInterval.end()));

        // Strict comparison rejects a path that merely touches a face or corner.
        if (!(entryT < exitT) || entryT >= 1.0D || exitT <= 0.0D) {
            return Optional.empty();
        }

        XzPoint boundaryPoint = previous.interpolate(current, entryT);
        Set<BoundaryFace> faces = entryFaces(
                centreForbiddenArea,
                boundaryPoint,
                deltaX,
                deltaZ
        );
        XzPoint outsidePoint = nudgeOutside(
                centreForbiddenArea,
                boundaryPoint,
                deltaX,
                deltaZ,
                outsideEpsilon,
                faces
        );

        return Optional.of(new EntryIntersection(
                entryT,
                boundaryPoint,
                outsidePoint,
                faces,
                centreForbiddenArea
        ));
    }

    /** Returns whether two full-height X/Z boxes have positive-area overlap. */
    static boolean intersects(FullHeightBox first, FullHeightBox second) {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(second, "second");
        return first.minX() < second.maxX()
                && first.maxX() > second.minX()
                && first.minZ() < second.maxZ()
                && first.maxZ() > second.minZ();
    }

    private static Interval interiorInterval(
            double origin,
            double delta,
            double minimum,
            double maximum
    ) {
        if (delta == 0.0D) {
            return origin > minimum && origin < maximum
                    ? Interval.UNBOUNDED
                    : null;
        }

        double first = (minimum - origin) / delta;
        double second = (maximum - origin) / delta;
        return new Interval(Math.min(first, second), Math.max(first, second));
    }

    private static Set<BoundaryFace> entryFaces(
            FullHeightBox box,
            XzPoint point,
            double deltaX,
            double deltaZ
    ) {
        EnumSet<BoundaryFace> faces = EnumSet.noneOf(BoundaryFace.class);
        double tolerance = coordinateTolerance(box, point);

        if (deltaX > 0.0D && nearlyEqual(point.x(), box.minX(), tolerance)) {
            faces.add(BoundaryFace.MIN_X);
        } else if (deltaX < 0.0D && nearlyEqual(point.x(), box.maxX(), tolerance)) {
            faces.add(BoundaryFace.MAX_X);
        }
        if (deltaZ > 0.0D && nearlyEqual(point.z(), box.minZ(), tolerance)) {
            faces.add(BoundaryFace.MIN_Z);
        } else if (deltaZ < 0.0D && nearlyEqual(point.z(), box.maxZ(), tolerance)) {
            faces.add(BoundaryFace.MAX_Z);
        }

        // An entry always has at least one face. This fallback protects the
        // outside nudge if arithmetic at very large coordinates loses an ulp.
        if (faces.isEmpty()) {
            addClosestEnteringFace(faces, box, point, deltaX, deltaZ);
        }
        return Collections.unmodifiableSet(faces);
    }

    private static void addClosestEnteringFace(
            EnumSet<BoundaryFace> faces,
            FullHeightBox box,
            XzPoint point,
            double deltaX,
            double deltaZ
    ) {
        double xDistance = deltaX > 0.0D
                ? Math.abs(point.x() - box.minX())
                : deltaX < 0.0D ? Math.abs(point.x() - box.maxX()) : Double.POSITIVE_INFINITY;
        double zDistance = deltaZ > 0.0D
                ? Math.abs(point.z() - box.minZ())
                : deltaZ < 0.0D ? Math.abs(point.z() - box.maxZ()) : Double.POSITIVE_INFINITY;

        if (xDistance <= zDistance) {
            faces.add(deltaX > 0.0D ? BoundaryFace.MIN_X : BoundaryFace.MAX_X);
        } else {
            faces.add(deltaZ > 0.0D ? BoundaryFace.MIN_Z : BoundaryFace.MAX_Z);
        }
    }

    private static XzPoint nudgeOutside(
            FullHeightBox box,
            XzPoint boundaryPoint,
            double deltaX,
            double deltaZ,
            double epsilon,
            Set<BoundaryFace> faces
    ) {
        double movementLength = Math.hypot(deltaX, deltaZ);
        double x = boundaryPoint.x() - deltaX / movementLength * epsilon;
        double z = boundaryPoint.z() - deltaZ / movementLength * epsilon;

        // At very large coordinates a tiny epsilon may round back to the exact
        // face. nextDown/nextUp guarantees that the result remains outside.
        if (faces.contains(BoundaryFace.MIN_X) && x >= box.minX()) {
            x = Math.nextDown(box.minX());
        }
        if (faces.contains(BoundaryFace.MAX_X) && x <= box.maxX()) {
            x = Math.nextUp(box.maxX());
        }
        if (faces.contains(BoundaryFace.MIN_Z) && z >= box.minZ()) {
            z = Math.nextDown(box.minZ());
        }
        if (faces.contains(BoundaryFace.MAX_Z) && z <= box.maxZ()) {
            z = Math.nextUp(box.maxZ());
        }
        return new XzPoint(x, z);
    }

    private static double coordinateTolerance(FullHeightBox box, XzPoint point) {
        double scale = Math.max(1.0D, Math.max(
                Math.max(Math.abs(box.minX()), Math.abs(box.maxX())),
                Math.max(Math.max(Math.abs(box.minZ()), Math.abs(box.maxZ())),
                        Math.max(Math.abs(point.x()), Math.abs(point.z())))
        ));
        return Math.max(1.0E-12D, Math.ulp(scale) * 16.0D);
    }

    private static boolean nearlyEqual(double first, double second, double tolerance) {
        return Math.abs(first - second) <= tolerance;
    }

    private static void requireFinite(double value, String name) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite: " + value);
        }
    }

    private static void requireNonNegativeFinite(double value, String name) {
        requireFinite(value, name);
        if (value < 0.0D) {
            throw new IllegalArgumentException(name + " must be non-negative: " + value);
        }
    }

    private static void requirePositiveFinite(double value, String name) {
        requireFinite(value, name);
        if (value <= 0.0D) {
            throw new IllegalArgumentException(name + " must be positive: " + value);
        }
    }

    /** Physical X/Z boundary planes of a prism that spans every Y coordinate. */
    record FullHeightBox(double minX, double maxX, double minZ, double maxZ) {
        FullHeightBox {
            requireFinite(minX, "minX");
            requireFinite(maxX, "maxX");
            requireFinite(minZ, "minZ");
            requireFinite(maxZ, "maxZ");
            if (!(minX < maxX)) {
                throw new IllegalArgumentException("minX must be less than maxX");
            }
            if (!(minZ < maxZ)) {
                throw new IllegalArgumentException("minZ must be less than maxZ");
            }
        }

        boolean containsInterior(XzPoint point) {
            Objects.requireNonNull(point, "point");
            return point.x() > minX && point.x() < maxX
                    && point.z() > minZ && point.z() < maxZ;
        }

        FullHeightBox expandedBy(Footprint footprint) {
            Objects.requireNonNull(footprint, "footprint");
            return new FullHeightBox(
                    minX - footprint.halfWidth(),
                    maxX + footprint.halfWidth(),
                    minZ - footprint.halfDepth(),
                    maxZ + footprint.halfDepth()
            );
        }
    }

    record XzPoint(double x, double z) {
        XzPoint {
            requireFinite(x, "x");
            requireFinite(z, "z");
        }

        XzPoint interpolate(XzPoint destination, double fraction) {
            Objects.requireNonNull(destination, "destination");
            requireFinite(fraction, "fraction");
            return new XzPoint(
                    x + (destination.x - x) * fraction,
                    z + (destination.z - z) * fraction
            );
        }
    }

    record Footprint(double halfWidth, double halfDepth) {
        static final Footprint POINT = new Footprint(0.0D, 0.0D);

        Footprint {
            requireNonNegativeFinite(halfWidth, "halfWidth");
            requireNonNegativeFinite(halfDepth, "halfDepth");
        }
    }

    record EntryIntersection(
            double segmentFraction,
            XzPoint boundaryPoint,
            XzPoint outsidePoint,
            Set<BoundaryFace> entryFaces,
            FullHeightBox centreForbiddenArea
    ) {
        EntryIntersection {
            requireFinite(segmentFraction, "segmentFraction");
            if (segmentFraction < 0.0D || segmentFraction >= 1.0D) {
                throw new IllegalArgumentException(
                        "segmentFraction must be in [0, 1): " + segmentFraction
                );
            }
            Objects.requireNonNull(boundaryPoint, "boundaryPoint");
            Objects.requireNonNull(outsidePoint, "outsidePoint");
            Objects.requireNonNull(entryFaces, "entryFaces");
            Objects.requireNonNull(centreForbiddenArea, "centreForbiddenArea");
            if (entryFaces.isEmpty()) {
                throw new IllegalArgumentException("entryFaces must not be empty");
            }
            entryFaces = Set.copyOf(entryFaces);
        }
    }

    enum BoundaryFace {
        MIN_X,
        MAX_X,
        MIN_Z,
        MAX_Z
    }

    private record Interval(double start, double end) {
        private static final Interval UNBOUNDED = new Interval(
                Double.NEGATIVE_INFINITY,
                Double.POSITIVE_INFINITY
        );
    }
}
