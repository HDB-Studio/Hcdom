package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.cache.CacheManager;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers explosive projectiles that were detonated on the outside of a denied border.
 * <p>
 * The explosion is allowed to run outside, but the claim it tried to enter must receive no
 * block damage, entity damage or knockback from that blast. The follow-up events are
 * correlated by the projectile's UUID for a short window.
 */
public final class BoundaryExplosionContext {

    private static final long LIFETIME_MILLIS = 3000L;
    private static final int MAX_CONTEXTS = 256;
    private static final Map<UUID, Context> CONTEXTS = new ConcurrentHashMap<>();

    private BoundaryExplosionContext() {
    }

    private record Context(int dominionId, UUID worldUid, long expiresAt) {
    }

    /** Records that this projectile exploded outside the given denied dominion. */
    public static void remember(@Nullable Entity source, @Nullable DominionDTO dominion) {
        if (source == null || dominion == null || dominion.getWorld() == null
                || dominion.getWorld().getUID() == null) {
            return;
        }
        long now = System.currentTimeMillis();
        cleanup(now);
        if (CONTEXTS.size() >= MAX_CONTEXTS) {
            CONTEXTS.clear();
        }
        CONTEXTS.put(source.getUniqueId(),
                new Context(dominion.getId(), dominion.getWorld().getUID(), now + LIFETIME_MILLIS));
    }

    /** Removes every block of the denied dominion from an explosion result. */
    public static void filterBlocks(@Nullable Entity source, @Nullable List<Block> blocks) {
        Context context = contextOf(source);
        if (context == null || blocks == null) {
            return;
        }
        blocks.removeIf(block -> inContext(context, block.getLocation()));
    }

    /** Returns whether damage from this projectile must not reach the denied dominion. */
    public static boolean deniesDamage(@Nullable Entity source, @Nullable Location victim) {
        Context context = contextOf(source);
        return context != null && inContext(context, victim);
    }

    /** Returns whether knockback from this projectile must not reach the denied dominion. */
    public static boolean deniesKnockback(@Nullable Entity pushedBy, @Nullable Entity victim) {
        Context context = contextOf(pushedBy);
        return context != null && victim != null && inContext(context, victim.getLocation());
    }

    private static @Nullable Context contextOf(@Nullable Entity source) {
        if (source == null) {
            return null;
        }
        Context context = CONTEXTS.get(source.getUniqueId());
        if (context == null) {
            return null;
        }
        if (context.expiresAt() <= System.currentTimeMillis()) {
            CONTEXTS.remove(source.getUniqueId(), context);
            return null;
        }
        return context;
    }

    private static boolean inContext(Context context, @Nullable Location location) {
        if (location == null || location.getWorld() == null
                || !location.getWorld().getUID().equals(context.worldUid())) {
            return false;
        }
        DominionDTO dominion = CacheManager.instance.getDominion(location);
        return dominion != null && dominion.getId() == context.dominionId();
    }

    private static void cleanup(long now) {
        CONTEXTS.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
    }
}
