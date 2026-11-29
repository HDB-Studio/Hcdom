package cn.lunadeer.dominion.api.dtos.flag;

import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Registry for logical flag groups used by Dominion's permission UIs.
 * <p>
 * Groups affect presentation and bulk editing only; they do not change the
 * result of privilege evaluation. Registered groups retain insertion order.
 */
public final class FlagGroups {
    private static final Map<String, EnvFlagGroup> ENV_GROUPS = new LinkedHashMap<>();
    private static final Map<String, PriFlagGroup> PRI_GROUPS = new LinkedHashMap<>();
    private static final AtomicLong REVISION = new AtomicLong();

    private FlagGroups() {
    }

    /**
     * Registers an environment flag group.
     *
     * @param plugin the plugin requesting registration
     * @param group  the group to register
     * @return {@code true} when the group was registered; {@code false} when
     *         its identifier is already registered or is reserved
     */
    public static synchronized boolean registerEnvFlagGroup(@NotNull JavaPlugin plugin,
                                                            @NotNull EnvFlagGroup group) {
        return register(ENV_GROUPS, group);
    }

    /**
     * Registers a privilege flag group.
     *
     * @param plugin the plugin requesting registration
     * @param group  the group to register
     * @return {@code true} when the group was registered; {@code false} when
     *         its identifier is already registered or is reserved
     */
    public static synchronized boolean registerPriFlagGroup(@NotNull JavaPlugin plugin,
                                                            @NotNull PriFlagGroup group) {
        return register(PRI_GROUPS, group);
    }

    /**
     * Removes an environment flag group from the registry.
     *
     * @param id the identifier of the group to remove
     * @return the removed group, or {@code null} if no group has that identifier
     */
    public static synchronized @Nullable EnvFlagGroup unregisterEnvFlagGroup(@NotNull String id) {
        return unregister(ENV_GROUPS, id);
    }

    /**
     * Removes a privilege flag group from the registry.
     *
     * @param id the identifier of the group to remove
     * @return the removed group, or {@code null} if no group has that identifier
     */
    public static synchronized @Nullable PriFlagGroup unregisterPriFlagGroup(@NotNull String id) {
        return unregister(PRI_GROUPS, id);
    }

    /**
     * Looks up an environment flag group by identifier.
     *
     * @param id the group identifier
     * @return the registered group, or {@code null} when it is not registered
     */
    public static synchronized @Nullable EnvFlagGroup getEnvFlagGroup(@NotNull String id) {
        return ENV_GROUPS.get(id);
    }

    /**
     * Looks up a privilege flag group by identifier.
     *
     * @param id the group identifier
     * @return the registered group, or {@code null} when it is not registered
     */
    public static synchronized @Nullable PriFlagGroup getPriFlagGroup(@NotNull String id) {
        return PRI_GROUPS.get(id);
    }

    /**
     * Gets all registered environment flag groups in registration order.
     *
     * @return an immutable snapshot of the registered groups
     */
    public static synchronized @NotNull List<EnvFlagGroup> getEnvFlagGroups() {
        return List.copyOf(ENV_GROUPS.values());
    }

    /**
     * Gets all registered privilege flag groups in registration order.
     *
     * @return an immutable snapshot of the registered groups
     */
    public static synchronized @NotNull List<PriFlagGroup> getPriFlagGroups() {
        return List.copyOf(PRI_GROUPS.values());
    }

    /**
     * Creates a dynamic group containing environment flags not in a registered group.
     * The returned group is not added to the registry.
     *
     * @return the current ungrouped environment flags
     */
    public static synchronized @NotNull EnvFlagGroup getUngroupedEnvFlags() {
        LinkedHashSet<EnvFlag> grouped = new LinkedHashSet<>();
        ENV_GROUPS.values().forEach(group -> grouped.addAll(group.getFlags()));
        List<EnvFlag> flags = Flags.getActiveEnvFlags().stream().filter(flag -> !grouped.contains(flag)).toList();
        return new EnvFlagGroup("ungrouped", "Ungrouped", "Flags that are not assigned to a configured group.",
                Material.PAPER, "minecraft:items/item/paper", flags);
    }

    /**
     * Creates a dynamic group containing privilege flags not in a registered group.
     * The returned group is not added to the registry.
     *
     * @return the current ungrouped privilege flags
     */
    public static synchronized @NotNull PriFlagGroup getUngroupedPriFlags() {
        LinkedHashSet<PriFlag> grouped = new LinkedHashSet<>();
        PRI_GROUPS.values().forEach(group -> grouped.addAll(group.getFlags()));
        List<PriFlag> flags = Flags.getActivePriFlags().stream().filter(flag -> !grouped.contains(flag)).toList();
        return new PriFlagGroup("ungrouped", "Ungrouped", "Flags that are not assigned to a configured group.",
                Material.PAPER, "minecraft:items/item/paper", flags);
    }

    /**
     * Gets the registry revision.
     * <p>
     * The revision changes when a group is added, removed, reloaded, or its
     * presentation metadata changes.
     *
     * @return the current registry revision
     */
    public static long getRevision() {
        return REVISION.get();
    }

    /**
     * Replaces the configured groups during plugin configuration loading.
     *
     * @param environment the environment groups to load
     * @param privilege   the privilege groups to load
     */
    @ApiStatus.Internal
    public static synchronized void replaceConfiguredGroups(@NotNull Collection<EnvFlagGroup> environment,
                                                            @NotNull Collection<PriFlagGroup> privilege) {
        detachAll(ENV_GROUPS.values());
        detachAll(PRI_GROUPS.values());
        ENV_GROUPS.clear();
        PRI_GROUPS.clear();
        for (EnvFlagGroup group : environment) putLoaded(ENV_GROUPS, group);
        for (PriFlagGroup group : privilege) putLoaded(PRI_GROUPS, group);
        REVISION.incrementAndGet();
    }

    /**
     * Creates the built-in default environment groups.
     * <p>
     * These are the subcategories of the "creature" category. Every group answers one question
     * ("which creature changes blocks?", "which explosions destroy things?") so the same switch
     * is never shown under two different headings. Every active environment flag is assigned to
     * exactly one group: duplicates would show the same switch twice in the UI and omissions
     * would make a flag unreachable, so both are enforced by a unit test.
     *
     * @return the default environment groups in display order
     */
    @ApiStatus.Internal
    public static @NotNull List<EnvFlagGroup> defaultEnvironmentGroups() {
        return List.of(
                // Covers natural spawning, spawn eggs, breeding, boss spawning and the master
                // switch that enables or disables every spawner in the dominion.
                env("spawning", "Creature Spawning and Breeding", "Natural spawning, spawner spawning, spawn eggs, breeding and boss spawning.",
                        Material.SPAWNER, "minecraft:blocks/block/spawner",
                        Flags.ANIMAL_SPAWN, Flags.ANIMAL_BREED,
                        Flags.VILLAGER_SPAWN, Flags.VILLAGER_SPAWN_EGG, Flags.VILLAGER_BREED,
                        Flags.MONSTER_SPAWN, Flags.MONSTER_SPAWN_EGG,
                        Flags.ENDER_MAN_SPAWN, Flags.WITHER_SPAWN, Flags.DRAGON_SPAWN, Flags.SPAWNER_SPAWN,
                        Flags.OMINOUS_SPAWN),
                env("movement", "Creature Movement and Trampling", "Creature movement, enderman teleportation and farmland trampling.",
                        Material.LEAD, "minecraft:items/item/lead",
                        Flags.ANIMAL_MOVE, Flags.MONSTER_MOVE, Flags.ENDER_MAN_TELEPORT),
                // Creature-caused explosions belong to creature damage, not to the generic
                // explosion group: one switch per creature source covers blocks, entities and
                // decorative entities.
                env("block-changes", "Creature Damage",
                        "Blocks, crops and containers changed by creatures, creature projectiles and wind charges.",
                        Material.ENDERMAN_SPAWN_EGG, "minecraft:items/item/enderman_spawn_egg",
                        Flags.MOB_TRAMPLE, Flags.ENDER_MAN_PICKUP_BLOCK, Flags.GHAST_DAMAGE,
                        Flags.WITHER_BREAK_BLOCK, Flags.DRAGON_BREAK_BLOCK, Flags.SNOW_GOLEM_LEAVE_TRAIL,
                        Flags.CREEPER_EXPLODE, Flags.ARMOR_STAND_MOB_DAMAGE,
                        Flags.MOB_BREAK_CROPS, Flags.COPPER_GOLEM_CHEST, Flags.ALLAY_PICKUP_ITEM,
                        Flags.BREEZE_SHOOT_WIND_CHARGE, Flags.BREEZE_WIND_CHARGE_INTERACT,
                        Flags.SILVERFISH_INFEST_BLOCK,
                        Flags.RAVAGER_BREAK_BLOCK, Flags.MOB_PROJECTILE,
                        Flags.EVOKER_FANGS_DAMAGE, Flags.WARDEN_SONIC_BOOM_DAMAGE,
                        Flags.GUARDIAN_LASER_DAMAGE),
                env("creature-items", "Creature Damage and Items", "Monsters harming players and mob drops.",
                        Material.SKELETON_SPAWN_EGG, "minecraft:items/item/skeleton_spawn_egg",
                        Flags.MONSTER_DAMAGE, Flags.MOB_DROP_ITEM),
                env("decorations", "Entities", "Cushions destroyed by creatures or the environment.",
                        Material.ARMOR_STAND, "minecraft:items/item/armor_stand",
                        Flags.CUSHION_MOB_DAMAGE, Flags.CUSHION_ENVIRONMENT_BREAK),
                // One group for the remaining (non-creature) explosion sources: splitting block
                // damage from entity damage made the same sources (TNT, ...) appear twice.
                env("explosions", "Explosions", "Block and entity damage caused by TNT, end crystals, fireballs, fireworks, beds and respawn anchors.",
                        Material.TNT, "minecraft:blocks/block/tnt_side",
                        // one source per row: block damage, then damage to every entity
                        Flags.TNT_EXPLODE, Flags.TNT_DAMAGE_ENTITY,
                        Flags.ENDER_CRYSTAL_EXPLODE, Flags.ENDER_CRYSTAL_DAMAGE_ENTITY,
                        Flags.FIREBALL_EXPLODE, Flags.FIREBALL_DAMAGE_ENTITY,
                        Flags.BED_EXPLODE, Flags.BED_DAMAGE_ENTITY,
                        Flags.ANCHOR_EXPLODE, Flags.ANCHOR_DAMAGE_ENTITY,
                        Flags.FIREWORK_DAMAGE_ENTITY),
                env("natural-changes", "Natural Changes",
                        "Gravity, ice, snow, decay, fire, burning and natural block changes.",
                        Material.GRASS_BLOCK, "minecraft:blocks/block/grass_block_side",
                        Flags.GRAVITY_BLOCK, Flags.ICE_MELT, Flags.ICE_FORM_NATURAL, Flags.ICE_FORM_FROST_WALKER,
                        Flags.SNOW_ACCUMULATION, Flags.SNOW_MELT, Flags.DECAY,
                        Flags.NETHER_PORTAL_CREATE,
                        Flags.FIRE_SPREAD, Flags.BURN_BLOCK, Flags.BURN_ENTITY_FIRE, Flags.BURN_ENTITY_LAVA),
                env("mechanisms", "External Mechanisms",
                        "Hoppers, pressure plates, buttons, targets and wind-charge interactions across dominion boundaries.",
                        Material.REDSTONE, "minecraft:items/item/redstone",
                        Flags.HOPPER_IN, Flags.HOPPER_OUTSIDE, Flags.TRIG_PRESSURE_PROJ,
                        Flags.TRIG_PRESSURE_MOB, Flags.TRIG_PRESSURE_DROP,
                        Flags.BUTTON_PROJECTILE, Flags.TARGET_PROJECTILE,
                        Flags.WIND_CHARGE_INTERACT),
                env("visuals", "Visuals and Border",
                        "Border display, vehicle boundary, external fluid flow and piston movement.",
                        Material.BEACON, "minecraft:blocks/block/beacon",
                        Flags.SHOW_BORDER, Flags.FLOW_IN_WATER, Flags.FLOW_IN_LAVA, Flags.PISTON_OUTSIDE,
                        Flags.VEHICLE_BOUNDARY, Flags.ITEM_BOUNDARY, Flags.POTION_BOUNDARY)
        );
    }

    /**
     * Creates the built-in default privilege groups.
     * <p>
     * These are the subcategories of the "player" category. Every active privilege flag is
     * assigned to exactly one group; see {@link #defaultEnvironmentGroups()} for why duplicates
     * and omissions are rejected.
     *
     * @return the default privilege groups in display order
     */
    @ApiStatus.Internal
    public static @NotNull List<PriFlagGroup> defaultPrivilegeGroups() {
        return List.of(
                pri("administration", "Administration", "Dominion administration privileges.",
                        Material.NETHER_STAR, "minecraft:items/item/nether_star",
                        Flags.ADMIN, Flags.RESIZE, Flags.RENAME),
                pri("movement", "Movement", "Movement and travel inside a dominion.",
                        Material.LEATHER_BOOTS, "minecraft:items/item/leather_boots",
                        Flags.MOVE, Flags.TELEPORT, Flags.FLY, Flags.RIDING, Flags.ENDER_PEARL),
                // Flower pot interaction lives here next to its content flags so the flower pot is not
                // split between "building" and "containers".
                pri("building", "Building", "Place and remove blocks, liquids, flower pots and fire.",
                        Material.BRICKS, "minecraft:blocks/block/bricks",
                        Flags.PLACE, Flags.BREAK_BLOCK, Flags.PLACE_LIQUID, Flags.BREAK_LIQUID,
                        Flags.PLACE_FLOWER_POT_CONTENT, Flags.BREAK_FLOWER_POT_CONTENT, Flags.FLOWER_POT, Flags.IGNITE),
                pri("decoration", "Entities", "Armor stands, hanging entities, item frames and cushions.",
                        Material.ITEM_FRAME, "minecraft:items/item/item_frame",
                        Flags.PLACE_ARMOR_STAND, Flags.PLACE_HANGING_ENTITY,
                        Flags.ARMOR_STAND_DIRECT_BREAK, Flags.ARMOR_STAND_PROJECTILE_BREAK,
                        Flags.HANGING_ENTITY_DIRECT_BREAK, Flags.HANGING_ENTITY_PROJECTILE_BREAK,
                        Flags.ARMOR_STAND_INTERACTIVE, Flags.ITEM_FRAME_CONTENT, Flags.ITEM_FRAME_INTERACTIVE,
                        Flags.CUSHION_PLACE, Flags.CUSHION_BREAK),
                pri("items", "Item Management", "Pick up and drop items.",
                        Material.DIAMOND, "minecraft:items/item/diamond", Flags.PICK_UP, Flags.DROP_ITEM),
                // Doors, buttons, levers, pressure plates and redstone parts share one purpose:
                // operating mechanisms. Keeping them apart duplicated the same theme.
                pri("mechanisms", "Access and Redstone", "Doors, switches and redstone components.",
                        Material.LEVER, "minecraft:items/item/lever",
                        Flags.DOOR, Flags.TRAPDOOR, Flags.FENCE_GATE, Flags.BUTTON, Flags.LEVER, Flags.PRESSURE,
                        Flags.RED_STONE_POWDER, Flags.REPEATER, Flags.COMPARER, Flags.NOTE_BLOCK),
                pri("containers", "Containers", "Openable storage containers and processing blocks.",
                        Material.CHEST, "minecraft:chests/entity/chest/normal",
                        Flags.CHEST, Flags.BARREL, Flags.SHULKER_BOX, Flags.COPPER_CHEST, Flags.SHELF,
                        Flags.BOOKSHELF, Flags.HOPPER, Flags.DROPPER, Flags.DISPENSER,
                        Flags.FURNACE, Flags.BLAST_FURNACE, Flags.SMOKER),
                pri("workstations", "Workstations", "Crafting, utility and information blocks.",
                        Material.CRAFTING_TABLE, "minecraft:blocks/block/crafting_table_side",
                        Flags.CRAFT, Flags.CRAFTER, Flags.ANVIL, Flags.ENCHANT, Flags.BREW,
                        Flags.BEACON, Flags.JUKEBOX, Flags.LECTERN, Flags.EDIT_SIGN),
                pri("rest", "Rest and Respawn", "Beds, respawn anchors and dragon eggs.",
                        Material.RED_BED, "minecraft:blocks/block/red_bed_foot_east",
                        Flags.BED, Flags.ANCHOR, Flags.DRAGON_EGG),
                pri("vehicles", "Vehicles", "Create and destroy vehicles.",
                        Material.MINECART, "minecraft:items/item/minecart",
                        Flags.VEHICLE_SPAWN, Flags.VEHICLE_DESTROY),
                pri("farming", "Farming", "Crops, trees, beekeeping and food.",
                        Material.WHEAT, "minecraft:items/item/wheat",
                        Flags.HARVEST, Flags.SOWING, Flags.FERTILIZER, Flags.PLANT_TREE,
                        Flags.HONEY, Flags.CAKE),
                // A single-flag "trading" group reads as a leftover; villager trading belongs with
                // the other creature interactions.
                pri("creature-care", "Creature Care and Trading", "Feed, shear, leash, dye and trade with creatures.",
                        Material.SADDLE, "minecraft:items/item/saddle",
                        Flags.FEED, Flags.SHEAR, Flags.LEASH, Flags.DYE, Flags.TRADE),
                pri("projectiles", "Projectiles", "Launch and use projectiles.",
                        Material.BOW, "minecraft:items/item/bow",
                        Flags.PROJECTILE_CHARGE, Flags.ARROW_LAUNCH, Flags.ARROW_HIT, Flags.ARROW_DAMAGE,
                        Flags.TRIDENT_LAUNCH, Flags.TRIDENT_HIT,
                        Flags.FIREBALL_LAUNCH, Flags.FIREBALL_HIT,
                        Flags.WIND_CHARGE_LAUNCH, Flags.WIND_CHARGE_HIT, Flags.WIND_CHARGE_EXPLODE,
                        Flags.EGG, Flags.HOOK, Flags.POTION),
                pri("combat", "Combat", "Combat, raids and entity damage.",
                        Material.DIAMOND_SWORD, "minecraft:items/item/diamond_sword",
                        Flags.PVP, Flags.MONSTER_KILLING, Flags.ANIMAL_KILLING,
                        Flags.VILLAGER_KILLING, Flags.RAID)
        );
    }

    private static <T extends FlagGroup<?>> boolean register(Map<String, T> groups, T group) {
        if (group.getId().equals("ungrouped")) return false;
        if (groups.containsKey(group.getId())) return false;
        putLoaded(groups, group);
        REVISION.incrementAndGet();
        return true;
    }

    private static <T extends FlagGroup<?>> T unregister(Map<String, T> groups, String id) {
        T removed = groups.remove(id);
        if (removed != null) {
            removed.detachChangeListener();
            REVISION.incrementAndGet();
        }
        return removed;
    }

    private static <T extends FlagGroup<?>> void putLoaded(Map<String, T> groups, T group) {
        if (group.getId().equals("ungrouped")) {
            throw new IllegalArgumentException("'ungrouped' is reserved for the dynamic fallback group");
        }
        if (groups.putIfAbsent(group.getId(), group) != null) {
            throw new IllegalArgumentException("Duplicate flag group id: " + group.getId());
        }
        group.attachChangeListener(REVISION::incrementAndGet);
    }

    private static void detachAll(Collection<? extends FlagGroup<?>> groups) {
        groups.forEach(FlagGroup::detachChangeListener);
    }

    private static EnvFlagGroup env(String id, String name, String description, Material material,
                                    String icon, EnvFlag... flags) {
        return new EnvFlagGroup(id, name, description, material, icon, List.of(flags));
    }

    private static PriFlagGroup pri(String id, String name, String description, Material material,
                                    String icon, PriFlag... flags) {
        return new PriFlagGroup(id, name, description, material, icon, List.of(flags));
    }
}
