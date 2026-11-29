package cn.lunadeer.dominion.utils;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.utils.scheduler.CancellableTask;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Renders the boundary particle effects.
 * <p>
 * Crossing a border shows a personal 15-block-high frame at the player's height plus an
 * optional ring visible to nearby players. Creation and expansion previews are gold, while
 * contraction previews are red.
 * <p>
 * Every edge is emitted with one bulk {@code spawnParticle} call instead of one call per
 * point, so many simultaneous crossings do not flood the client.
 */
public final class BoundaryEffectRenderer {

    /** Colour used for creation and expansion previews. */
    public static final Color GOLD = Color.fromRGB(255, 170, 0);
    /** Colour used for contraction previews. */
    public static final Color RED = Color.fromRGB(220, 45, 45);

    /** Points used for the crossing ring; one particle call per point. */
    private static final int RING_POINTS = 20;
    private static final double RING_RADIUS = 1.15;
    /** Thickness of the bulk particle box around an edge centerline. */
    private static final double EDGE_RADIUS = 0.08;
    /** Density for preview edges, particles per block. */
    private static final double PREVIEW_DENSITY = 2.5;
    /** Fallback density when the configured value is invalid. */
    private static final double DEFAULT_CROSSING_DENSITY = 2.0;

    private BoundaryEffectRenderer() {
    }

    // ==================== Crossing ====================

    /**
     * Shows the personal crossing frame and, optionally, the ring seen by nearby players.
     *
     * @param player   the player who crossed the border
     * @param dominion the crossed dominion
     * @param showRing whether the {@code show_border} switch enables the ring
     */
    public static void showCrossing(Player player, DominionDTO dominion, boolean showRing) {
        if (player == null || !player.isOnline() || dominion == null) {
            return;
        }
        World world = dominion.getWorld();
        if (world == null || player.getWorld() != world) {
            return;
        }
        Location location = player.getLocation();
        CuboidDTO cuboid = dominion.getCuboid();
        double height = Math.max(1.0, Configuration.borderDisplay.crossingFrameHeight);
        double length = Math.max(1.0, Configuration.borderDisplay.crossingFrameLength);
        double bottom = location.getY() + 1.5 - height / 2.0;
        double top = bottom + height;

        Particle particle = crossingParticle();
        Particle.DustOptions dust = isDust(particle)
                ? new Particle.DustOptions(Color.fromRGB(dominion.getColorR(),
                dominion.getColorG(), dominion.getColorB()),
                (float) Configuration.borderDisplay.crossingParticleDustSize)
                : null;
        drawCrossingFrame(player, world, cuboid, location, length, bottom, top, particle, dust);
        if (showRing) {
            drawRing(world, cuboid, location, particle, dust);
        }
    }

    /**
     * Draws the frame on the nearest face of the claim. Corners are handled with two arms so
     * the line always touches the actual edge the player crossed.
     */
    private static void drawCrossingFrame(Player player, World world, CuboidDTO cuboid, Location location,
                                          double length, double bottom, double top,
                                          Particle particle, Particle.DustOptions dust) {
        double px = location.getX();
        double pz = location.getZ();
        double west = Math.abs(px - cuboid.x1());
        double east = Math.abs(px - cuboid.x2());
        double north = Math.abs(pz - cuboid.z1());
        double south = Math.abs(pz - cuboid.z2());
        double nearest = Math.min(Math.min(west, east), Math.min(north, south));
        double half = length / 2.0;

        if (nearest == west || nearest == east) {
            double faceX = nearest == west ? cuboid.x1() : cuboid.x2();
            boolean nearNorth = pz - half <= cuboid.z1();
            boolean nearSouth = pz + half >= cuboid.z2();
            if (nearNorth || nearSouth) {
                drawCorner(player, world, cuboid, faceX,
                        nearNorth ? cuboid.z1() : cuboid.z2(), length, bottom, top, particle, dust);
                return;
            }
            drawHorizontalPair(player, world, faceX, pz - half, faceX, pz + half,
                    bottom, top, particle, dust);
            return;
        }

        double faceZ = nearest == north ? cuboid.z1() : cuboid.z2();
        boolean nearWest = px - half <= cuboid.x1();
        boolean nearEast = px + half >= cuboid.x2();
        if (nearWest || nearEast) {
            drawCorner(player, world, cuboid,
                    nearWest ? cuboid.x1() : cuboid.x2(), faceZ, length, bottom, top, particle, dust);
            return;
        }
        drawHorizontalPair(player, world, px - half, faceZ, px + half, faceZ,
                bottom, top, particle, dust);
    }

    private static void drawCorner(Player player, World world, CuboidDTO cuboid,
                                   double cornerX, double cornerZ, double length,
                                   double bottom, double top,
                                   Particle particle, Particle.DustOptions dust) {
        double armX = cornerX == cuboid.x1()
                ? Math.min(cuboid.x2(), cornerX + length)
                : Math.max(cuboid.x1(), cornerX - length);
        double armZ = cornerZ == cuboid.z1()
                ? Math.min(cuboid.z2(), cornerZ + length)
                : Math.max(cuboid.z1(), cornerZ - length);
        drawHorizontalPair(player, world, cornerX, cornerZ, armX, cornerZ,
                bottom, top, particle, dust);
        drawHorizontalPair(player, world, cornerX, cornerZ, cornerX, armZ,
                bottom, top, particle, dust);
        edge(player, world, false, particle, dust, crossingDensity(),
                cornerX, bottom, cornerZ, cornerX, top, cornerZ);
    }

    private static void drawHorizontalPair(Player player, World world,
                                           double x1, double z1, double x2, double z2,
                                           double bottom, double top,
                                           Particle particle, Particle.DustOptions dust) {
        edge(player, world, false, particle, dust, crossingDensity(), x1, bottom, z1, x2, bottom, z2);
        edge(player, world, false, particle, dust, crossingDensity(), x1, top, z1, x2, top, z2);
    }

    /** Draws the small ring at the crossed face; visible to every nearby player. */
    private static void drawRing(World world, CuboidDTO cuboid, Location location,
                                 Particle particle, Particle.DustOptions dust) {
        Location nearest = BoundaryGeometry.nearestFacePoint(location, cuboid);
        boolean xFace = BoundaryGeometry.nearlyEqual(nearest.getX(), cuboid.x1())
                || BoundaryGeometry.nearlyEqual(nearest.getX(), cuboid.x2());
        double centerY = location.getY() + 1.5;
        for (int index = 0; index < RING_POINTS; index++) {
            double angle = index * (Math.PI * 2.0 / RING_POINTS);
            double ox = xFace ? 0 : Math.cos(angle) * RING_RADIUS;
            double oy = Math.sin(angle) * RING_RADIUS;
            double oz = xFace ? Math.cos(angle) * RING_RADIUS : 0;
            spawn(world, null, particle, dust,
                    nearest.getX() + ox, centerY + oy, nearest.getZ() + oz);
        }
    }

    // ==================== Creation / resize preview ====================

    /** Shows the gold creation preview for the operator only. */
    public static void showCreationPreview(Player player, World world, CuboidDTO cuboid) {
        showPreview(player, world, cuboid, GOLD, previewSize());
    }

    /**
     * Shows the resize preview: gold for expansion, red for contraction. Only the changed
     * strip is drawn so the operator sees exactly what was gained or lost.
     */
    public static void showResizePreview(Player player, World world,
                                         CuboidDTO oldCuboid, CuboidDTO newCuboid, boolean expand) {
        if (player == null || world == null || newCuboid == null) {
            return;
        }
        CuboidDTO strip = changedStrip(oldCuboid, newCuboid);
        Color color = expand ? GOLD : RED;
        showPreview(player, world, strip == null ? newCuboid : strip, color, previewSize());
    }

    private static void showPreview(Player player, World world, CuboidDTO bounds, Color color, float size) {
        if (player == null || !player.isOnline() || world == null || bounds == null) {
            return;
        }
        int frames = Math.max(1, Configuration.borderDisplay.previewFrames);
        long interval = Math.max(1, Configuration.borderDisplay.previewIntervalTicks);
        CuboidDTO clamped = clampToPlayerHeight(player, world, bounds);
        int[] sent = {0};
        CancellableTask[] handle = new CancellableTask[1];
        // A fixed-rate entity task keeps the preview on the player's own thread (Folia safe)
        // and stops itself after the configured number of frames.
        handle[0] = Scheduler.runEntityTaskRepeat(() -> {
            if (!player.isOnline() || sent[0] >= frames) {
                if (handle[0] != null) {
                    handle[0].cancel();
                }
                return;
            }
            sent[0]++;
            drawBox(player, world, clamped, color, size);
        }, player, 1, interval);
    }

    private static void drawBox(Player player, World world, CuboidDTO b, Color color, float size) {
        if (b.x2() <= b.x1() || b.y2() <= b.y1() || b.z2() <= b.z1()) {
            return;
        }
        Particle particle = dustParticle();
        Particle.DustOptions dust = new Particle.DustOptions(color, size);
        double x1 = b.x1(), y1 = b.y1(), z1 = b.z1();
        double x2 = b.x2(), y2 = b.y2(), z2 = b.z2();
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x1, y1, z1, x2, y1, z1);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x1, y1, z2, x2, y1, z2);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x1, y1, z1, x1, y1, z2);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x2, y1, z1, x2, y1, z2);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x1, y2, z1, x2, y2, z1);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x1, y2, z2, x2, y2, z2);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x1, y2, z1, x1, y2, z2);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x2, y2, z1, x2, y2, z2);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x1, y1, z1, x1, y2, z1);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x2, y1, z1, x2, y2, z1);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x1, y1, z2, x1, y2, z2);
        edge(player, world, false, particle, dust, PREVIEW_DENSITY, x2, y1, z2, x2, y2, z2);
    }

    /**
     * Returns the region where the two cuboids differ. Resizes move a single face, so the
     * difference is always one box; {@code null} means the shapes are equal.
     */
    static CuboidDTO changedStrip(CuboidDTO oldCuboid, CuboidDTO newCuboid) {
        if (oldCuboid == null || newCuboid == null) {
            return null;
        }
        int y1 = newCuboid.y1();
        int y2 = newCuboid.y2();
        if (oldCuboid.x1() != newCuboid.x1()) {
            return new CuboidDTO(Math.min(oldCuboid.x1(), newCuboid.x1()), y1, newCuboid.z1(),
                    Math.max(oldCuboid.x1(), newCuboid.x1()), y2, newCuboid.z2());
        }
        if (oldCuboid.x2() != newCuboid.x2()) {
            return new CuboidDTO(Math.min(oldCuboid.x2(), newCuboid.x2()), y1, newCuboid.z1(),
                    Math.max(oldCuboid.x2(), newCuboid.x2()), y2, newCuboid.z2());
        }
        if (oldCuboid.z1() != newCuboid.z1()) {
            return new CuboidDTO(newCuboid.x1(), y1, Math.min(oldCuboid.z1(), newCuboid.z1()),
                    newCuboid.x2(), y2, Math.max(oldCuboid.z1(), newCuboid.z1()));
        }
        if (oldCuboid.z2() != newCuboid.z2()) {
            return new CuboidDTO(newCuboid.x1(), y1, Math.min(oldCuboid.z2(), newCuboid.z2()),
                    newCuboid.x2(), y2, Math.max(oldCuboid.z2(), newCuboid.z2()));
        }
        return null;
    }

    private static CuboidDTO clampToPlayerHeight(Player player, World world, CuboidDTO bounds) {
        double height = Math.max(1.0, Configuration.borderDisplay.crossingFrameHeight);
        double centerY = player.getLocation().getY() + 1.5;
        int y1 = (int) Math.round(Math.max(world.getMinHeight(), centerY - height / 2.0));
        int y2 = (int) Math.round(Math.min(world.getMaxHeight(), centerY + height / 2.0));
        if (y2 <= y1) {
            y2 = y1 + 1;
        }
        return new CuboidDTO(bounds.x1(), y1, bounds.z1(), bounds.x2(), y2, bounds.z2());
    }

    private static float previewSize() {
        return (float) Math.max(0.1, Configuration.borderDisplay.previewParticleSize);
    }

    // ==================== Particle primitives ====================

    /**
     * Emits one bulk call along an axis-aligned edge. The client scatters {@code count}
     * particles inside a thin box stretched along the edge.
     */
    private static void edge(Player player, World world, boolean allPlayers,
                             Particle particle, Particle.DustOptions dust, double density,
                             double sx, double sy, double sz, double ex, double ey, double ez) {
        double dx = ex - sx, dy = ey - sy, dz = ez - sz;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 0.001) {
            return;
        }
        int count = Math.max(1, (int) Math.ceil(length * density));
        double cx = (sx + ex) / 2.0;
        double cy = (sy + ey) / 2.0;
        double cz = (sz + ez) / 2.0;
        double ax = Math.abs(dx), ay = Math.abs(dy), az = Math.abs(dz);
        double ox = EDGE_RADIUS, oy = EDGE_RADIUS, oz = EDGE_RADIUS;
        if (ax >= ay && ax >= az) {
            ox = length / 2.0;
        } else if (ay >= ax && ay >= az) {
            oy = length / 2.0;
        } else {
            oz = length / 2.0;
        }
        if (allPlayers) {
            spawn(world, null, particle, dust, cx, cy, cz, count, ox, oy, oz);
        } else {
            spawn(world, player, particle, dust, cx, cy, cz, count, ox, oy, oz);
        }
    }

    private static void spawn(World world, Player player, Particle particle, Particle.DustOptions dust,
                              double x, double y, double z) {
        spawn(world, player, particle, dust, x, y, z, 1, 0, 0, 0);
    }

    private static void spawn(World world, Player player, Particle particle, Particle.DustOptions dust,
                              double x, double y, double z, int count,
                              double ox, double oy, double oz) {
        if (particle == null || world == null) {
            return;
        }
        if (dust != null) {
            if (player != null) {
                player.spawnParticle(particle, x, y, z, count, ox, oy, oz, 0, dust);
            } else {
                world.spawnParticle(particle, x, y, z, count, ox, oy, oz, 0, dust);
            }
            return;
        }
        if (player != null) {
            player.spawnParticle(particle, x, y, z, count, ox, oy, oz, 0);
        } else {
            world.spawnParticle(particle, x, y, z, count, ox, oy, oz, 0);
        }
    }

    /** Particles per block along a crossing frame edge. */
    private static double crossingDensity() {
        double density = Configuration.borderDisplay.boundaryParticlesPerEdgeBlock;
        return density > 0 ? density : DEFAULT_CROSSING_DENSITY;
    }

    private static Particle crossingParticle() {
        String name = Configuration.borderDisplay.crossingParticleType;
        try {
            return Particle.valueOf(name.toUpperCase());
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return Particle.END_ROD;
        }
    }

    private static boolean isDust(Particle particle) {
        String name = particle.name();
        return "DUST".equals(name) || "REDSTONE".equals(name);
    }

    private static Particle dustParticle() {
        try {
            return Particle.valueOf("DUST");
        } catch (IllegalArgumentException ignored) {
            return Particle.valueOf("REDSTONE");
        }
    }
}
