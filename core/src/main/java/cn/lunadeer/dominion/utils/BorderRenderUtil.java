package cn.lunadeer.dominion.utils;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.utils.holograme.HoloItem;
import cn.lunadeer.dominion.utils.holograme.HoloManager;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Utility class for displaying dominion borders. Two distinct display modes:
 * <ul>
 *   <li><b>Area display</b> ({@link #showAreaBorder}): Used when creating/editing dominions.
 *       Renders 6 semi-transparent faces forming a full cuboid using HoloItem BlockDisplays.</li>
 *   <li><b>Crossing effect</b> ({@link #showCrossingEffect}): Used when a player crosses a dominion
 *       border. Renders only the nearby part of the horizontal outline at the player's
 *       height, clipped to a configurable radius. Vertical edges are never drawn because
 *       claims span the whole world height.</li>
 * </ul>
 */
public class BorderRenderUtil {

    /** How long the area border display remains visible, in ticks (20 ticks = 1 second). */
    private static final long DISPLAY_DURATION_TICKS = 200L;

    /** Thickness of each face wall in blocks. */
    private static final float WALL_THICKNESS = 0.05f;

    /** Default particle dust size for DUST/REDSTONE type. */
    private static final float DUST_SIZE = 1.0f;

    /**
     * Half-thickness of each edge line, in blocks. The client scatters particles
     * within ±LINE_RADIUS of the edge centerline in the two perpendicular axes.
     */
    private static final double LINE_RADIUS = 0.15;

    /** Default particles per unit edge block when config value is invalid. */
    private static final double DEFAULT_PER_EDGE_BLOCK = 4.0;

    public static final Color DEFAULT_GLOW_COLOR = Color.fromRGB(0, 180, 255);

    // ==================== Area Border (for creating/editing dominions) ====================

    public static void showAreaBorder(CommandSender sender, DominionDTO dominion) {
        if (!(sender instanceof Player player)) return;
        showAreaBorder(player, dominion);
    }

    public static void showAreaBorder(Player player, DominionDTO dominion) {
        showAreaBorder(player,
                dominion.getWorld(),
                dominion.getCuboid(),
                Color.fromRGB(dominion.getColorR(), dominion.getColorG(), dominion.getColorB()));
    }

    public static void showAreaBorder(Player player, World world, CuboidDTO cuboid, Color glowColor) {
        Scheduler.runTask(() -> showAreaBorderDisplay(player, world, cuboid, glowColor));
    }

    private static void showAreaBorderDisplay(Player player, World world, CuboidDTO cuboid, Color glowColor) {
        if (player == null || !player.isOnline() || world == null) return;

        String holoName = "area_border_" + player.getUniqueId();
        if (HoloManager.instance().exists(holoName)) {
            HoloManager.instance().remove(holoName);
        }

        int x1 = cuboid.x1(), y1 = cuboid.y1(), z1 = cuboid.z1();
        int x2 = cuboid.x2(), y2 = cuboid.y2(), z2 = cuboid.z2();
        float sizeX = x2 - x1, sizeY = y2 - y1, sizeZ = z2 - z1;
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) return;

        Material borderMaterial;
        try {
            borderMaterial = Material.valueOf(Configuration.borderDisplay.borderBlockMaterial.toUpperCase());
        } catch (IllegalArgumentException e) {
            borderMaterial = Material.WHITE_STAINED_GLASS;
        }

        Location anchor = new Location(world, x1, y1, z1);
        HoloItem border = HoloManager.instance().create(holoName, anchor);

        border.addBlockDisplay("face_bottom", borderMaterial)
                .offset(0, 0, 0).scale(sizeX, WALL_THICKNESS, sizeZ).brightness(15, 15);
        border.addBlockDisplay("face_top", borderMaterial)
                .offset(0, sizeY - WALL_THICKNESS, 0).scale(sizeX, WALL_THICKNESS, sizeZ).brightness(15, 15);
        border.addBlockDisplay("face_north", borderMaterial)
                .offset(0, 0, 0).scale(sizeX, sizeY, WALL_THICKNESS).brightness(15, 15);
        border.addBlockDisplay("face_south", borderMaterial)
                .offset(0, 0, sizeZ - WALL_THICKNESS).scale(sizeX, sizeY, WALL_THICKNESS).brightness(15, 15);
        border.addBlockDisplay("face_west", borderMaterial)
                .offset(0, 0, 0).scale(WALL_THICKNESS, sizeY, sizeZ).brightness(15, 15);
        border.addBlockDisplay("face_east", borderMaterial)
                .offset(sizeX - WALL_THICKNESS, 0, 0).scale(WALL_THICKNESS, sizeY, sizeZ).brightness(15, 15);

        border.show(player);
        Scheduler.runTaskLater(() -> {
            if (HoloManager.instance().exists(holoName)) HoloManager.instance().remove(holoName);
        }, DISPLAY_DURATION_TICKS);
    }

    // ==================== Crossing Effect (for player crossing border) ====================

    /** Default radius around the player in which crossing particles are drawn. */
    private static final double DEFAULT_RANGE = 24.0;

    /**
     * Shows the part of the dominion boundary that is close to the player.
     * <p>
     * Claims span the full world height, so drawing the whole cuboid would place most
     * particles hundreds of blocks above or below the player and make the border look
     * invisible. Only the horizontal outline at the player's height is drawn, clipped
     * to {@code crossingParticleRange} blocks around the player; vertical edges are
     * never rendered.
     *
     * @param player   the player who crossed the border
     * @param dominion the dominion whose border was crossed
     */
    public static void showCrossingEffect(Player player, DominionDTO dominion) {
        if (player == null || !player.isOnline() || dominion == null) return;
        World world = dominion.getWorld();
        if (world == null) return;

        CuboidDTO c = dominion.getCuboid();
        double x1 = c.x1(), z1 = c.z1(), x2 = c.x2(), z2 = c.z2();

        // Parse particle type
        final Particle particleType;
        final boolean isDust;
        {
            Particle pt; boolean d;
            try {
                String tn = Configuration.borderDisplay.crossingParticleType.toUpperCase();
                pt = Particle.valueOf(tn); d = tn.equals("DUST") || tn.equals("REDSTONE");
            } catch (IllegalArgumentException e) { pt = Particle.END_ROD; d = false; }
            particleType = pt; isDust = d;
        }

        double density = Configuration.borderDisplay.boundaryParticlesPerEdgeBlock;
        if (density <= 0) density = DEFAULT_PER_EDGE_BLOCK;

        double range = Configuration.borderDisplay.crossingParticleRange;
        if (range <= 0) range = DEFAULT_RANGE;

        Location location = player.getLocation();
        double px = location.getX();
        double pz = location.getZ();
        double y = Math.min(Math.max(location.getY(), c.y1()), c.y2() - 0.01);

        Color color = Color.fromRGB(dominion.getColorR(), dominion.getColorG(), dominion.getColorB());
        Particle.DustOptions dustOpts = isDust ? new Particle.DustOptions(color, DUST_SIZE) : null;

        spawnClippedX(player, world, particleType, dustOpts, isDust, y, z1, x1, x2, px, pz, range, density);
        spawnClippedX(player, world, particleType, dustOpts, isDust, y, z2, x1, x2, px, pz, range, density);
        spawnClippedZ(player, world, particleType, dustOpts, isDust, y, x1, z1, z2, px, pz, range, density);
        spawnClippedZ(player, world, particleType, dustOpts, isDust, y, x2, z1, z2, px, pz, range, density);
    }

    /** Draws the part of an X-axis edge that lies within {@code range} of the player. */
    private static void spawnClippedX(Player player, World world, Particle particleType,
                                      Particle.DustOptions dustOpts, boolean isDust,
                                      double y, double zEdge, double from, double to,
                                      double px, double pz, double range, double density) {
        double dz = Math.abs(zEdge - pz);
        if (dz >= range) return;
        double half = Math.sqrt(range * range - dz * dz);
        double start = Math.max(from, px - half);
        double end = Math.min(to, px + half);
        if (end - start < 0.5) return;
        spawnEdge(player, world, particleType, dustOpts, isDust,
                start, y, zEdge, end, y, zEdge, density, LINE_RADIUS);
    }

    /** Draws the part of a Z-axis edge that lies within {@code range} of the player. */
    private static void spawnClippedZ(Player player, World world, Particle particleType,
                                      Particle.DustOptions dustOpts, boolean isDust,
                                      double y, double xEdge, double from, double to,
                                      double px, double pz, double range, double density) {
        double dx = Math.abs(xEdge - px);
        if (dx >= range) return;
        double half = Math.sqrt(range * range - dx * dx);
        double start = Math.max(from, pz - half);
        double end = Math.min(to, pz + half);
        if (end - start < 0.5) return;
        spawnEdge(player, world, particleType, dustOpts, isDust,
                xEdge, y, start, xEdge, y, end, density, LINE_RADIUS);
    }

    /**
     * Spawns particles along a single edge using one bulk call.
     * <p>
     * The edge runs from (sx, sy, sz) to (ex, ey, ez), which must differ in exactly
     * one axis (axis-aligned). The center of the edge is the midpoint. The axis that
     * varies gets {@code halfLen} as its offset, and the other two axes get {@code r}
     * as their offset, forming a thin box stretched along the edge direction.
     */
    private static void spawnEdge(Player player, World world,
                                  Particle particleType, Particle.DustOptions dustOpts,
                                  boolean isDust,
                                  double sx, double sy, double sz,
                                  double ex, double ey, double ez,
                                  double density, double r) {
        double dx = ex - sx, dy = ey - sy, dz = ez - sz;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.001) return;

        int count = (int) Math.ceil(len * density);
        if (count <= 0) count = 1;

        // Center = midpoint
        double cx = (sx + ex) / 2.0;
        double cy = (sy + ey) / 2.0;
        double cz = (sz + ez) / 2.0;

        // Determine which axis varies along this edge
        double ax = Math.abs(dx), ay = Math.abs(dy), az = Math.abs(dz);

        // Offset: the varying axis gets halfLen, the others get r
        double ox, oy, oz;
        if (ax > ay && ax > az) {
            // X-axis edge
            ox = len / 2.0; oy = r; oz = r;
        } else if (ay > ax && ay > az) {
            // Y-axis edge
            ox = r; oy = len / 2.0; oz = r;
        } else {
            // Z-axis edge
            ox = r; oy = r; oz = len / 2.0;
        }

        // Count>0: client scatters count particles randomly within
        // [cx-ox, cx+ox] × [cy-oy, cy+oy] × [cz-oz, cz+oz]
        if (isDust && dustOpts != null) {
            player.spawnParticle(particleType, cx, cy, cz, count, ox, oy, oz, 0, dustOpts);
        } else {
            player.spawnParticle(particleType, cx, cy, cz, count, ox, oy, oz, 0);
        }
    }

    // ==================== Legacy compatibility ====================

    /** @deprecated Use {@link #showAreaBorder(CommandSender, DominionDTO)} instead. */
    @Deprecated
    public static void showBorder(CommandSender sender, DominionDTO dominion) { showAreaBorder(sender, dominion); }

    /** @deprecated Use {@link #showAreaBorder(Player, DominionDTO)} instead. */
    @Deprecated
    public static void showBorder(Player player, DominionDTO dominion) { showAreaBorder(player, dominion); }

    /** @deprecated Use {@link #showAreaBorder(Player, World, CuboidDTO, Color)} instead. */
    @Deprecated
    public static void showBorder(Player player, World world, CuboidDTO cuboid, Color glowColor) {
        showAreaBorder(player, world, cuboid, glowColor);
    }
}
