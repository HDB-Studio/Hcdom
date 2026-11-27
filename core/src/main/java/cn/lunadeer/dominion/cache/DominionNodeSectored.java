package cn.lunadeer.dominion.cache;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.utils.AutoTimer;
import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static cn.lunadeer.dominion.cache.DominionNode.getDominionNodeByLocation;

/**
 * The DominionNodeSectored class manages the dominion nodes in different sectors of the world
 * with thread-safe operations.
 */
public class DominionNodeSectored {
    /*
        D | C
        --+--
        B | A
     */

    private volatile Snapshot snapshot = Snapshot.empty();
    private static final int NO_DOMINION_ID = Integer.MIN_VALUE;
    private static final int LOCATION_CACHE_MAX_SIZE = 65536;

    /** Monotonic build version; only the newest build may publish its snapshot. */
    private final AtomicLong buildVersion = new AtomicLong(0);

    /**
     * @param sectorA x >= originX, z >= originZ
     * @param sectorB x <= originX, z >= originZ
     * @param sectorC x >= originX, z <= originZ
     * @param sectorD x <= originX, z <= originZ
     */
    private record Snapshot(ConcurrentHashMap<UUID, CopyOnWriteArrayList<DominionNode>> sectorA,
                            ConcurrentHashMap<UUID, CopyOnWriteArrayList<DominionNode>> sectorB,
                            ConcurrentHashMap<UUID, CopyOnWriteArrayList<DominionNode>> sectorC,
                            ConcurrentHashMap<UUID, CopyOnWriteArrayList<DominionNode>> sectorD,
                            ConcurrentHashMap<UUID, ConcurrentHashMap<BlockKey, Integer>> locationCache,
                            AtomicInteger locationCacheSize,
                            int originX,
                            int originZ) {

        private static Snapshot empty() {
            return new Snapshot(new ConcurrentHashMap<>(), new ConcurrentHashMap<>(),
                    new ConcurrentHashMap<>(), new ConcurrentHashMap<>(), new ConcurrentHashMap<>(),
                    new AtomicInteger(), 0, 0);
        }
    }

    private record BlockKey(int x, int y, int z) {
    }

    /**
     * Gets the DominionDTO for a given location.
     *
     * @param loc the location to check
     * @return the DominionDTO if found, otherwise null
     */
    public DominionDTO getDominionByLocation(@NotNull Location loc) {
        return getDominionByLocation(loc.getWorld(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    /**
     * Gets the DominionDTO for a given block coordinate.
     *
     * @param world the world to check
     * @param x     the block x-coordinate
     * @param y     the block y-coordinate
     * @param z     the block z-coordinate
     * @return the DominionDTO if found, otherwise null
     */
    public DominionDTO getDominionByLocation(@NotNull World world, int x, int y, int z) {
        return getDominionByLocation(world.getUID(), x, y, z);
    }

    /**
     * Gets the DominionDTO for a given block coordinate.
     *
     * @param world the world UUID to check
     * @param x     the block x-coordinate
     * @param y     the block y-coordinate
     * @param z     the block z-coordinate
     * @return the DominionDTO if found, otherwise null
     */
    public DominionDTO getDominionByLocation(@NotNull UUID world, int x, int y, int z) {
        try (AutoTimer ignored = new AutoTimer(Configuration.timer)) {
            Snapshot current = snapshot;
            BlockKey blockKey = new BlockKey(x, y, z);
            Integer cachedDominionId = getCachedDominionId(current, world, blockKey);
            if (cachedDominionId != null) {
                return cachedDominionId == NO_DOMINION_ID ? null : CacheManager.instance.getDominion(cachedDominionId);
            }

            CopyOnWriteArrayList<DominionNode> nodes = getNodes(current, world, x, z);
            if (nodes == null || nodes.isEmpty()) {
                cacheDominionId(current, world, blockKey, NO_DOMINION_ID);
                return null;
            }
            DominionNode dominionNode = getDominionNodeByLocation(nodes, world, x, y, z);
            int dominionId = dominionNode == null ? NO_DOMINION_ID : dominionNode.getDominionId();
            cacheDominionId(current, world, blockKey, dominionId);
            return dominionId == NO_DOMINION_ID ? null : CacheManager.instance.getDominion(dominionId);
        }
    }

    /**
     * Gets the list of DominionNodes for a given location.
     *
     * @param loc the location to check
     * @return the list of DominionNodes
     */
    public CopyOnWriteArrayList<DominionNode> getNodes(@NotNull Location loc) {
        return getNodes(loc.getWorld(), loc.getBlockX(), loc.getBlockZ());
    }

    /**
     * Gets the list of DominionNodes for a given world and coordinates.
     *
     * @param world the world to check
     * @param x     the x-coordinate
     * @param z     the z-coordinate
     * @return the list of DominionNodes
     */
    public CopyOnWriteArrayList<DominionNode> getNodes(World world, int x, int z) {
        return getNodes(world.getUID(), x, z);
    }

    /**
     * Gets the list of DominionNodes for a given world UUID and coordinates.
     *
     * @param world the world UUID to check
     * @param x     the x-coordinate
     * @param z     the z-coordinate
     * @return the list of DominionNodes
     */
    public CopyOnWriteArrayList<DominionNode> getNodes(UUID world, int x, int z) {
        return getNodes(snapshot, world, x, z);
    }

    private CopyOnWriteArrayList<DominionNode> getNodes(Snapshot current, UUID world, int x, int z) {
        if (x >= current.originX && z >= current.originZ) {
            return current.sectorA.get(world);
        }
        if (x <= current.originX && z >= current.originZ) {
            return current.sectorB.get(world);
        }
        if (x >= current.originX) {
            return current.sectorC.get(world);
        }
        return current.sectorD.get(world);
    }

    private Integer getCachedDominionId(Snapshot current, UUID world, BlockKey blockKey) {
        ConcurrentHashMap<BlockKey, Integer> worldCache = current.locationCache.get(world);
        return worldCache == null ? null : worldCache.get(blockKey);
    }

    private void cacheDominionId(Snapshot current, UUID world, BlockKey blockKey, int dominionId) {
        if (current.locationCacheSize.get() >= LOCATION_CACHE_MAX_SIZE) {
            current.locationCache.clear();
            current.locationCacheSize.set(0);
        }

        ConcurrentHashMap<BlockKey, Integer> worldCache = current.locationCache.computeIfAbsent(world, ignored -> new ConcurrentHashMap<>());
        Integer previous = worldCache.putIfAbsent(blockKey, dominionId);
        if (previous == null) {
            current.locationCacheSize.incrementAndGet();
        }
    }

    public void clearLocationCache() {
        Snapshot current = snapshot;
        current.locationCache.clear();
        current.locationCacheSize.set(0);
    }

    /**
     * Initializes the dominion nodes asynchronously with thread-safe operations.
     * This method returns immediately and performs the build operation in the background.
     *
     * @param nodes the list of DominionNodes to initialize
     * @return CompletableFuture that completes when the build operation is finished
     */
    public CompletableFuture<Void> buildAsync(CopyOnWriteArrayList<DominionNode> nodes) {
        long version = buildVersion.incrementAndGet();
        return CompletableFuture.runAsync(() -> {
            try (AutoTimer ignored = new AutoTimer(Configuration.timer)) {
                // Create temporary maps to avoid race conditions. Plain synchronized lists are
                // enough here: they grow in O(1) while a CopyOnWriteArrayList would copy the
                // whole array on every add and make the build quadratic.
                ConcurrentHashMap<UUID, List<DominionNode>> tempSectorA = new ConcurrentHashMap<>();
                ConcurrentHashMap<UUID, List<DominionNode>> tempSectorB = new ConcurrentHashMap<>();
                ConcurrentHashMap<UUID, List<DominionNode>> tempSectorC = new ConcurrentHashMap<>();
                ConcurrentHashMap<UUID, List<DominionNode>> tempSectorD = new ConcurrentHashMap<>();

                // calculate the section origin point
                int max_x = nodes.parallelStream().mapToInt(n -> n.getDominion().getCuboid().x2()).max().orElse(0);
                int min_x = nodes.parallelStream().mapToInt(n -> n.getDominion().getCuboid().x1()).min().orElse(0);
                int max_z = nodes.parallelStream().mapToInt(n -> n.getDominion().getCuboid().z2()).max().orElse(0);
                int min_z = nodes.parallelStream().mapToInt(n -> n.getDominion().getCuboid().z1()).min().orElse(0);
                int tempOriginX = (max_x + min_x) / 2;
                int tempOriginZ = (max_z + min_z) / 2;
                XLogger.debug("Cache init section origin: {0}, {1}", tempOriginX, tempOriginZ);

                // Process nodes in parallel for better performance
                nodes.parallelStream().forEach(n -> {
                    DominionDTO d = n.getDominion();
                    // Ensure world sectors exist
                    tempSectorA.computeIfAbsent(d.getWorldUid(), k -> Collections.synchronizedList(new ArrayList<>()));
                    tempSectorB.computeIfAbsent(d.getWorldUid(), k -> Collections.synchronizedList(new ArrayList<>()));
                    tempSectorC.computeIfAbsent(d.getWorldUid(), k -> Collections.synchronizedList(new ArrayList<>()));
                    tempSectorD.computeIfAbsent(d.getWorldUid(), k -> Collections.synchronizedList(new ArrayList<>()));

                    // Place dominions into appropriate sectors
                    placeDominionInSectors(n, d, tempOriginX, tempOriginZ, tempSectorA, tempSectorB, tempSectorC, tempSectorD);
                });

                // Atomically publish a new immutable snapshot, but only when no newer build
                // has been requested in the meantime. A slow older build must not overwrite
                // the freshest spatial index.
                if (buildVersion.get() == version) {
                    snapshot = new Snapshot(publish(tempSectorA), publish(tempSectorB),
                            publish(tempSectorC), publish(tempSectorD),
                            new ConcurrentHashMap<>(), new AtomicInteger(), tempOriginX, tempOriginZ);
                } else {
                    XLogger.debug("Discarding stale sector index build (version {0}, latest {1})",
                            version, buildVersion.get());
                }
            }
        }, ForkJoinPool.commonPool());
    }

    /** Copies the mutable build lists into the immutable-per-snapshot form readers expect. */
    private static ConcurrentHashMap<UUID, CopyOnWriteArrayList<DominionNode>> publish(
            ConcurrentHashMap<UUID, List<DominionNode>> source) {
        ConcurrentHashMap<UUID, CopyOnWriteArrayList<DominionNode>> result = new ConcurrentHashMap<>();
        source.forEach((world, list) -> result.put(world, new CopyOnWriteArrayList<>(list)));
        return result;
    }

    /**
     * Helper method to place a dominion node into the appropriate sectors.
     */
    private void placeDominionInSectors(DominionNode n, DominionDTO d, int tempOriginX, int tempOriginZ,
                                        ConcurrentHashMap<UUID, List<DominionNode>> tempSectorA,
                                        ConcurrentHashMap<UUID, List<DominionNode>> tempSectorB,
                                        ConcurrentHashMap<UUID, List<DominionNode>> tempSectorC,
                                        ConcurrentHashMap<UUID, List<DominionNode>> tempSectorD) {
        if (d.getCuboid().x1() >= tempOriginX && d.getCuboid().z1() >= tempOriginZ) {
            tempSectorA.get(d.getWorldUid()).add(n);
        } else if (d.getCuboid().x1() <= tempOriginX && d.getCuboid().z1() >= tempOriginZ) {
            if (d.getCuboid().x2() >= tempOriginX) {
                tempSectorA.get(d.getWorldUid()).add(n);
                tempSectorB.get(d.getWorldUid()).add(n);
            } else {
                tempSectorB.get(d.getWorldUid()).add(n);
            }
        } else if (d.getCuboid().x1() >= tempOriginX && d.getCuboid().z1() <= tempOriginZ) {
            if (d.getCuboid().z2() >= tempOriginZ) {
                tempSectorA.get(d.getWorldUid()).add(n);
                tempSectorC.get(d.getWorldUid()).add(n);
            } else {
                tempSectorC.get(d.getWorldUid()).add(n);
            }
        } else {
            if (d.getCuboid().x2() >= tempOriginX && d.getCuboid().z2() >= tempOriginZ) {
                tempSectorA.get(d.getWorldUid()).add(n);
                tempSectorB.get(d.getWorldUid()).add(n);
                tempSectorC.get(d.getWorldUid()).add(n);
                tempSectorD.get(d.getWorldUid()).add(n);
            } else if (d.getCuboid().x2() >= tempOriginX && d.getCuboid().z2() <= tempOriginZ) {
                tempSectorC.get(d.getWorldUid()).add(n);
                tempSectorD.get(d.getWorldUid()).add(n);
            } else if (d.getCuboid().z2() >= tempOriginZ && d.getCuboid().x2() <= tempOriginX) {
                tempSectorB.get(d.getWorldUid()).add(n);
                tempSectorD.get(d.getWorldUid()).add(n);
            } else {
                tempSectorD.get(d.getWorldUid()).add(n);
            }
        }
    }
}
