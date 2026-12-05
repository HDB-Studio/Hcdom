package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.SulfurCube;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkull;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageByBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Applies exactly one environment flag to every entity damaged by an explosion
 * source. Dominion's original source flags are disabled because they split
 * armor stands and hanging entities into separate permissions, and its generic
 * Fireball matcher also includes WitherSkull.
 */
final class ExplosionEntityDamageGuard implements Listener {

    private static final long BLOCK_SOURCE_LIFETIME_NANOS = TimeUnit.SECONDS.toNanos(2L);
    private static final long DAMAGE_SOURCE_SEARCH_RADIUS_SQUARED = 9L;
    private static final long HANGING_SEARCH_RADIUS_SQUARED = 144L;

    private final DominionAPI api;
    private final Map<BlockCoordinate, RecentBlockSource> recentBlockSources = new ConcurrentHashMap<>();

    ExplosionEntityDamageGuard(DominionAPI api) {
        this.api = api;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityExplosionDamage(EntityDamageByEntityEvent event) {
        if (!isExplosionDamage(event)) {
            return;
        }
        EnvFlag flag = flagForEntitySource(event.getDamager());
        cancelWhenDenied(event.getEntity(), flag, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockExplosionDamage(EntityDamageByBlockEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.BLOCK_EXPLOSION
                && event.getDamageSource().getDamageType() != DamageType.BAD_RESPAWN_POINT) {
            return;
        }

        Material sourceMaterial = blockStateMaterial(event.getDamagerBlockState());
        if (sourceMaterial == null && event.getDamager() != null) {
            sourceMaterial = event.getDamager().getType();
        }
        EnvFlag flag = flagForBlockSource(sourceMaterial);
        if (flag == null) {
            flag = flagForRecentBlockSource(event.getDamageSource());
        }
        cancelWhenDenied(event.getEntity(), flag, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHangingEntityExplosion(HangingBreakByEntityEvent event) {
        if (event.getCause() != HangingBreakEvent.RemoveCause.EXPLOSION) {
            return;
        }

        DamageSource damageSource = event.getDamageSource();
        EnvFlag flag = flagForEntitySource(event.getRemover());
        if (flag == null && damageSource != null) {
            flag = flagForEntitySource(damageSource.getDirectEntity());
        }
        if (flag == null && damageSource != null) {
            flag = flagForEntitySource(damageSource.getCausingEntity());
        }
        if (flag == null) {
            flag = flagForRecentBlockSource(damageSource);
        }
        if (flag != null && !api.checkEnvironmentFlag(event.getEntity().getLocation(), flag)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHangingBlockExplosion(HangingBreakEvent event) {
        if (event instanceof HangingBreakByEntityEvent
                || event.getCause() != HangingBreakEvent.RemoveCause.EXPLOSION) {
            return;
        }
        EnvFlag flag = flagForRecentBlockSource(
                event.getEntity().getLocation(),
                HANGING_SEARCH_RADIUS_SQUARED
        );
        if (flag != null && !api.checkEnvironmentFlag(event.getEntity().getLocation(), flag)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    @SuppressWarnings("deprecation") // Paper 26.2 has no replacement for per-world bed behaviour yet.
    public void rememberBlockExplosionInteraction(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return;
        }
        Block clicked = event.getClickedBlock();
        Material material = clicked.getType();
        if (Tag.BEDS.isTagged(material) && clicked.getWorld().isBedWorks()) {
            return;
        }
        if (material == Material.RESPAWN_ANCHOR) {
            if (clicked.getWorld().isRespawnAnchorWorks() || event.getMaterial() == Material.GLOWSTONE) {
                return;
            }
        }
        rememberBlockSource(clicked);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void rememberBlockExplosionEvent(BlockExplodeEvent event) {
        rememberBlockSource(event.getBlock());
    }

    private boolean isExplosionDamage(EntityDamageByEntityEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION) {
            return true;
        }
        DamageType damageType = event.getDamageSource().getDamageType();
        return damageType == DamageType.EXPLOSION || damageType == DamageType.PLAYER_EXPLOSION;
    }

    private void cancelWhenDenied(Entity damaged, EnvFlag flag, EntityDamageEvent event) {
        if (flag != null && !api.checkEnvironmentFlag(damaged.getLocation(), flag)) {
            event.setCancelled(true);
        }
    }

    private EnvFlag flagForEntitySource(Entity source) {
        if (source == null) {
            return null;
        }
        if (source instanceof TNTPrimed || source instanceof ExplosiveMinecart) {
            return AddonFlags.TNT_DAMAGE_ENTITY;
        }
        // Dominion's Folia 26.2 implementation uses SulfurCube as the creeper
        // explosion source; Creeper remains included for API-created sources.
        if (source instanceof SulfurCube || source instanceof Creeper) {
            return AddonFlags.CREEPER_DAMAGE_ENTITY;
        }
        if (source instanceof Wither) {
            return AddonFlags.WITHER_SPAWN_DAMAGE_ENTITY;
        }
        // WitherSkull extends Fireball, so this check must come first.
        if (source instanceof WitherSkull) {
            return AddonFlags.WITHER_SKULL_DAMAGE_ENTITY;
        }
        if (source instanceof EnderCrystal) {
            return AddonFlags.ENDER_CRYSTAL_DAMAGE_ENTITY;
        }
        if (source instanceof Fireball) {
            return AddonFlags.FIREBALL_DAMAGE_ENTITY;
        }
        return null;
    }

    private void rememberBlockSource(Block block) {
        Material material = block.getType();
        if (flagForBlockSource(material) == null) {
            return;
        }
        long now = System.nanoTime();
        purgeExpiredSources(now);
        recentBlockSources.put(
                BlockCoordinate.from(block.getLocation()),
                new RecentBlockSource(material, now)
        );
    }

    private EnvFlag flagForRecentBlockSource(DamageSource damageSource) {
        if (damageSource == null || damageSource.getDamageType() != DamageType.BAD_RESPAWN_POINT) {
            return null;
        }
        Location sourceLocation = damageSource.getSourceLocation();
        if (sourceLocation == null || sourceLocation.getWorld() == null) {
            return null;
        }

        return flagForRecentBlockSource(sourceLocation, DAMAGE_SOURCE_SEARCH_RADIUS_SQUARED);
    }

    private EnvFlag flagForRecentBlockSource(Location sourceLocation, long maximumDistanceSquared) {
        long now = System.nanoTime();
        purgeExpiredSources(now);
        BlockCoordinate source = BlockCoordinate.from(sourceLocation);
        RecentBlockSource nearest = null;
        long nearestDistanceSquared = Long.MAX_VALUE;
        for (Map.Entry<BlockCoordinate, RecentBlockSource> entry : recentBlockSources.entrySet()) {
            long distanceSquared = entry.getKey().distanceSquared(source);
            if (distanceSquared >= 0
                    && distanceSquared <= maximumDistanceSquared
                    && distanceSquared < nearestDistanceSquared) {
                nearest = entry.getValue();
                nearestDistanceSquared = distanceSquared;
            }
        }
        return nearest == null ? null : flagForBlockSource(nearest.material());
    }

    private void purgeExpiredSources(long now) {
        recentBlockSources.entrySet().removeIf(entry ->
                now - entry.getValue().createdAtNanos() > BLOCK_SOURCE_LIFETIME_NANOS
        );
    }

    private Material blockStateMaterial(BlockState blockState) {
        return blockState == null ? null : blockState.getType();
    }

    private EnvFlag flagForBlockSource(Material material) {
        if (material == null) {
            return null;
        }
        if (Tag.BEDS.isTagged(material)) {
            return AddonFlags.BED_DAMAGE_ENTITY;
        }
        if (material == Material.RESPAWN_ANCHOR) {
            return AddonFlags.ANCHOR_DAMAGE_ENTITY;
        }
        return null;
    }

    private record RecentBlockSource(Material material, long createdAtNanos) {
    }

    private record BlockCoordinate(UUID worldId, int x, int y, int z) {

        private static BlockCoordinate from(Location location) {
            return new BlockCoordinate(
                    location.getWorld().getUID(),
                    location.getBlockX(),
                    location.getBlockY(),
                    location.getBlockZ()
            );
        }

        private long distanceSquared(BlockCoordinate other) {
            if (!worldId.equals(other.worldId)) {
                return -1L;
            }
            long deltaX = (long) x - other.x;
            long deltaY = (long) y - other.y;
            long deltaZ = (long) z - other.z;
            return deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ;
        }
    }
}
