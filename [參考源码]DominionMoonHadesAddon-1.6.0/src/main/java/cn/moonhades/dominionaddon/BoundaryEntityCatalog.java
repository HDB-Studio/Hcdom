package cn.moonhades.dominionaddon;

import org.bukkit.entity.EntityType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Versioned catalogue of every non-biological entity confirmed in Paper 26.2.
 *
 * <p>There are 67 explicit entries: 66 guarded entities distributed across the
 * six boundary categories, plus {@link EntityType#EYE_OF_ENDER}, which is
 * intentionally exempt. {@link EntityType#UNKNOWN} is not a real spawnable
 * entity and is deliberately treated as unsupported.</p>
 */
final class BoundaryEntityCatalog {

    static final int PAPER_26_2_CATALOG_SIZE = 67;
    static final int PAPER_26_2_GUARDED_SIZE = 66;

    private static final Set<EntityType> ALIVE_OBJECT_EXCEPTIONS = Collections.unmodifiableSet(
            EnumSet.of(EntityType.ARMOR_STAND, EntityType.MANNEQUIN)
    );

    private static final Map<EntityType, BoundaryCategory> CATEGORIES = createCatalog();

    private BoundaryEntityCatalog() {
    }

    static BoundaryCategory categoryOf(EntityType entityType) {
        Objects.requireNonNull(entityType, "entityType");
        return CATEGORIES.getOrDefault(entityType, BoundaryCategory.UNSUPPORTED);
    }

    static boolean isGuarded(EntityType entityType) {
        return categoryOf(entityType).isGuarded();
    }

    static Set<EntityType> entitiesIn(BoundaryCategory category) {
        Objects.requireNonNull(category, "category");
        EnumSet<EntityType> matches = EnumSet.noneOf(EntityType.class);
        CATEGORIES.forEach((type, registeredCategory) -> {
            if (registeredCategory == category) {
                matches.add(type);
            }
        });
        return Collections.unmodifiableSet(matches);
    }

    static Set<EntityType> cataloguedEntities() {
        return Collections.unmodifiableSet(EnumSet.copyOf(CATEGORIES.keySet()));
    }

    static Set<EntityType> guardedEntities() {
        EnumSet<EntityType> guarded = EnumSet.noneOf(EntityType.class);
        CATEGORIES.forEach((type, category) -> {
            if (category.isGuarded()) {
                guarded.add(type);
            }
        });
        return Collections.unmodifiableSet(guarded);
    }

    /**
     * Audits the API present at runtime instead of assuming it still matches
     * the compile-time Paper version.
     *
     * <p>Paper reports ordinary creatures and players through
     * {@link EntityType#isAlive()}. Armour stands and mannequins are API-level
     * living entities but are explicitly treated as object-like entities by
     * this add-on. Any new non-living type absent from this catalogue therefore
     * appears in {@link CoverageReport#unsupportedNonLivingTypes()}.</p>
     */
    static CoverageReport auditRuntimeCoverage() {
        EnumSet<EntityType> unsupportedNonLiving = EnumSet.noneOf(EntityType.class);
        for (EntityType type : EntityType.values()) {
            if (isBoundaryObjectCandidate(type) && !CATEGORIES.containsKey(type)) {
                unsupportedNonLiving.add(type);
            }
        }

        EnumSet<EntityType> invalidLivingEntries = EnumSet.noneOf(EntityType.class);
        CATEGORIES.keySet().stream()
                .filter(EntityType::isAlive)
                .filter(type -> !ALIVE_OBJECT_EXCEPTIONS.contains(type))
                .forEach(invalidLivingEntries::add);

        long guardedCount = CATEGORIES.values().stream()
                .filter(BoundaryCategory::isGuarded)
                .count();

        return new CoverageReport(
                CATEGORIES.size(),
                Math.toIntExact(guardedCount),
                immutableEnumSet(unsupportedNonLiving),
                immutableEnumSet(invalidLivingEntries)
        );
    }

    /**
     * Startup hook for the eventual guard integration. No scheduler or plugin
     * state is required, so it can run before listeners are registered.
     */
    static CoverageReport reportStartupCoverage(Consumer<String> info, Consumer<String> warning) {
        Objects.requireNonNull(info, "info");
        Objects.requireNonNull(warning, "warning");

        CoverageReport report = auditRuntimeCoverage();
        if (report.isComplete()) {
            info.accept("实体边界目录校验通过：已分类 "
                    + report.cataloguedCount() + " 种，受保护 "
                    + report.guardedCount() + " 种，明确豁免 1 种。");
            return report;
        }

        if (!report.unsupportedNonLivingTypes().isEmpty()) {
            warning.accept("发现尚未分类的非生物实体，将临时放行："
                    + joinNames(report.unsupportedNonLivingTypes()));
        }
        if (!report.invalidLivingEntries().isEmpty()) {
            warning.accept("实体边界目录包含意外的生物类型，请检查 Paper API 变化："
                    + joinNames(report.invalidLivingEntries()));
        }
        if (report.cataloguedCount() != PAPER_26_2_CATALOG_SIZE
                || report.guardedCount() != PAPER_26_2_GUARDED_SIZE) {
            warning.accept("实体边界目录数量异常：目录=" + report.cataloguedCount()
                    + "（应为 " + PAPER_26_2_CATALOG_SIZE + "），受保护="
                    + report.guardedCount() + "（应为 " + PAPER_26_2_GUARDED_SIZE + "）。");
        }
        return report;
    }

    private static boolean isBoundaryObjectCandidate(EntityType type) {
        return type != EntityType.UNKNOWN
                && (!type.isAlive() || ALIVE_OBJECT_EXCEPTIONS.contains(type));
    }

    private static Map<EntityType, BoundaryCategory> createCatalog() {
        EnumMap<EntityType, BoundaryCategory> categories = new EnumMap<>(EntityType.class);

        register(categories, BoundaryCategory.BLOCK_AND_TNT,
                EntityType.FALLING_BLOCK,
                EntityType.TNT
        );

        register(categories, BoundaryCategory.VEHICLE,
                EntityType.ACACIA_BOAT,
                EntityType.ACACIA_CHEST_BOAT,
                EntityType.BAMBOO_CHEST_RAFT,
                EntityType.BAMBOO_RAFT,
                EntityType.BIRCH_BOAT,
                EntityType.BIRCH_CHEST_BOAT,
                EntityType.CHERRY_BOAT,
                EntityType.CHERRY_CHEST_BOAT,
                EntityType.CHEST_MINECART,
                EntityType.COMMAND_BLOCK_MINECART,
                EntityType.DARK_OAK_BOAT,
                EntityType.DARK_OAK_CHEST_BOAT,
                EntityType.FURNACE_MINECART,
                EntityType.HOPPER_MINECART,
                EntityType.JUNGLE_BOAT,
                EntityType.JUNGLE_CHEST_BOAT,
                EntityType.MANGROVE_BOAT,
                EntityType.MANGROVE_CHEST_BOAT,
                EntityType.MINECART,
                EntityType.OAK_BOAT,
                EntityType.OAK_CHEST_BOAT,
                EntityType.PALE_OAK_BOAT,
                EntityType.PALE_OAK_CHEST_BOAT,
                EntityType.SPAWNER_MINECART,
                EntityType.SPRUCE_BOAT,
                EntityType.SPRUCE_CHEST_BOAT,
                EntityType.TNT_MINECART
        );

        register(categories, BoundaryCategory.DROPPED_ENTITY,
                EntityType.EXPERIENCE_ORB,
                EntityType.ITEM
        );

        register(categories, BoundaryCategory.PROJECTILE,
                EntityType.ARROW,
                EntityType.BREEZE_WIND_CHARGE,
                EntityType.DRAGON_FIREBALL,
                EntityType.EGG,
                EntityType.ENDER_PEARL,
                EntityType.EXPERIENCE_BOTTLE,
                EntityType.FIREBALL,
                EntityType.FIREWORK_ROCKET,
                EntityType.FISHING_BOBBER,
                EntityType.LINGERING_POTION,
                EntityType.LLAMA_SPIT,
                EntityType.SHULKER_BULLET,
                EntityType.SMALL_FIREBALL,
                EntityType.SNOWBALL,
                EntityType.SPECTRAL_ARROW,
                EntityType.SPLASH_POTION,
                EntityType.TRIDENT,
                EntityType.WIND_CHARGE,
                EntityType.WITHER_SKULL
        );

        register(categories, BoundaryCategory.EFFECT_ENTITY,
                EntityType.AREA_EFFECT_CLOUD,
                EntityType.EVOKER_FANGS,
                EntityType.LIGHTNING_BOLT
        );

        register(categories, BoundaryCategory.SPECIAL_ENTITY,
                EntityType.ARMOR_STAND,
                EntityType.BLOCK_DISPLAY,
                EntityType.END_CRYSTAL,
                EntityType.GLOW_ITEM_FRAME,
                EntityType.INTERACTION,
                EntityType.ITEM_DISPLAY,
                EntityType.ITEM_FRAME,
                EntityType.LEASH_KNOT,
                EntityType.MANNEQUIN,
                EntityType.MARKER,
                EntityType.OMINOUS_ITEM_SPAWNER,
                EntityType.PAINTING,
                EntityType.TEXT_DISPLAY
        );

        register(categories, BoundaryCategory.EXEMPT, EntityType.EYE_OF_ENDER);

        if (categories.size() != PAPER_26_2_CATALOG_SIZE) {
            throw new IllegalStateException("Paper 26.2 实体边界目录应有 "
                    + PAPER_26_2_CATALOG_SIZE + " 项，实际为 " + categories.size());
        }
        long guardedCount = categories.values().stream()
                .filter(BoundaryCategory::isGuarded)
                .count();
        if (guardedCount != PAPER_26_2_GUARDED_SIZE) {
            throw new IllegalStateException("Paper 26.2 受保护实体应有 "
                    + PAPER_26_2_GUARDED_SIZE + " 项，实际为 " + guardedCount);
        }

        return Collections.unmodifiableMap(categories);
    }

    private static void register(
            EnumMap<EntityType, BoundaryCategory> categories,
            BoundaryCategory category,
            EntityType... entityTypes
    ) {
        for (EntityType entityType : entityTypes) {
            BoundaryCategory previous = categories.put(entityType, category);
            if (previous != null) {
                throw new IllegalStateException("实体被重复分类：" + entityType
                        + "（" + previous + " / " + category + "）");
            }
        }
    }

    private static Set<EntityType> immutableEnumSet(EnumSet<EntityType> values) {
        if (values.isEmpty()) {
            return Set.of();
        }
        return Collections.unmodifiableSet(EnumSet.copyOf(values));
    }

    private static String joinNames(Set<EntityType> values) {
        return values.stream()
                .map(Enum::name)
                .sorted()
                .reduce((left, right) -> left + ", " + right)
                .orElse("无");
    }

    record CoverageReport(
            int cataloguedCount,
            int guardedCount,
            Set<EntityType> unsupportedNonLivingTypes,
            Set<EntityType> invalidLivingEntries
    ) {
        CoverageReport {
            unsupportedNonLivingTypes = Set.copyOf(unsupportedNonLivingTypes);
            invalidLivingEntries = Set.copyOf(invalidLivingEntries);
        }

        boolean isComplete() {
            return cataloguedCount == PAPER_26_2_CATALOG_SIZE
                    && guardedCount == PAPER_26_2_GUARDED_SIZE
                    && unsupportedNonLivingTypes.isEmpty()
                    && invalidLivingEntries.isEmpty();
        }
    }
}
