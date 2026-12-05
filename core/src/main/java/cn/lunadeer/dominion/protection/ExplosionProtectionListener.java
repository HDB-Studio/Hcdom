package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Removes protected blocks from explosion results.
 * <p>
 * Explosions are evaluated per block, so a blast that straddles a dominion border only
 * damages the unprotected side. Bed and respawn-anchor explosions are block explosions,
 * so their source is remembered briefly and used to route the follow-up entity damage.
 */
public class ExplosionProtectionListener implements Listener {

    /** A block explosion stays relevant for the entity damage events it triggers. */
    private static final long BLOCK_EXPLOSION_WINDOW_MILLIS = 500L;
    /** Folia region threads are long-lived, so the cache must be bounded. */
    private static final int MAX_BLOCK_EXPLOSION_SOURCES = 64;
    /**
     * Keyed by world, not by thread: Folia may fire the block explosion and the follow-up
     * entity damage on different region threads, and the time/radius check already prevents
     * an unrelated explosion from matching.
     */
    private static final java.util.concurrent.ConcurrentHashMap<java.util.UUID, BlockExplosionSource>
            LAST_BLOCK_EXPLOSIONS = new java.util.concurrent.ConcurrentHashMap<>();

    private record BlockExplosionSource(String kind, Location center, double radius, long timestamp) {
    }

    public ExplosionProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        // A projectile stopped on the border explodes outside; its blast must not reach the
        // claim it tried to enter, regardless of the normal explosion switches.
        BoundaryExplosionContext.filterBlocks(event.getEntity(), event.blockList());
        String entityType = event.getEntity().getType().name();
        EnvFlag flag = explosionFlag(entityType);
        if (flag == null) return;
        filterBlocks(event.blockList(), flag, event.getEntity());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        String kind = blockExplosionKind(event.getBlock().getType());
        EnvFlag flag = blockExplosionFlag(kind);
        if (flag == null) {
            // Custom or unknown block explosions must not silently reuse the bed switch.
            XLogger.debug("Skipping block-explosion filter for unrecognized source {0} at {1}",
                    event.getBlock().getType(), event.getBlock().getLocation());
            return;
        }
        rememberBlockExplosion(kind, event.getBlock().getLocation(), event.blockList());
        filterBlocks(event.blockList(), flag);
    }

    private static void filterBlocks(List<Block> blocks, EnvFlag flag) {
        filterBlocks(blocks, flag, null);
    }

    private static void filterBlocks(List<Block> blocks, EnvFlag flag, @Nullable Entity source) {
        blocks.removeIf(block -> !ProtectionSupport.isAllowed(block, flag)
                || ProtectionSupport.deniesGhast(block.getLocation(), source));
    }

    /**
     * Maps an exploding entity to its block-damage flag.
     * <p>
     * Types are matched by name so newer entities (for example the sulfur cube) can be handled
     * without compiling against their API classes.
     *
     * @return the flag that guards this explosion, or {@code null} when it destroys no blocks
     */
    static @Nullable EnvFlag explosionFlag(String entityType) {
        return switch (entityType) {
            case "CREEPER", "SULFUR_CUBE" -> Flags.CREEPER_EXPLODE;
            case "TNT", "TNT_MINECART" -> Flags.TNT_EXPLODE;
            // A single switch covers wither block breaking, the spawn explosion and every wither skull.
            case "WITHER", "WITHER_SKULL" -> Flags.WITHER_BREAK_BLOCK;
            case "ENDER_CRYSTAL" -> Flags.ENDER_CRYSTAL_EXPLODE;
            case "FIREBALL", "SMALL_FIREBALL", "DRAGON_FIREBALL" -> Flags.FIREBALL_EXPLODE;
            // Wind charges do not destroy blocks in vanilla, so there is nothing to filter.
            default -> null;
        };
    }

    /**
     * Classifies a block explosion source: {@code bed}, {@code anchor} or {@code other}.
     */
    static String blockExplosionKind(Material type) {
        String name = type.name();
        if ("RESPAWN_ANCHOR".equals(name)) return "anchor";
        if (name.endsWith("_BED")) return "bed";
        return "other";
    }

    /**
     * Returns the block-damage flag for the classified block explosion source.
     *
     * @return the flag, or {@code null} for an unrecognized source that should not be
     *         treated as a bed explosion
     */
    static @Nullable EnvFlag blockExplosionFlag(String kind) {
        return switch (kind) {
            case "anchor" -> Flags.ANCHOR_EXPLODE;
            case "bed" -> Flags.BED_EXPLODE;
            default -> null;
        };
    }

    /** Returns the entity-damage flag for a block explosion source, or {@code null}. */
    static @Nullable EnvFlag entityDamageFlag(String kind) {
        return switch (kind) {
            case "bed" -> Flags.BED_DAMAGE_ENTITY;
            case "anchor" -> Flags.ANCHOR_DAMAGE_ENTITY;
            default -> null;
        };
    }

    /**
     * Resolves the entity-damage flag for a recent block explosion at the given location.
     * <p>
     * Bukkit reports bed and respawn-anchor damage as a plain {@code BLOCK_EXPLOSION}
     * without a source entity, so the explosion source is correlated by thread, time and
     * blast radius.
     */
    static @Nullable EnvFlag entityDamageFlag(Location location) {
        if (location.getWorld() == null) {
            return null;
        }
        java.util.UUID worldId = location.getWorld().getUID();
        BlockExplosionSource source = worldId == null ? null : LAST_BLOCK_EXPLOSIONS.get(worldId);
        if (source == null) {
            XLogger.debug("No recent block explosion recorded for entity damage at {0}", location);
            return null;
        }
        if (System.currentTimeMillis() - source.timestamp() > BLOCK_EXPLOSION_WINDOW_MILLIS) {
            LAST_BLOCK_EXPLOSIONS.remove(worldId, source);
            XLogger.debug("Block explosion {0} expired before entity damage at {1}", source.kind(), location);
            return null;
        }
        Location center = source.center();
        if (center.getWorld() == null || !location.getWorld().equals(center.getWorld())) {
            XLogger.debug("Block explosion world mismatch for entity damage at {0}", location);
            return null;
        }
        if (location.distanceSquared(center) > source.radius() * source.radius()) {
            XLogger.debug("Entity damage at {0} is outside the {1} blast radius {2}",
                    location, source.kind(), source.radius());
            return null;
        }
        return entityDamageFlag(source.kind());
    }

    private static void rememberBlockExplosion(String kind, Location center, List<Block> blocks) {
        rememberBlockExplosion(kind, center, blocks, System.currentTimeMillis());
    }

    static void rememberBlockExplosion(String kind, Location center, List<Block> blocks, long timestamp) {
        if (center.getWorld() == null || center.getWorld().getUID() == null) {
            return;
        }
        java.util.UUID worldId = center.getWorld().getUID();
        double radiusSquared = 0;
        for (Block block : blocks) {
            radiusSquared = Math.max(radiusSquared, block.getLocation().distanceSquared(center));
        }
        double radius = Math.max(4.0, Math.sqrt(radiusSquared) + 1.0);
        long now = System.currentTimeMillis();
        LAST_BLOCK_EXPLOSIONS.entrySet().removeIf(entry ->
                now - entry.getValue().timestamp() > BLOCK_EXPLOSION_WINDOW_MILLIS);
        if (LAST_BLOCK_EXPLOSIONS.size() >= MAX_BLOCK_EXPLOSION_SOURCES
                && !LAST_BLOCK_EXPLOSIONS.containsKey(worldId)) {
            java.util.UUID oldestWorld = null;
            long oldest = Long.MAX_VALUE;
            for (var entry : LAST_BLOCK_EXPLOSIONS.entrySet()) {
                if (entry.getValue().timestamp() < oldest) {
                    oldest = entry.getValue().timestamp();
                    oldestWorld = entry.getKey();
                }
            }
            if (oldestWorld != null) {
                LAST_BLOCK_EXPLOSIONS.remove(oldestWorld);
            }
        }
        LAST_BLOCK_EXPLOSIONS.put(worldId, new BlockExplosionSource(kind, center, radius, timestamp));
    }

    /** Visible for tests: number of cached explosion sources. */
    static int cachedBlockExplosions() {
        return LAST_BLOCK_EXPLOSIONS.size();
    }

    /** Visible for tests: clears cached explosion sources. */
    static void clearBlockExplosionCache() {
        LAST_BLOCK_EXPLOSIONS.clear();
    }
}
