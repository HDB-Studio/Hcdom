package cn.moonhades.dominionaddon;

/**
 * Classifies non-living entities by the boundary rule that owns them.
 *
 * <p>The six guarded categories answer only whether an entity may cross into a
 * dominion. They do not replace Dominion's native permissions for damage,
 * explosions, interaction, pickup, riding, or any other behaviour after the
 * entity has crossed.</p>
 */
enum BoundaryCategory {

    /** Falling blocks and primed TNT. Runtime permission: native GRAVITY_BLOCK. */
    BLOCK_AND_TNT(Strategy.GUARD),

    /** Every boat, chest boat, raft, and minecart variant. */
    VEHICLE(Strategy.GUARD),

    /** Dropped item entities and experience orbs. */
    DROPPED_ENTITY(Strategy.GUARD),

    /** Flying projectiles, including their category-owned follow-up effects. */
    PROJECTILE(Strategy.GUARD),

    /** Independently-created clouds, evoker fangs, and lightning. */
    EFFECT_ENTITY(Strategy.GUARD),

    /** Object-like entities such as displays, hanging objects, and armour stands. */
    SPECIAL_ENTITY(Strategy.GUARD),

    /** Intentionally bypasses boundary handling; currently used by eyes of ender. */
    EXEMPT(Strategy.ALLOW),

    /**
     * Not classified by the versioned catalogue.
     *
     * <p>Unsupported entities fail open and must produce a startup warning. A
     * newly-added Paper entity may have valuable data or unusual movement
     * semantics, so applying an arbitrary generic blocker would be unsafe.</p>
     */
    UNSUPPORTED(Strategy.ALLOW_AND_WARN);

    private final Strategy strategy;

    BoundaryCategory(Strategy strategy) {
        this.strategy = strategy;
    }

    boolean isGuarded() {
        return strategy == Strategy.GUARD;
    }

    boolean isExplicitlySupported() {
        return this != UNSUPPORTED;
    }

    boolean requiresStartupWarning() {
        return strategy == Strategy.ALLOW_AND_WARN;
    }

    private enum Strategy {
        GUARD,
        ALLOW,
        ALLOW_AND_WARN
    }
}
