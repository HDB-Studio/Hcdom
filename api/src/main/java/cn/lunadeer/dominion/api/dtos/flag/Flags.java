package cn.lunadeer.dominion.api.dtos.flag;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.events.FlagRegisterEvent;
import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.ApiStatus;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Built-in environment and privilege flags and the flag registry.
 * <p>
 * The public constants are the canonical flag instances. Custom flags can be
 * registered with {@link #registerEnvFlag(JavaPlugin, EnvFlag)} or
 * {@link #registerPriFlag(JavaPlugin, PriFlag)}. Legacy constants are kept
 * as read-only aliases for older integrations and as migration sources.
 * Public lookups include these aliases; active-flag methods exclude them
 * from configuration and management interfaces. Registry lists are immutable
 * snapshots in registration order; retrieve a new snapshot after registration.
 */
public class Flags {

        /**
         * Native wind-charge item where the server provides it (1.20.5+). The lowest supported
         * API (1.20.1) falls back to a fire charge so class loading never fails there.
         */
        private static Material windChargeMaterial() {
                Material material = Material.matchMaterial("WIND_CHARGE");
                return material == null ? Material.FIRE_CHARGE : material;
        }

        // ================================== ENV(Environment)

        // animals
        /** Controls natural, world-generated or spawner-driven animal spawning. */
        public static final EnvFlag ANIMAL_SPAWN = new EnvFlag("animal_spawn", "Animal Spawn",
                        "Whether animals can spawn naturally or from spawners (not breeding or spawn eggs).", true, true,
                        Material.COW_SPAWN_EGG, "minecraft:items/item/cow_spawn_egg");
        /** Controls animal breeding. */
        public static final EnvFlag ANIMAL_BREED = new EnvFlag("animal_breed", "Animal Breeding",
                        "Whether animal breeding can create offspring.", true, true, Material.WHEAT, "minecraft:items/item/wheat");
        /** Controls animal movement inside a dominion. */
        public static final EnvFlag ANIMAL_MOVE = new EnvFlag("animal_move", "Animal Move",
                        "Whether animals can move in dominion.", true, true, Material.CHERRY_FENCE, "minecraft:blocks/block/cherry_planks");
        /** Controls natural, world-generated or spawner-driven villager spawning. */
        public static final EnvFlag VILLAGER_SPAWN = new EnvFlag("villager_spawn", "Villager Spawn",
                        "Whether villagers can spawn naturally or from spawners (not breeding or spawn eggs).", true, true,
                        Material.VILLAGER_SPAWN_EGG, "minecraft:items/item/villager_spawn_egg");
        /** Controls villager breeding. */
        public static final EnvFlag VILLAGER_BREED = new EnvFlag("villager_breed", "Villager Breeding",
                        "Whether villager breeding can create children.", true, true, Material.BREAD, "minecraft:items/item/bread");
        /** Controls creation of villagers with spawn eggs. */
        public static final EnvFlag VILLAGER_SPAWN_EGG = new EnvFlag("villager_spawn_egg", "Villager Spawn Egg",
                        "Whether villagers can be created with spawn eggs.", true, true, Material.VILLAGER_SPAWN_EGG, "minecraft:items/item/villager_spawn_egg");

        // monster
        /** Controls natural, world-generated or spawner-driven monster spawning. */
        public static final EnvFlag MONSTER_SPAWN = new EnvFlag("monster_spawn", "Monster Spawn",
                        "Whether monsters can spawn naturally or from spawners. Endermen, withers and the ender dragon use their own switches.", true, true, Material.ZOMBIE_SPAWN_EGG, "minecraft:items/item/zombie_spawn_egg");
        /** Controls creation of monsters with spawn eggs. */
        public static final EnvFlag MONSTER_SPAWN_EGG = new EnvFlag("monster_spawn_egg", "Monster Spawn Egg",
                        "Whether monsters can be created with spawn eggs.", true, true, Material.ZOMBIE_SPAWN_EGG, "minecraft:items/item/zombie_spawn_egg");
        /** Controls monster movement inside a dominion. */
        public static final EnvFlag MONSTER_MOVE = new EnvFlag("monster_move", "Monster Move",
                        "Whether monster can move in dominion.", true, true, Material.CRIMSON_FENCE, "minecraft:blocks/block/crimson_planks");
        /** Controls damage dealt to players by monsters. */
        public static final EnvFlag MONSTER_DAMAGE = new EnvFlag("monster_damage", "Monster Kill Player",
                        "Whether monster can do harm to player.", true, true, Material.SKELETON_SPAWN_EGG, "minecraft:items/item/skeleton_spawn_egg");
        /** Controls allays picking up dropped items. */
        public static final EnvFlag ALLAY_PICKUP_ITEM = new EnvFlag("allay_pickup_item", "Allay Pick Up Item",
                        "Whether allays can pick up dropped items.", false, true, Material.ALLAY_SPAWN_EGG, "minecraft:items/item/allay_spawn_egg");
        /** Controls snow golems leaving a snow trail on the ground. */
        public static final EnvFlag SNOW_GOLEM_LEAVE_TRAIL = new EnvFlag("snow_golem_leave_trail", "Snow Golem Leave Trail",
                        "Whether snow golems can leave a trail of snow on the ground.", true, true, Material.SNOWBALL, "minecraft:items/item/snowball");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #ENDER_MAN_PICKUP_BLOCK}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag ENDER_MAN = new EnvFlag("ender_man", "Enderman Block Movement",
                        "Former combined permission for Endermen picking up or placing blocks.", false, true, Material.ENDERMAN_SPAWN_EGG, "minecraft:items/item/enderman_spawn_egg");
        /** Controls Endermen picking up or placing blocks (combined switch). */
        public static final EnvFlag ENDER_MAN_PICKUP_BLOCK = new EnvFlag("ender_man_pickup_block", "Enderman Block Movement",
                        "Whether Endermen can pick up or place blocks.", false, true, Material.ENDERMAN_SPAWN_EGG, "minecraft:items/item/enderman_spawn_egg");
        /**
         * Read-only compatibility alias; Endermen block movement is now a single switch.
         *
         * @deprecated runtime reads use {@link #ENDER_MAN_PICKUP_BLOCK}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag ENDER_MAN_PLACE_BLOCK = new EnvFlag("ender_man_place_block", "Enderman Block Movement",
                        "Former separate permission for Endermen placing blocks.", false, true, Material.ENDERMAN_SPAWN_EGG, "minecraft:items/item/enderman_spawn_egg");
        /** Controls ghast fireball damage as a branch switch inside creature damage. */
        public static final EnvFlag GHAST_DAMAGE = new EnvFlag("ghast_damage", "Ghast Damage",
                        "Whether ghast fireballs can destroy blocks or damage entities and decorative entities.",
                        false, true, Material.GHAST_TEAR, "minecraft:items/item/ghast_tear");
        /** Controls Enderman spawning independently of the generic monster spawn switch. */
        public static final EnvFlag ENDER_MAN_SPAWN = new EnvFlag("ender_man_spawn", "Enderman Spawn",
                        "Whether endermen can spawn. This switch is independent of monster spawning.", true, true, Material.ENDERMAN_SPAWN_EGG, "minecraft:items/item/enderman_spawn_egg");
        /** Controls Enderman teleportation. */
        public static final EnvFlag ENDER_MAN_TELEPORT = new EnvFlag("ender_man_teleport", "Enderman Teleport",
                        "Whether endermen can teleport.", false, true, Material.ENDER_PEARL, "minecraft:items/item/ender_pearl");

        // explode
        /** Controls TNT explosion block damage. */
        public static final EnvFlag TNT_EXPLODE = new EnvFlag("tnt_explode", "TNT Block Damage",
                        "Whether TNT explosions can destroy blocks.", false, true, Material.TNT, "minecraft:blocks/block/tnt_side");
        /** Controls TNT explosion damage to ordinary entities. */
        public static final EnvFlag TNT_DAMAGE_ENTITY = new EnvFlag("tnt_damage_entity", "TNT Entity Damage",
                        "Whether TNT explosions can damage entities, including hanging entities and armor stands.", false, true, Material.TNT, "minecraft:blocks/block/tnt_side");
        /** Controls Wither spawning. */
        public static final EnvFlag WITHER_SPAWN = new EnvFlag("wither_spawn", "Wither Spawn",
                        "Whether withers can spawn. Independent of monster spawning.", false, true, Material.WITHER_SKELETON_SKULL, "minecraft:blocks/block/stone");
        /** Controls Ender Dragon spawning. */
        public static final EnvFlag DRAGON_SPAWN = new EnvFlag("dragon_spawn", "Ender Dragon Spawn",
                        "Whether the ender dragon can spawn. Independent of monster spawning.", true, true, Material.ENDER_DRAGON_SPAWN_EGG, "minecraft:items/item/ender_dragon_spawn_egg");
        /** Master switch for every spawner in a dominion (normal monster and trial spawners). */
        public static final EnvFlag SPAWNER_SPAWN = new EnvFlag("spawner_spawn", "Spawner Spawning",
                        "Whether spawners can spawn creatures. When disabled, all spawner spawning stops; when enabled, the matching creature spawn switch still applies.",
                        true, true, Material.SPAWNER, "minecraft:blocks/block/spawner");
        /** Controls ominous item spawner entities (trial-spawner ominous rewards). */
        public static final EnvFlag OMINOUS_SPAWN = new EnvFlag("ominous_spawn", "Ominous Item Spawn",
                        "Whether ominous item spawners can spawn ominous items in this dominion.",
                        true, true, Material.SCULK_SHRIEKER, "minecraft:blocks/block/sculk_shrieker");
        /**
         * Read-only compatibility alias; wither explosions are now covered by the single
         * wither destruction switch.
         *
         * @deprecated runtime reads use {@link #WITHER_BREAK_BLOCK}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag WITHER_EXPLODE = new EnvFlag("wither_explode", "Wither Explosion",
                        "Former separate permission for wither explosions.", false, true,
                        Material.NETHER_STAR, "minecraft:items/item/nether_star");
        /** Controls wither block breaking and every explosion caused by a wither. */
        public static final EnvFlag WITHER_BREAK_BLOCK = new EnvFlag("wither_break_block", "Wither Block Breaking",
                        "Whether withers can break blocks and their explosions can damage entities and decorative entities.",
                        false, true, Material.WITHER_SKELETON_SKULL, "minecraft:blocks/block/stone");
        /** Controls every explosion caused by a Creeper. */
        public static final EnvFlag CREEPER_EXPLODE = new EnvFlag("creeper_explode", "Creeper Explosion",
                        "Whether creeper explosions can destroy blocks or damage entities and decorative entities.", false, true,
                        Material.CREEPER_HEAD, "minecraft:blocks/block/stone");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #CREEPER_EXPLODE}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag CREEPER_DAMAGE_ENTITY = new EnvFlag("creeper_damage_entity",
                        "Creeper Entity Damage",
                        "Former creeper entity damage switch.", false, true,
                        Material.CREEPER_HEAD, "minecraft:blocks/block/stone");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #WITHER_BREAK_BLOCK}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag WITHER_SKULL_EXPLODE = new EnvFlag("wither_skull_explode",
                        "Wither Skull Block Damage", "Former wither skull block damage switch.", false, true,
                        Material.WITHER_SKELETON_SKULL, "minecraft:blocks/block/stone");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #WITHER_BREAK_BLOCK}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag WITHER_SKULL_DAMAGE_ENTITY = new EnvFlag("wither_skull_damage_entity",
                        "Wither Skull Entity Damage",
                        "Former wither skull entity damage switch.", false, true,
                        Material.WITHER_SKELETON_SKULL, "minecraft:blocks/block/stone");
        /** Controls End Crystal explosion block damage. */
        public static final EnvFlag ENDER_CRYSTAL_EXPLODE = new EnvFlag("ender_crystal_explode",
                        "End Crystal Block Damage", "Whether end crystal explosions can destroy blocks.", false, true,
                        Material.END_CRYSTAL, "minecraft:items/item/end_crystal");
        /** Controls End Crystal explosion damage to entities, including decorative entities. */
        public static final EnvFlag ENDER_CRYSTAL_DAMAGE_ENTITY = new EnvFlag("ender_crystal_damage_entity",
                        "End Crystal Entity Damage",
                        "Whether end crystal explosions can damage entities, including hanging entities and armor stands.", false, true,
                        Material.END_CRYSTAL, "minecraft:items/item/end_crystal");
        /** Controls Fireball explosion block damage. */
        public static final EnvFlag FIREBALL_EXPLODE = new EnvFlag("fireball_explode", "Fireball Block Damage",
                        "Whether fireball explosions can destroy blocks.", false, true, Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /** Controls Fireball explosion damage to entities, including decorative entities. */
        public static final EnvFlag FIREBALL_DAMAGE_ENTITY = new EnvFlag("fireball_damage_entity",
                        "Fireball Entity Damage",
                        "Whether fireball explosions can damage entities, including hanging entities and armor stands.", false, true,
                        Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /** Controls firework damage to entities without preventing launches or visual explosions. */
        public static final EnvFlag FIREWORK_DAMAGE_ENTITY = new EnvFlag("firework_damage_entity",
                        "Firework Entity Damage",
                        "Whether fireworks can damage entities. Does not prevent firework effects or elytra boosting.", false, true,
                        Material.FIREWORK_ROCKET, "minecraft:items/item/firework_rocket");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #TNT_DAMAGE_ENTITY}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag TNT_DAMAGE_ARMOR_STAND = new EnvFlag("tnt_damage_armor_stand",
                        "TNT Armor Stand Damage", "Former separate TNT armor stand damage switch.", false, true,
                        Material.TNT, "minecraft:blocks/block/tnt_side");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #TNT_DAMAGE_ENTITY}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag TNT_DAMAGE_HANGING_ENTITY = new EnvFlag("tnt_damage_hanging_entity",
                        "TNT Hanging Entity Damage", "Former separate TNT hanging entity damage switch.", false, true,
                        Material.TNT, "minecraft:blocks/block/tnt_side");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #CREEPER_EXPLODE}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag CREEPER_DAMAGE_ARMOR_STAND = new EnvFlag("creeper_damage_armor_stand",
                        "Creeper Armor Stand Damage", "Former creeper armor stand damage switch.", false, true,
                        Material.CREEPER_HEAD, "minecraft:blocks/block/stone");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #CREEPER_EXPLODE}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag CREEPER_DAMAGE_HANGING_ENTITY = new EnvFlag("creeper_damage_hanging_entity",
                        "Creeper Hanging Entity Damage", "Former creeper hanging entity damage switch.", false, true,
                        Material.CREEPER_HEAD, "minecraft:blocks/block/stone");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #WITHER_BREAK_BLOCK}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag WITHER_SKULL_DAMAGE_ARMOR_STAND = new EnvFlag("wither_skull_damage_armor_stand",
                        "Wither Skull Armor Stand Damage", "Former wither skull armor stand damage switch.", false, true,
                        Material.WITHER_SKELETON_SKULL, "minecraft:blocks/block/stone");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #WITHER_BREAK_BLOCK}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag WITHER_SKULL_DAMAGE_HANGING_ENTITY = new EnvFlag("wither_skull_damage_hanging_entity",
                        "Wither Skull Hanging Entity Damage", "Former wither skull hanging entity damage switch.", false, true,
                        Material.WITHER_SKELETON_SKULL, "minecraft:blocks/block/stone");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #ENDER_CRYSTAL_DAMAGE_ENTITY}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag ENDER_CRYSTAL_DAMAGE_ARMOR_STAND = new EnvFlag("ender_crystal_damage_armor_stand",
                        "End Crystal Armor Stand Damage", "Former separate end crystal armor stand damage switch.", false, true,
                        Material.END_CRYSTAL, "minecraft:items/item/end_crystal");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #ENDER_CRYSTAL_DAMAGE_ENTITY}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag ENDER_CRYSTAL_DAMAGE_HANGING_ENTITY = new EnvFlag("ender_crystal_damage_hanging_entity",
                        "End Crystal Hanging Entity Damage", "Former separate end crystal hanging entity damage switch.", false, true,
                        Material.END_CRYSTAL, "minecraft:items/item/end_crystal");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #FIREBALL_DAMAGE_ENTITY}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag FIREBALL_DAMAGE_ARMOR_STAND = new EnvFlag("fireball_damage_armor_stand",
                        "Fireball Armor Stand Damage", "Former separate fireball armor stand damage switch.", false, true,
                        Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #FIREBALL_DAMAGE_ENTITY}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag FIREBALL_DAMAGE_HANGING_ENTITY = new EnvFlag("fireball_damage_hanging_entity",
                        "Fireball Hanging Entity Damage", "Former separate fireball hanging entity damage switch.", false, true,
                        Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /** Controls bed explosions and their block damage. */
        public static final EnvFlag BED_EXPLODE = new EnvFlag("bed_explode", "Bed Explosion Block Damage",
                        "Whether beds can explode and destroy blocks in this dominion.", false, true,
                        Material.RED_BED, "minecraft:blocks/block/red_bed_foot_east");
        /** Controls bed explosion damage to entities. */
        public static final EnvFlag BED_DAMAGE_ENTITY = new EnvFlag("bed_damage_entity", "Bed Explosion Entity Damage",
                        "Whether bed explosions can damage entities in this dominion.", false, true,
                        Material.RED_BED, "minecraft:blocks/block/red_bed_foot_east");
        /** Controls respawn-anchor explosions and their block damage. */
        public static final EnvFlag ANCHOR_EXPLODE = new EnvFlag("anchor_explode", "Respawn Anchor Explosion Block Damage",
                        "Whether respawn anchors can explode and destroy blocks in this dominion.", false, true,
                        Material.RESPAWN_ANCHOR, "minecraft:blocks/block/respawn_anchor_top");
        /** Controls respawn-anchor explosion damage to entities. */
        public static final EnvFlag ANCHOR_DAMAGE_ENTITY = new EnvFlag("anchor_damage_entity", "Respawn Anchor Explosion Entity Damage",
                        "Whether respawn-anchor explosions can damage entities in this dominion.", false, true,
                        Material.RESPAWN_ANCHOR, "minecraft:blocks/block/respawn_anchor_top");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #BED_EXPLODE}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag BLOCK_EXPLODE = new EnvFlag("block_explode", "Bed and Anchor Block Damage",
                        "Former combined permission for bed and respawn-anchor explosions destroying blocks.", false, true,
                        Material.RESPAWN_ANCHOR, "minecraft:blocks/block/respawn_anchor_top");
        /** Controls Ender Dragon block breaking. */
        public static final EnvFlag DRAGON_BREAK_BLOCK = new EnvFlag("dragon_break_block", "Ender Dragon Break Block",
                        "Whether ender dragon can break blocks.", false, true, Material.ENDER_DRAGON_SPAWN_EGG, "minecraft:items/item/ender_dragon_spawn_egg");

        // natural
        /** Blocks Nether portal travel and destination portal generation when the destination has no portal and its anchor is inside a dominion. */
        public static final EnvFlag NETHER_PORTAL_CREATE = new EnvFlag("nether_portal_create", "Block Nether Portal Travel",
                        "Whether to block Nether portal travel and destination portal generation when the destination has no portal and its anchor is inside a dominion. Existing destination portals are allowed.",
                        false, true, Material.OBSIDIAN, "minecraft:blocks/block/obsidian");
        /** Controls fire spreading. */
        public static final EnvFlag FIRE_SPREAD = new EnvFlag("fire_spread", "Fire Spread",
                        "Prevent fire spread in dominion.", false, true, Material.FLINT_AND_STEEL, "minecraft:items/item/flint_and_steel");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #BURN_BLOCK}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag BURN = new EnvFlag("burn", "Burn (Legacy)",
                        "Former combined permission for blocks burning and entities taking heat damage.", false, true,
                        Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /** Controls blocks burning. */
        public static final EnvFlag BURN_BLOCK = new EnvFlag("burn_block", "Burn Block", "Whether blocks can burn.",
                        false, true, Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #BURN_ENTITY_FIRE}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag BURN_ENTITY = new EnvFlag("burn_entity", "Burn Entity",
                        "Former combined permission for fire and lava damage to entities (not players).", true, true,
                        Material.CAMPFIRE, "minecraft:items/item/campfire");
        /** Controls non-player entities taking fire damage. */
        public static final EnvFlag BURN_ENTITY_FIRE = new EnvFlag("burn_entity_fire", "Burn Entity (Fire)",
                        "Whether entities other than players can burn or take fire damage.", true, true,
                        Material.CAMPFIRE, "minecraft:items/item/campfire");
        /** Controls non-player entities taking lava or hot-floor damage. */
        public static final EnvFlag BURN_ENTITY_LAVA = new EnvFlag("burn_entity_lava", "Burn Entity (Lava)",
                        "Whether entities other than players can take lava or hot-floor damage.", true, true,
                        Material.LAVA_BUCKET, "minecraft:items/item/lava_bucket");
        /** Controls external water flowing into the dominion. */
        public static final EnvFlag FLOW_IN_WATER = new EnvFlag("flow_in_water", "Water Flow In",
                        "Whether external water can flow into this dominion.", false, true, Material.WATER_BUCKET, "minecraft:items/item/water_bucket");
        /** Controls external lava flowing into the dominion. */
        public static final EnvFlag FLOW_IN_LAVA = new EnvFlag("flow_in_lava", "Lava Flow In",
                        "Whether external lava can flow into this dominion.", false, true, Material.LAVA_BUCKET, "minecraft:items/item/lava_bucket");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #FLOW_IN_WATER}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag FLOW_IN_PROTECTION = new EnvFlag("flow_in_protection", "Water and Lava Flow In",
                        "Former combined permission for external water and lava flow into this dominion.", false, true, Material.WATER_BUCKET, "minecraft:items/item/water_bucket");
        /** Controls gravity-affected blocks falling inside the dominion. */
        public static final EnvFlag GRAVITY_BLOCK = new EnvFlag("gravity_block", "Falling Block",
                        "Whether gravity block can fall in dominion (false will make them to item).", false, true,
                        Material.SAND, "minecraft:blocks/block/sand");
        /**
         * Controls whether vehicles may cross the dominion border.
         * <p>
         * Covers boats, chest boats, bamboo rafts, chest rafts and every minecart including
         * TNT minecarts. When disabled the whole vehicle bounding box is pushed back and the
         * vehicle keeps its passengers.
         */
        public static final EnvFlag VEHICLE_BOUNDARY = new EnvFlag("vehicle_boundary", "Vehicle Boundary",
                        "Whether boats, rafts and minecarts (including TNT minecarts) may cross the dominion border. When disabled the vehicle and its passengers stay outside.",
                        true, true, Material.OAK_BOAT, "minecraft:items/item/oak_boat");
        /**
         * Controls whether projectiles, potions, evoker fangs, warden sonic booms, guardian
         * lasers, primed TNT and falling blocks may cross or affect the dominion border.
         * <p>
         * When disabled, projectiles are stopped outside, explosive projectiles detonate
         * outside without affecting the dominion, and the three special attacks are blocked
         * inside. Entities that already started inside may still leave.
         */
        public static final EnvFlag ITEM_BOUNDARY = new EnvFlag("item_boundary", "Projectile Boundary",
                        "Whether projectiles, potions, evoker fangs, warden sonic booms, guardian lasers, primed TNT and falling blocks may cross or affect the dominion border. When disabled they stay outside and their effects do not reach the inside.",
                        true, true, Material.ARROW, "minecraft:items/item/arrow");
        /** Controls whether dropped item entities and experience orbs may cross the border. */
        public static final EnvFlag DROP_BOUNDARY = new EnvFlag("drop_boundary", "Dropped Item Boundary",
                        "Whether dropped item entities and experience orbs may cross the dominion border. When disabled they stay outside.",
                        true, true, Material.DIAMOND, "minecraft:items/item/diamond");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated potions are governed by {@link #ITEM_BOUNDARY}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag POTION_BOUNDARY = new EnvFlag("potion_boundary", "Potion Boundary",
                        "Former separate potion boundary switch; now covered by the projectile boundary.",
                        true, true, Material.SPLASH_POTION, "minecraft:items/item/splash_potion");
        /** Controls ice melting. */
        public static final EnvFlag ICE_MELT = new EnvFlag("ice_melt", "Ice Melt", "Whether to allow ice to melt.",
                        false, true, Material.ICE, "minecraft:blocks/block/ice");
        /** Controls natural ice formation. */
        public static final EnvFlag ICE_FORM_NATURAL = new EnvFlag("ice_form_natural", "Natural Ice Form",
                        "Whether ice can form through natural environmental changes.", false, true, Material.ICE, "minecraft:blocks/block/ice");
        /** Controls ice formation caused by Frost Walker. */
        public static final EnvFlag ICE_FORM_FROST_WALKER = new EnvFlag("ice_form_frost_walker", "Frost Walker Ice Form",
                        "Whether Frost Walker can create ice.", false, true, Material.PACKED_ICE, "minecraft:blocks/block/packed_ice");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #ICE_FORM_NATURAL}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag ICE_FORM = new EnvFlag("ice_form", "Ice Form",
                        "Former combined permission for natural ice formation and Frost Walker.", false, true, Material.PACKED_ICE, "minecraft:blocks/block/packed_ice");
        /** Controls snow accumulation. */
        public static final EnvFlag SNOW_ACCUMULATION = new EnvFlag("snow_accumulation", "Snow Accumulation",
                        "Whether to allow snow accumulation.", false, true, Material.SNOW, "minecraft:blocks/block/snow");
        /** Controls snow melting. */
        public static final EnvFlag SNOW_MELT = new EnvFlag("snow_melt", "Snow Melt", "Whether to allow snow to melt.",
                        false, true, Material.SNOW_BLOCK, "minecraft:blocks/block/stone");
        /**
         * Read-only compatibility alias; player and non-player trampling share one switch.
         *
         * @deprecated runtime reads use {@link #MOB_TRAMPLE}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag TRAMPLE = new EnvFlag("trample", "Trample Farmland",
                        "Former separate permission for players trampling farmland.", false, true, Material.FARMLAND, "minecraft:blocks/block/farmland");
        /** Controls players and non-player entities trampling farmland. */
        public static final EnvFlag MOB_TRAMPLE = new EnvFlag("mob_trample", "Trample Farmland",
                        "Whether players or other entities can trample farmland.", false, true, Material.FARMLAND, "minecraft:blocks/block/farmland");
        /** Controls leaf decay. */
        public static final EnvFlag DECAY = new EnvFlag("decay", "Leaf Decay", "Whether leaves can decay.", false, true,
                        Material.OAK_LEAVES, "minecraft:blocks/block/oak_leaves");

        // red stone stuff
        /** Controls an outside hopper pushing items into containers in the dominion. */
        public static final EnvFlag HOPPER_IN = new EnvFlag("hopper_in", "Hopper (In)",
                        "False to prevent outside hopper from pushing items into containers in dominion.", false, true,
                        Material.HOPPER, "minecraft:items/item/hopper");
        /** Controls items being taken out of containers in the dominion by hoppers. */
        public static final EnvFlag HOPPER_OUTSIDE = new EnvFlag("hopper_outside", "Hopper (Out)",
                        "False to prevent hoppers from taking items out of the dominion.", false, true,
                        Material.HOPPER, "minecraft:items/item/hopper");
        /** Controls pistons crossing the dominion boundary. */
        public static final EnvFlag PISTON_OUTSIDE = new EnvFlag("piston_outside", "Piston",
                        "False to prevent piston from pushing/pulling blocks across dominion.", false, true,
                        Material.PISTON, "minecraft:blocks/block/piston_side");
        /** Controls projectile-triggered pressure plates. */
        public static final EnvFlag TRIG_PRESSURE_PROJ = new EnvFlag("trig_pressure_proj",
                        "Pressure Plate (Projectile)", "When projectile (arrow/snowball) can trigger pressure plate.",
                        false, true, Material.BIRCH_PRESSURE_PLATE, "minecraft:blocks/block/birch_planks");
        /** Controls mob-triggered pressure plates. */
        public static final EnvFlag TRIG_PRESSURE_MOB = new EnvFlag("trig_pressure_mob", "Pressure Plate (Mob)",
                        "Whether mob (player not included) can trigger pressure plate.", false, true,
                        Material.HEAVY_WEIGHTED_PRESSURE_PLATE, "minecraft:blocks/block/iron_block");
        /** Controls dropped-item-triggered pressure plates. */
        public static final EnvFlag TRIG_PRESSURE_DROP = new EnvFlag("trig_pressure_drop", "Pressure Plate (Dropping)",
                        "Whether dropping items can trigger pressure plate.", false, true,
                        Material.LIGHT_WEIGHTED_PRESSURE_PLATE, "minecraft:blocks/block/gold_block");
        /** Controls projectiles pressing buttons. */
        public static final EnvFlag BUTTON_PROJECTILE = new EnvFlag("button_projectile", "Button (Projectile)",
                        "Whether projectiles can press buttons in this dominion.", false, true,
                        Material.STONE_BUTTON, "minecraft:blocks/block/stone");
        /** Controls listed projectiles and elytra impacts activating target blocks. */
        public static final EnvFlag TARGET_PROJECTILE = new EnvFlag("target_projectile", "Target Block (Projectiles)",
                        "Whether arrows, tridents, snowballs, eggs, ender pearls, experience bottles, splash/lingering potions, fire charges, firework rockets, llama spit, eyes of ender or elytra impacts can activate target blocks.",
                        false, true, Material.TARGET, "minecraft:blocks/block/target_side");
        /** Controls breeze-fired wind charges triggering buttons, doors and other mechanisms. */
        public static final EnvFlag BREEZE_WIND_CHARGE_INTERACT = new EnvFlag("breeze_wind_charge_interact",
                        "Breeze Wind Charge Interaction",
                        "Whether breeze wind charges can trigger buttons, doors, levers and pressure plates.",
                        true, true, windChargeMaterial(), "minecraft:items/item/wind_charge");
        /** Controls any wind charge triggering buttons, doors and other mechanisms. */
        public static final EnvFlag WIND_CHARGE_INTERACT = new EnvFlag("wind_charge_interact",
                        "Wind Charge Interaction",
                        "Whether wind charges can trigger buttons, doors, levers and pressure plates.",
                        true, true, windChargeMaterial(), "minecraft:items/item/wind_charge");

        // other
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #HANGING_ENTITY_MOB_DAMAGE}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag ITEM_FRAME_PROJ_DAMAGE = new EnvFlag("item_frame_proj_damage",
                        "Projectile Damage Item Frame", "Whether projectile (arrow/snowball) can break item frame.",
                        false, true, Material.ITEM_FRAME, "minecraft:items/item/item_frame");
        /** Controls non-player creatures and their projectiles damaging decorative entities and vehicles. */
        public static final EnvFlag ARMOR_STAND_MOB_DAMAGE = new EnvFlag("armor_stand_mob_damage",
                        "Mob Entity Damage",
                        "Whether non-player creatures and their projectiles can damage armor stands, hanging entities, displays and vehicles.",
                        false, true, Material.ARMOR_STAND, "minecraft:items/item/armor_stand");
        /**
         * Read-only compatibility alias; creature damage to decorative entities is one switch.
         *
         * @deprecated runtime reads use {@link #ARMOR_STAND_MOB_DAMAGE}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag HANGING_ENTITY_MOB_DAMAGE = new EnvFlag("hanging_entity_mob_damage",
                        "Mob Entity Damage", "Former separate permission for creatures damaging hanging entities.",
                        true, true, Material.ITEM_FRAME, "minecraft:items/item/item_frame");
        /** Controls mobs and their projectiles breaking cushions. */
        public static final EnvFlag CUSHION_MOB_DAMAGE = new EnvFlag("cushion_mob_damage",
                        "Cushion Mob Damage", "Whether mobs and their projectiles can break cushions.",
                        false, true, Material.WHITE_WOOL, "minecraft:blocks/block/white_wool");
        /** Controls environmental and unattributed cushion removal; known explosions use separate flags. */
        public static final EnvFlag CUSHION_ENVIRONMENT_BREAK = new EnvFlag("cushion_environment_break",
                        "Cushion Environment Break", "Whether fire, physics, pistons and non-player/non-mob projectiles can remove cushions. Known explosions use their own flags; lightning is not covered.",
                        false, true, Material.WHITE_WOOL, "minecraft:blocks/block/white_wool");
        /** Controls non-player creatures breaking crops (for example rabbits eating carrots). */
        public static final EnvFlag MOB_BREAK_CROPS = new EnvFlag("mob_break_crops", "Mob Break Crops",
                        "Whether non-player creatures can break crops in this dominion.",
                        false, true, Material.WHEAT, "minecraft:items/item/wheat");
        /** Controls copper golems taking items from containers. */
        public static final EnvFlag COPPER_GOLEM_CHEST = new EnvFlag("copper_golem_chest", "Copper Golem Open Chest",
                        "Whether copper golems can interact with containers in this dominion.",
                        false, true, Material.CHEST, "minecraft:blocks/entity/chest/normal");
        /** Controls breezes launching wind charge projectiles. */
        public static final EnvFlag BREEZE_SHOOT_WIND_CHARGE = new EnvFlag("breeze_shoot_wind_charge",
                        "Breeze Shoot Wind Charge",
                        "Whether breezes can launch wind charges in this dominion.",
                        false, true, windChargeMaterial(), "minecraft:items/item/wind_charge");
        /** Controls silverfish infesting or transforming blocks. */
        public static final EnvFlag SILVERFISH_INFEST_BLOCK = new EnvFlag("silverfish_infest_block",
                        "Silverfish Infest Block",
                        "Whether silverfish can infest or transform blocks in this dominion.",
                        false, true, Material.INFESTED_STONE, "minecraft:blocks/block/stone");
        /** Controls ravagers destroying blocks and crops. */
        public static final EnvFlag RAVAGER_BREAK_BLOCK = new EnvFlag("ravager_break_block", "Ravager Break Block",
                        "Whether ravagers can destroy blocks and crops in this dominion.",
                        false, true, Material.RAVAGER_SPAWN_EGG, "minecraft:items/item/ravager_spawn_egg");
        /** Controls non-player creatures launching projectiles. */
        public static final EnvFlag MOB_PROJECTILE = new EnvFlag("mob_projectile", "Mob Projectile",
                        "Whether non-player creatures can launch projectiles in this dominion.",
                        false, true, Material.ARROW, "minecraft:items/item/arrow");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated evoker fangs are governed by {@link #ITEM_BOUNDARY}
         */
        @Deprecated
        public static final EnvFlag EVOKER_FANGS_DAMAGE = new EnvFlag("evoker_fangs_damage",
                        "Evoker Fangs Damage",
                        "Former separate evoker fangs switch; now covered by the projectile boundary.",
                        false, true, Material.EVOKER_SPAWN_EGG, "minecraft:items/item/evoker_spawn_egg");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated the warden sonic boom is governed by {@link #ITEM_BOUNDARY}
         */
        @Deprecated
        public static final EnvFlag WARDEN_SONIC_BOOM_DAMAGE = new EnvFlag("warden_sonic_boom_damage",
                        "Warden Sonic Boom Damage",
                        "Former separate warden sonic boom switch; now covered by the projectile boundary.",
                        false, true, Material.WARDEN_SPAWN_EGG, "minecraft:items/item/warden_spawn_egg");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated guardian lasers are governed by {@link #ITEM_BOUNDARY}
         */
        @Deprecated
        public static final EnvFlag GUARDIAN_LASER_DAMAGE = new EnvFlag("guardian_laser_damage",
                        "Guardian Laser Damage",
                        "Former separate guardian laser switch; now covered by the projectile boundary.",
                        false, true, Material.GUARDIAN_SPAWN_EGG, "minecraft:items/item/guardian_spawn_egg");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #TNT_DAMAGE_ARMOR_STAND}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag ARMOR_STAND_EXPLOSION_DAMAGE = new EnvFlag("armor_stand_explosion_damage",
                        "Armor Stand Explosion Damage (Legacy)", "Former source-agnostic permission for explosions damaging armor stands.",
                        false, true, Material.ARMOR_STAND, "minecraft:items/item/armor_stand");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #TNT_DAMAGE_HANGING_ENTITY}; configure that flag instead
         */
        @Deprecated
        public static final EnvFlag HANGING_ENTITY_EXPLOSION_DAMAGE = new EnvFlag("hanging_entity_explosion_damage",
                        "Hanging Entity Explosion Damage (Legacy)", "Former source-agnostic permission for explosions damaging hanging entities.",
                        false, true, Material.ITEM_FRAME, "minecraft:items/item/item_frame");
        /** Controls whether mobs drop items when killed. */
        public static final EnvFlag MOB_DROP_ITEM = new EnvFlag("mob_drop_item", "Mob Drop Item",
                        "Whether mob drop item when killed.", true, true, Material.DIAMOND, "minecraft:items/item/diamond");
        /** Controls whether a dominion border is shown to entering players. */
        public static final EnvFlag SHOW_BORDER = new EnvFlag("show_border", "Show Border",
                        "Show dominion border to player when walking in.", true, true, Material.BRICK_WALL, "minecraft:blocks/block/bricks");

        // ================================== PRI(Privilege)

        // administration
        /** Allows managing ordinary members and groups. */
        public static final PriFlag ADMIN = new PriFlag("admin", "Administrator",
                        "Member with this flag can manage normal members and groups.", false, true,Material.NETHER_STAR, "minecraft:items/item/nether_star");
        /** Allows resizing a dominion. */
        public static final PriFlag RESIZE = new PriFlag("resize", "Resize Dominion",
                        "Member with this flag can resize dominion.", false, true, Material.OAK_SIGN, "minecraft:items/item/oak_sign");
        /** Allows renaming a dominion. */
        public static final PriFlag RENAME = new PriFlag("rename_dominion", "Rename Dominion",
                        "Member with this flag can rename dominion.", false, true, Material.NAME_TAG, "minecraft:items/item/name_tag");

        // movement and teleportation
        /** Controls player movement inside a dominion. */
        public static final PriFlag MOVE = new PriFlag("move", "Player Move", "Whether player can move in dominion.",
                        true, true, Material.LEATHER_BOOTS, "minecraft:items/item/leather_boots");
        /** Controls teleportation to the dominion. */
        public static final PriFlag TELEPORT = new PriFlag("teleport", "Teleportation",
                        "False means can't teleport to this dominion.", false, true, Material.ENDER_EYE, "minecraft:items/item/ender_eye");
        /** Controls creative-style flight; it does not control elytra flight. */
        public static final PriFlag FLY = new PriFlag("fly", "Fly", "NOT elytra fly, it's like creative mode fly.",
                        false, true, Material.ELYTRA, "minecraft:items/item/elytra");
        /** Controls riding vehicles and rideable entities. */
        public static final PriFlag RIDING = new PriFlag("riding", "Riding",
                        "Whether can ride vehicle (boat, minecart, horse etc.).", false, true, Material.SADDLE, "minecraft:items/item/saddle");
        /** Controls throwing ender pearls. */
        public static final PriFlag ENDER_PEARL = new PriFlag("ender_pearl", "End Pearl",
                        "Whether can throw ender pearl.", false, true, Material.ENDER_PEARL, "minecraft:items/item/ender_pearl");
        /** Controls triggering raids. */
        public static final PriFlag RAID = new PriFlag("raid", "Raid", "Whether can trigger raid.", false, true,
                        Material.IRON_AXE, "minecraft:items/item/iron_axe");

        // building and placing
        /** Controls ordinary block placement. */
        public static final PriFlag PLACE = new PriFlag("place", "Place Block",
                        "Whether normal blocks can be placed (not flower-pot contents).", false, true,
                        Material.GRASS_BLOCK, "minecraft:blocks/block/grass_block_side");
        /** Controls placing contents into flower pots. */
        public static final PriFlag PLACE_FLOWER_POT_CONTENT = new PriFlag("place_flower_pot_content", "Place Flower Pot Content",
                        "Whether flowers and other contents can be placed into flower pots.", false, true,
                        Material.FLOWER_POT, "minecraft:blocks/block/flower_pot");
        /** Controls placing water and lava. */
        public static final PriFlag PLACE_LIQUID = new PriFlag("place_liquid", "Place Liquid",
                        "Whether water and lava can be placed.", false, true, Material.WATER_BUCKET, "minecraft:items/item/water_bucket");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #PLACE_ARMOR_STAND}; configure that flag instead
         */
        @Deprecated
        public static final PriFlag PLACE_ENTITY = new PriFlag("place_entity", "Place Decorative Entity",
                        "Whether armor stands and item frames can be placed.", false, true, Material.ARMOR_STAND, "minecraft:items/item/armor_stand");
        /** Controls placing armor stands. */
        public static final PriFlag PLACE_ARMOR_STAND = new PriFlag("place_armor_stand", "Place Armor Stand",
                        "Whether armor stands can be placed.", false, true, Material.ARMOR_STAND, "minecraft:items/item/armor_stand");
        /** Controls placing hanging entities. */
        public static final PriFlag PLACE_HANGING_ENTITY = new PriFlag("place_hanging_entity", "Place Hanging Entity",
                        "Whether hanging entities can be placed.", false, true, Material.ITEM_FRAME, "minecraft:items/item/item_frame");
        /** Controls player placement of cushions. */
        public static final PriFlag CUSHION_PLACE = new PriFlag("cushion_place", "Cushion Place",
                        "Whether players can place cushions.", false, true,
                        Material.WHITE_WOOL, "minecraft:blocks/block/white_wool");
        /** Controls direct and player-projectile cushion removal. */
        public static final PriFlag CUSHION_BREAK = new PriFlag("cushion_break", "Cushion Break",
                        "Whether players can break cushions directly or with their projectiles.", false, true,
                        Material.WHITE_WOOL, "minecraft:blocks/block/white_wool");
        /** Controls ordinary block breaking. */
        public static final PriFlag BREAK_BLOCK = new PriFlag("break", "Break Block",
                        "Whether normal blocks can be removed (not flower-pot contents).", false, true,
                        Material.IRON_PICKAXE, "minecraft:items/item/iron_pickaxe");
        /** Controls removing contents from flower pots. */
        public static final PriFlag BREAK_FLOWER_POT_CONTENT = new PriFlag("break_flower_pot_content", "Break Flower Pot Content",
                        "Whether flowers and other contents can be removed from flower pots.", false, true,
                        Material.FLOWER_POT, "minecraft:blocks/block/flower_pot");
        /** Controls collecting water and lava. */
        public static final PriFlag BREAK_LIQUID = new PriFlag("break_liquid", "Collect Liquid",
                        "Whether water and lava can be collected.", false, true, Material.BUCKET, "minecraft:items/item/bucket");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #ARMOR_STAND_DIRECT_BREAK}; configure that flag instead
         */
        @Deprecated
        public static final PriFlag BREAK_ENTITY = new PriFlag("break_entity", "Break Decorative Entity",
                        "Whether armor stands and item frames can be broken.", false, true, Material.IRON_AXE, "minecraft:items/item/iron_axe");
        /** Controls directly breaking armor stands. */
        public static final PriFlag ARMOR_STAND_DIRECT_BREAK = new PriFlag("armor_stand_direct_break",
                        "Directly Break Armor Stand", "Whether players can directly break armor stands.", false, true,
                        Material.ARMOR_STAND, "minecraft:items/item/armor_stand");
        /** Controls player-fired projectiles breaking armor stands. */
        public static final PriFlag ARMOR_STAND_PROJECTILE_BREAK = new PriFlag("armor_stand_projectile_break",
                        "Projectile Break Armor Stand", "Whether player-fired projectiles can break armor stands.", false, true,
                        Material.BOW, "minecraft:items/item/bow");
        /** Controls directly breaking hanging entities. */
        public static final PriFlag HANGING_ENTITY_DIRECT_BREAK = new PriFlag("hanging_entity_direct_break",
                        "Directly Break Hanging Entity", "Whether players can directly break hanging entities.", false, true,
                        Material.ITEM_FRAME, "minecraft:items/item/item_frame");
        /** Controls player-fired projectiles breaking hanging entities. */
        public static final PriFlag HANGING_ENTITY_PROJECTILE_BREAK = new PriFlag("hanging_entity_projectile_break",
                        "Projectile Break Hanging Entity", "Whether player-fired projectiles can break hanging entities.", false, true,
                        Material.BOW, "minecraft:items/item/bow");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #ARMOR_STAND_DIRECT_BREAK}; configure that flag instead
         */
        @Deprecated
        public static final PriFlag ARMOR_STAND_PLAYER_DAMAGE = new PriFlag("armor_stand_player_damage",
                        "Armor Stand Player Damage (Legacy)", "Former combined permission for direct and projectile damage to armor stands.", false, true,
                        Material.ARMOR_STAND, "minecraft:items/item/armor_stand");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #HANGING_ENTITY_DIRECT_BREAK}; configure that flag instead
         */
        @Deprecated
        public static final PriFlag HANGING_ENTITY_PLAYER_DAMAGE = new PriFlag("hanging_entity_player_damage",
                        "Hanging Entity Player Damage (Legacy)", "Former combined permission for direct and projectile damage to hanging entities.", false, true,
                        Material.ITEM_FRAME, "minecraft:items/item/item_frame");
        /** Controls igniting fire. */
        public static final PriFlag IGNITE = new PriFlag("ignite", "Ignite", "Whether can ignite fire.", false, true,
                        Material.FLINT_AND_STEEL, "minecraft:items/item/flint_and_steel");

        // item management
        /** Controls picking up dropped items. */
        public static final PriFlag PICK_UP = new PriFlag("pick_up", "Pick Up Item",
                        "Whether player can pick up items in dominion.", true, true, Material.DIAMOND_PICKAXE, "minecraft:items/item/diamond_pickaxe");
        /** Controls dropping items. */
        public static final PriFlag DROP_ITEM = new PriFlag("drop_item", "Drop Item",
                        "Whether player can drop item in dominion.", true, true, Material.IRON_INGOT, "minecraft:items/item/iron_ingot");

        // doors and access
        /** Controls interaction with ordinary doors. */
        public static final PriFlag DOOR = new PriFlag("door", "Door",
                        "Whether can interact with normal doors.", false, true,
                        Material.OAK_DOOR, "minecraft:items/item/oak_door");
        /** Controls interaction with trapdoors. */
        public static final PriFlag TRAPDOOR = new PriFlag("trapdoor", "Trapdoor",
                        "Whether can interact with trapdoors.", false, true,
                        Material.OAK_TRAPDOOR, "minecraft:items/item/oak_trapdoor");
        /** Controls interaction with fence gates. */
        public static final PriFlag FENCE_GATE = new PriFlag("fence_gate", "Fence Gate",
                        "Whether can interact with fence gates.", false, true,
                        Material.OAK_FENCE_GATE, "minecraft:items/item/oak_fence_gate");
        /** Controls clicking buttons. */
        public static final PriFlag BUTTON = new PriFlag("button", "Button", "Whether can click button.", false, true,
                        Material.STONE_BUTTON, "minecraft:blocks/block/stone");
        /** Controls switching levers. */
        public static final PriFlag LEVER = new PriFlag("lever", "Lever", "Whether can switch lever.", false, true,
                        Material.LEVER, "minecraft:blocks/block/lever");
        /** Controls player-triggered pressure plates. */
        public static final PriFlag PRESSURE = new PriFlag("pressure", "Pressure Plate (Player)",
                        "Whether player can trigger pressure plate.", false, true, Material.STONE_PRESSURE_PLATE, "minecraft:blocks/block/stone");

        // red stone
        /** Controls interaction with redstone dust. */
        public static final PriFlag RED_STONE_POWDER = new PriFlag("red_stone_powder", "Red Stone Powder",
                        "Whether can interact with red stone powder.", false, true, Material.REDSTONE, "minecraft:items/item/redstone");
        /** Controls interaction with repeaters. */
        public static final PriFlag REPEATER = new PriFlag("repeater", "Repeater",
                        "Whether can change (interact with) repeater.", false, true, Material.REPEATER, "minecraft:items/item/repeater");
        /** Controls interaction with comparators. */
        public static final PriFlag COMPARER = new PriFlag("comparer", "Comparer",
                        "Whether can interact with comparer.", false, true, Material.COMPARATOR, "minecraft:items/item/comparator");
        /** Controls interaction with note blocks. */
        public static final PriFlag NOTE_BLOCK = new PriFlag("note_block", "Note Block",
                        "Whether can interact with note block.", false, true, Material.NOTE_BLOCK, "minecraft:blocks/block/note_block");

        // containers and storage
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #CHEST}; configure that flag instead
         */
        @Deprecated
        public static final PriFlag CONTAINER = new PriFlag("container", "Storage Container",
                        "Whether chest-like storage containers can be opened.", false, true, Material.CHEST, "minecraft:chests/entity/chest/normal");
        /** Controls opening chests. */
        public static final PriFlag CHEST = new PriFlag("chest", "Chest",
                        "Whether chests can be opened.", false, true, Material.CHEST, "minecraft:chests/entity/chest/normal");
        /** Controls opening barrels. */
        public static final PriFlag BARREL = new PriFlag("barrel", "Barrel",
                        "Whether barrels can be opened.", false, true, Material.BARREL, "minecraft:blocks/block/barrel_side");
        /** Controls opening shulker boxes. */
        public static final PriFlag SHULKER_BOX = new PriFlag("shulker_box", "Shulker Box",
                        "Whether shulker boxes can be opened.", false, true, Material.SHULKER_BOX, "minecraft:blocks/block/shulker_box");
        /** Controls changing equipment on armor stands. */
        public static final PriFlag ARMOR_STAND_INTERACTIVE = new PriFlag("armor_stand_interactive",
                        "Armor Stand Interaction", "Whether equipment on armor stands can be changed.", false, true,
                        Material.ARMOR_STAND, "minecraft:items/item/armor_stand");
        /** Controls inserting and removing items in item frames. */
        public static final PriFlag ITEM_FRAME_CONTENT = new PriFlag("item_frame_content", "Item Frame Content",
                        "Whether items can be inserted into or removed from item frames.", false, true,
                        Material.ITEM_FRAME, "minecraft:items/item/item_frame");
        /** Controls opening hoppers. */
        public static final PriFlag HOPPER = new PriFlag("hopper", "Hopper",
                        "Whether hoppers can be opened.", false, true,
                        Material.HOPPER, "minecraft:items/item/hopper");
        /** Controls opening droppers. */
        public static final PriFlag DROPPER = new PriFlag("dropper", "Dropper",
                        "Whether droppers can be opened.", false, true, Material.DROPPER, "minecraft:blocks/block/dropper_front");
        /** Controls opening dispensers. */
        public static final PriFlag DISPENSER = new PriFlag("dispenser", "Dispenser",
                        "Whether dispensers can be opened.", false, true, Material.DISPENSER, "minecraft:blocks/block/dispenser_front");
        /** Controls opening furnaces. */
        public static final PriFlag FURNACE = new PriFlag("furnace", "Furnace",
                        "Whether furnaces can be opened.", false, true, Material.FURNACE, "minecraft:blocks/block/furnace_front");
        /** Controls opening blast furnaces. */
        public static final PriFlag BLAST_FURNACE = new PriFlag("blast_furnace", "Blast Furnace",
                        "Whether blast furnaces can be opened.", false, true, Material.BLAST_FURNACE, "minecraft:blocks/block/blast_furnace_front");
        /** Controls opening smokers. */
        public static final PriFlag SMOKER = new PriFlag("smoker", "Smoker",
                        "Whether smokers can be opened.", false, true, Material.SMOKER, "minecraft:blocks/block/smoker_front");
        /** Controls opening flower pots. */
        public static final PriFlag FLOWER_POT = new PriFlag("flower_pot", "Flower Pot",
                        "Whether flower pots can be opened.", false, true, Material.FLOWER_POT, "minecraft:blocks/block/flower_pot");
        /** Controls opening copper chests. */
        public static final PriFlag COPPER_CHEST = new PriFlag("copper_chest", "Copper Chest",
                        "Whether copper chests can be opened.", false, true, Material.CHEST, "minecraft:chests/entity/chest/normal");
        /** Controls opening shelves. */
        public static final PriFlag SHELF = new PriFlag("shelf", "Shelf",
                        "Whether shelves can be opened.", false, true, Material.BOOKSHELF, "minecraft:blocks/block/chiseled_bookshelf_side");

        // crafting and utilities
        /** Controls using crafting tables. */
        public static final PriFlag CRAFT = new PriFlag("craft", "Crafting Table", "Whether can use crafting table.",
                        false, true, Material.CRAFTING_TABLE, "minecraft:blocks/block/crafting_table_side");
        /** Controls interacting with crafters. */
        public static final PriFlag CRAFTER = new PriFlag("crafter", "Crafter",
                        "Whether can interact with crafter (1.21).", false, true, Material.CRAFTING_TABLE, "minecraft:blocks/block/crafting_table_side");
        /** Controls using anvils. */
        public static final PriFlag ANVIL = new PriFlag("anvil", "Anvil", "Whether can use anvil.", false, true,
                        Material.ANVIL, "minecraft:blocks/block/anvil");
        /** Controls using enchanting tables. */
        public static final PriFlag ENCHANT = new PriFlag("enchant", "Enchant Table", "Whether can use enchant table.",
                        false, true, Material.ENCHANTING_TABLE, "minecraft:blocks/block/enchanting_table_side");
        /** Controls using brewing stands. */
        public static final PriFlag BREW = new PriFlag("brew", "Brewing Stand", "Whether can use brewing stand.", false,
                        true, Material.BREWING_STAND, "minecraft:items/item/brewing_stand");
        /** Controls interacting with beacons. */
        public static final PriFlag BEACON = new PriFlag("beacon", "Beacon", "Whether can interact with beacon.", false,
                        true, Material.BEACON, "minecraft:blocks/block/beacon");
        /** Controls interacting with jukeboxes. */
        public static final PriFlag JUKEBOX = new PriFlag("jukebox", "Jukebox", "Whether can interact with jukebox.",
                        false, true, Material.JUKEBOX, "minecraft:blocks/block/jukebox_side");
        /** Controls interacting with lecterns. */
        public static final PriFlag LECTERN = new PriFlag("lectern", "Lectern", "Whether can interact with lectern.",
                        false, true, Material.LECTERN, "minecraft:blocks/block/lectern_front");
        /** Controls interacting with chiseled bookshelves. */
        public static final PriFlag BOOKSHELF = new PriFlag("bookshelf", "Chiseled Bookshelf",
                        "Whether can interact with chiseled bookshelf.", false, true, Material.CHISELED_BOOKSHELF, "minecraft:blocks/block/chiseled_bookshelf_side");

        // special items and interactions
        /** Controls interacting with dragon eggs. */
        public static final PriFlag DRAGON_EGG = new PriFlag("dragon_egg", "Dragon Egg",
                        "Whether can interact with dragon egg.", false, true, Material.DRAGON_EGG, "minecraft:blocks/block/dragon_egg");
        /** Controls rotating items in item frames. */
        public static final PriFlag ITEM_FRAME_INTERACTIVE = new PriFlag("item_frame_interactive",
                        "Item Frame Interactive", "Whether can interact with item frame (rotate item).", false, true,
                        Material.ITEM_FRAME, "minecraft:items/item/item_frame");
        /** Controls editing signs. */
        public static final PriFlag EDIT_SIGN = new PriFlag("edit_sign", "Edit Sign", "Whether can edit sign.", false,
                        true, Material.OAK_SIGN, "minecraft:items/item/oak_sign");

        // rest and respawn
        /** Controls sleeping in beds and setting a spawn point. */
        public static final PriFlag BED = new PriFlag("bed", "Bed", "Weather can sleep in bed (set spawn point).",
                        false, true, Material.RED_BED, "minecraft:blocks/block/red_bed_foot_east");
        /** Controls setting and using respawn anchors. */
        public static final PriFlag ANCHOR = new PriFlag("anchor", "Respawn Anchor",
                        "Weather can set/use respawn anchor.", false, true, Material.RESPAWN_ANCHOR, "minecraft:blocks/block/respawn_anchor_top");

        // vehicles
        /** Controls spawning vehicles. */
        public static final PriFlag VEHICLE_SPAWN = new PriFlag("vehicle_spawn", "Vehicle Spawn",
                        "Whether can spawn vehicle (boat, minecart).", false, true, Material.MINECART, "minecraft:items/item/minecart");
        /** Controls destroying vehicles. */
        public static final PriFlag VEHICLE_DESTROY = new PriFlag("vehicle_destroy", "Vehicle Destroy",
                        "Whether can destroy vehicle (boat, minecart).", false, true, Material.IRON_AXE, "minecraft:items/item/iron_axe");

        // farming and animals
        /** Controls harvesting crops. */
        public static final PriFlag HARVEST = new PriFlag("harvest", "Harvest", "Whether player can harvest crops.",
                        false, true, Material.WHEAT, "minecraft:items/item/wheat");
        /** Controls planting crops. */
        public static final PriFlag SOWING = new PriFlag("sowing", "Sowing", "Whether crops can be planted.", false,
                        true, Material.WHEAT_SEEDS, "minecraft:items/item/wheat_seeds");
        /** Controls using bone meal and other fertilizer. */
        public static final PriFlag FERTILIZER = new PriFlag("fertilizer", "Fertilizer",
                        "Whether bone meal and other fertilizer can be used.", false, true, Material.BONE_MEAL, "minecraft:items/item/bone_meal");
        /** Controls planting saplings and similar tree plants. */
        public static final PriFlag PLANT_TREE = new PriFlag("plant_tree", "Plant Tree",
                        "Whether saplings and similar tree plants can be planted.", false, true, Material.OAK_SAPLING, "minecraft:blocks/block/oak_sapling");
        /** Controls feeding animals. */
        public static final PriFlag FEED = new PriFlag("feed", "Feed Animal", "Whether can feed animals.", false, true,
                        Material.WHEAT, "minecraft:items/item/wheat");
        /** Controls shearing sheep. */
        public static final PriFlag SHEAR = new PriFlag("shear", "Shear", "Whether can cut wool from sheep.", false,
                        true, Material.SHEARS, "minecraft:items/item/shears");
        /** Controls leashing entities. */
        public static final PriFlag LEASH = new PriFlag("leash", "Leash",
                        "Whether to allow leashing animals/mobs/entities.", false, true, Material.LEAD, "minecraft:items/item/lead");
        /** Controls dyeing animals and their accessories. */
        public static final PriFlag DYE = new PriFlag("dye", "Dye", "What can dye (sheep, dog collar, cat collar).",
                        false, true, Material.LIGHT_BLUE_DYE, "minecraft:items/item/light_blue_dye");
        /** Controls collecting honey from hives. */
        public static final PriFlag HONEY = new PriFlag("honey", "Honey",
                        "Whether can interact with hive (to get honey).", false, true, Material.HONEY_BOTTLE, "minecraft:items/item/honey_bottle");

        // food and consumption
        /** Controls eating cake. */
        public static final PriFlag CAKE = new PriFlag("cake", "Cake", "Whether can eat cake.", false, true,
                        Material.CAKE, "minecraft:items/item/cake");

        // trading and interaction
        /** Controls trading with villagers. */
        public static final PriFlag TRADE = new PriFlag("trade", "Villager Trade", "Whether can trade with villager.",
                        false, true, Material.EMERALD, "minecraft:items/item/emerald");

        // projectiles and throwing
        /** Controls charging bows and crossbows. */
        public static final PriFlag PROJECTILE_CHARGE = new PriFlag("projectile_charge", "Charge Bow or Crossbow",
                        "Whether players can charge bows and crossbows.", false, true, Material.BOW, "minecraft:items/item/bow");
        /** Controls launching arrows. */
        public static final PriFlag ARROW_LAUNCH = new PriFlag("arrow_launch", "Launch Arrow",
                        "Whether players can launch arrows.", false, true, Material.ARROW, "minecraft:items/item/arrow");
        /** Controls impacts caused by player-fired arrows. */
        public static final PriFlag ARROW_HIT = new PriFlag("arrow_hit", "Arrow Impact",
                        "Whether player-fired arrows can impact blocks or entities.", false, true, Material.ARROW, "minecraft:items/item/arrow");
        /** Controls damage caused by player-fired arrows. */
        public static final PriFlag ARROW_DAMAGE = new PriFlag("arrow_damage", "Arrow Damage",
                        "Whether player-fired arrows can damage entities.", false, true, Material.ARROW, "minecraft:items/item/arrow");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #ARROW_LAUNCH}; configure that flag instead
         */
        @Deprecated
        public static final PriFlag SHOOT = new PriFlag("shoot", "Shoot Arrows",
                        "Former combined permission for charging bows/crossbows and launching or using arrows.", false, true, Material.BOW, "minecraft:items/item/bow");
        /** Controls launching tridents. */
        public static final PriFlag TRIDENT_LAUNCH = new PriFlag("trident_launch", "Launch Trident",
                        "Whether players can launch tridents.", false, true, Material.TRIDENT, "minecraft:items/item/trident");
        /** Controls impacts caused by player-fired tridents. */
        public static final PriFlag TRIDENT_HIT = new PriFlag("trident_hit", "Trident Impact",
                        "Whether player-fired tridents can impact blocks or entities.", false, true, Material.TRIDENT, "minecraft:items/item/trident");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #TRIDENT_LAUNCH}; configure that flag instead
         */
        @Deprecated
        public static final PriFlag TRIDENT = new PriFlag("trident", "Throw Trident", "Whether tridents can be thrown.",
                        false, true, Material.TRIDENT, "minecraft:items/item/trident");
        /** Controls launching fireballs. */
        public static final PriFlag FIREBALL_LAUNCH = new PriFlag("fireball_launch", "Launch Fireball",
                        "Whether players can launch fireballs.", false, true, Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /** Controls impacts caused by player-fired fireballs. */
        public static final PriFlag FIREBALL_HIT = new PriFlag("fireball_hit", "Fireball Impact",
                        "Whether player-fired fireballs can impact blocks or entities.", false, true, Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #FIREBALL_LAUNCH}; configure that flag instead
         */
        @Deprecated
        public static final PriFlag FIREBALL = new PriFlag("fireball", "Launch Fireball",
                        "Former combined permission for launching and impacting with fireballs.", false, true, Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /** Controls launching wind charges. */
        public static final PriFlag WIND_CHARGE_LAUNCH = new PriFlag("wind_charge_launch", "Launch Wind Charge",
                        "Whether players can launch wind charges.", false, true, windChargeMaterial(), "minecraft:items/item/wind_charge");
        /** Controls impacts caused by player-fired wind charges. */
        public static final PriFlag WIND_CHARGE_HIT = new PriFlag("wind_charge_hit", "Wind Charge Impact",
                        "Whether player-fired wind charges can impact blocks or entities.", false, true, windChargeMaterial(), "minecraft:items/item/wind_charge");
        /** Controls explosions caused by player-fired wind charges. */
        public static final PriFlag WIND_CHARGE_EXPLODE = new PriFlag("wind_charge_explode", "Wind Charge Explosion",
                        "Whether player-fired wind charges can explode.", false, true, windChargeMaterial(), "minecraft:items/item/wind_charge");
        /**
         * Read-only compatibility alias retained for historical migrations.
         *
         * @deprecated runtime reads use {@link #WIND_CHARGE_LAUNCH}; configure that flag instead
         */
        @Deprecated
        public static final PriFlag WIND_CHARGE = new PriFlag("wind_charge", "Use Wind Charge",
                        "Former combined permission for launching, impacting and exploding wind charges.", false, true, Material.FIRE_CHARGE, "minecraft:items/item/fire_charge");
        /** Controls throwing eggs. */
        public static final PriFlag EGG = new PriFlag("egg", "Throw Egg", "Whether can throw egg.", false, true,
                        Material.EGG, "minecraft:items/item/egg");
        /** Controls using fishing rods. */
        public static final PriFlag HOOK = new PriFlag("hook", "Hook", "Whether can use fishing rod.", false, true,
                        Material.FISHING_ROD, "minecraft:items/item/fishing_rod");
        /**
         * Controls using potions: drinking a potion and throwing splash or lingering potions.
         * <p>
         * The boundary protection switch ({@link #ITEM_BOUNDARY}) is separate and covers
         * crossing potions and their effects, never drinking.
         */
        public static final PriFlag POTION = new PriFlag("potion", "Use Potion",
                        "Whether players can drink potions or throw splash and lingering potions.", true, true,
                        Material.POTION, "minecraft:items/item/potion");

        // combat
        /** Controls player-versus-player damage. */
        public static final PriFlag PVP = new PriFlag("pvp", "PVP", "Damage between players.", false, true,
                        Material.DIAMOND_SWORD, "minecraft:items/item/diamond_sword");
        /** Controls damaging monsters. */
        public static final PriFlag MONSTER_KILLING = new PriFlag("monster_killing", "Monster Killing",
                        "Whether can do harm to monsters.", false, true, Material.IRON_SWORD, "minecraft:items/item/iron_sword");
        /** Controls damaging animals. */
        public static final PriFlag ANIMAL_KILLING = new PriFlag("animal_killing", "Animal Killing",
                        "Whether can do harm to animals.", false, true, Material.COOKED_BEEF, "minecraft:items/item/cooked_beef");
        /** Controls damaging villagers. */
        public static final PriFlag VILLAGER_KILLING = new PriFlag("villager_killing", "Villager Killing",
                        "Whether can do harm to villager.", false, true, Material.WOODEN_SWORD, "minecraft:items/item/wooden_sword");

        private static final Map<Flag, Flag> legacy_aliases = createLegacyAliases();
        private static final Map<String, Flag> registered_flags = new LinkedHashMap<>();
        private static final AtomicLong revision = new AtomicLong();

        private static Map<Flag, Flag> createLegacyAliases() {
                Map<Flag, Flag> aliases = new LinkedHashMap<>();
                aliases.put(BURN, BURN_BLOCK);
                aliases.put(BURN_ENTITY, BURN_ENTITY_FIRE);
                aliases.put(ENDER_MAN, ENDER_MAN_PICKUP_BLOCK);
                aliases.put(ENDER_MAN_PLACE_BLOCK, ENDER_MAN_PICKUP_BLOCK);
                aliases.put(TRAMPLE, MOB_TRAMPLE);
                aliases.put(BLOCK_EXPLODE, BED_EXPLODE);
                aliases.put(FLOW_IN_PROTECTION, FLOW_IN_WATER);
                aliases.put(ICE_FORM, ICE_FORM_NATURAL);
                aliases.put(ARMOR_STAND_EXPLOSION_DAMAGE, TNT_DAMAGE_ENTITY);
                aliases.put(HANGING_ENTITY_EXPLOSION_DAMAGE, TNT_DAMAGE_ENTITY);
                aliases.put(ARMOR_STAND_PLAYER_DAMAGE, ARMOR_STAND_DIRECT_BREAK);
                aliases.put(HANGING_ENTITY_PLAYER_DAMAGE, HANGING_ENTITY_DIRECT_BREAK);
                aliases.put(SHOOT, ARROW_LAUNCH);
                aliases.put(TRIDENT, TRIDENT_LAUNCH);
                aliases.put(FIREBALL, FIREBALL_LAUNCH);
                aliases.put(WIND_CHARGE, WIND_CHARGE_LAUNCH);
                aliases.put(CONTAINER, CHEST);
                aliases.put(PLACE_ENTITY, PLACE_ARMOR_STAND);
                aliases.put(BREAK_ENTITY, ARMOR_STAND_DIRECT_BREAK);
                aliases.put(ITEM_FRAME_PROJ_DAMAGE, ARMOR_STAND_MOB_DAMAGE);
                aliases.put(HANGING_ENTITY_MOB_DAMAGE, ARMOR_STAND_MOB_DAMAGE);
                // Creeper and wither explosions now share one switch per source.
                aliases.put(CREEPER_DAMAGE_ENTITY, CREEPER_EXPLODE);
                aliases.put(CREEPER_DAMAGE_ARMOR_STAND, CREEPER_EXPLODE);
                aliases.put(CREEPER_DAMAGE_HANGING_ENTITY, CREEPER_EXPLODE);
                // Explosion damage to entity, hanging entity and armor stand now share one switch.
                aliases.put(TNT_DAMAGE_ARMOR_STAND, TNT_DAMAGE_ENTITY);
                aliases.put(TNT_DAMAGE_HANGING_ENTITY, TNT_DAMAGE_ENTITY);
                aliases.put(ENDER_CRYSTAL_DAMAGE_ARMOR_STAND, ENDER_CRYSTAL_DAMAGE_ENTITY);
                aliases.put(ENDER_CRYSTAL_DAMAGE_HANGING_ENTITY, ENDER_CRYSTAL_DAMAGE_ENTITY);
                aliases.put(FIREBALL_DAMAGE_ARMOR_STAND, FIREBALL_DAMAGE_ENTITY);
                aliases.put(FIREBALL_DAMAGE_HANGING_ENTITY, FIREBALL_DAMAGE_ENTITY);
                aliases.put(WITHER_EXPLODE, WITHER_BREAK_BLOCK);
                aliases.put(WITHER_SKULL_EXPLODE, WITHER_BREAK_BLOCK);
                aliases.put(WITHER_SKULL_DAMAGE_ENTITY, WITHER_BREAK_BLOCK);
                aliases.put(WITHER_SKULL_DAMAGE_ARMOR_STAND, WITHER_BREAK_BLOCK);
                aliases.put(WITHER_SKULL_DAMAGE_HANGING_ENTITY, WITHER_BREAK_BLOCK);
                // Potions and the three special attacks are now part of the projectile boundary.
                aliases.put(POTION_BOUNDARY, ITEM_BOUNDARY);
                aliases.put(EVOKER_FANGS_DAMAGE, ITEM_BOUNDARY);
                aliases.put(WARDEN_SONIC_BOOM_DAMAGE, ITEM_BOUNDARY);
                aliases.put(GUARDIAN_LASER_DAMAGE, ITEM_BOUNDARY);
                aliases.forEach((legacy, target) -> {
                        if (aliases.containsKey(target)
                                        || (legacy instanceof EnvFlag) != (target instanceof EnvFlag)
                                        || (legacy instanceof PriFlag) != (target instanceof PriFlag)) {
                                throw new IllegalStateException("Invalid legacy flag replacement: " + legacy.getFlagName());
                        }
                        legacy.bindReadAlias(target);
                });
                return Collections.unmodifiableMap(aliases);
        }

        static {
                for (java.lang.reflect.Field field : Flags.class.getDeclaredFields()) {
                        try {
                                Object obj = field.get(null);
                                if (obj instanceof Flag flag) {
                                        if (registered_flags.putIfAbsent(flag.getFlagName(), flag) != null) {
                                                throw new IllegalStateException("Duplicate built-in flag: " + flag.getFlagName());
                                        }
                                }
                        } catch (IllegalAccessException ignored) {
                        }
                }
        }

        /**
         * Returns all flags, including read-only legacy aliases.
         *
         * @return an immutable snapshot in registration order
         */
        public static List<Flag> getAllFlags() {
                return flagSnapshot(Flag.class, false, false);
        }

        /**
         * Returns all environment flags, including read-only legacy aliases.
         *
         * @return an immutable snapshot in registration order
         */
        public static List<EnvFlag> getAllEnvFlags() {
                return flagSnapshot(EnvFlag.class, false, false);
        }

        /**
         * Returns all privilege flags, including read-only legacy aliases.
         *
         * @return an immutable snapshot in registration order
         */
        public static List<PriFlag> getAllPriFlags() {
                return flagSnapshot(PriFlag.class, false, false);
        }

        /** Returns configurable flags, excluding read-only legacy aliases. */
        @ApiStatus.Internal
        public static List<Flag> getActiveFlags() {
                return flagSnapshot(Flag.class, true, false);
        }

        /** Returns configurable environment flags, excluding read-only legacy aliases. */
        @ApiStatus.Internal
        public static List<EnvFlag> getActiveEnvFlags() {
                return flagSnapshot(EnvFlag.class, true, false);
        }

        /** Returns configurable privilege flags, excluding read-only legacy aliases. */
        @ApiStatus.Internal
        public static List<PriFlag> getActivePriFlags() {
                return flagSnapshot(PriFlag.class, true, false);
        }

        /** Returns whether the flag is a read-only compatibility alias. */
        public static boolean isLegacyFlag(Flag flag) {
                return legacy_aliases.containsKey(flag);
        }

        /**
         * Returns the explicit legacy-to-current mappings used for runtime reads.
         * These mappings are independent of historical migration sources.
         *
         * @return an unmodifiable map of read-only aliases to their current flags
         */
        public static Map<Flag, Flag> getLegacyAliases() {
                return legacy_aliases;
        }

        /** Returns the current flag whose value a legacy API read should use. */
        public static Flag resolveReadFlag(Flag flag) {
                return legacy_aliases.getOrDefault(flag, flag);
        }

        /** Resolves an environment flag without changing its flag type. */
        public static EnvFlag resolveReadFlag(EnvFlag flag) {
                return (EnvFlag) resolveReadFlag((Flag) flag);
        }

        /** Resolves a privilege flag without changing its flag type. */
        public static PriFlag resolveReadFlag(PriFlag flag) {
                return (PriFlag) resolveReadFlag((Flag) flag);
        }

        private static <T extends Flag> List<T> flagSnapshot(Class<T> type,
                                                             boolean activeOnly,
                                                             boolean enabledOnly) {
                List<Flag> snapshot;
                synchronized (Flags.class) {
                        snapshot = List.copyOf(registered_flags.values());
                }
                // Custom getters can consult other registries; never call them under our lock.
                return snapshot.stream()
                                .filter(type::isInstance)
                                .filter(flag -> !activeOnly || !isLegacyFlag(flag))
                                .filter(flag -> !enabledOnly || flag.getEnable())
                                .map(type::cast)
                                .toList();
        }

        /**
         * Returns all enabled environment flags.
         *
         * @return an immutable snapshot of enabled environment flags in registration order
         */
        public static List<EnvFlag> getAllEnvFlagsEnable() {
                return flagSnapshot(EnvFlag.class, false, true);
        }

        /**
         * Returns all enabled privilege flags.
         *
         * @return an immutable snapshot of enabled privilege flags in registration order
         */
        public static List<PriFlag> getAllPriFlagsEnable() {
                return flagSnapshot(PriFlag.class, false, true);
        }

        /**
         * Returns all enabled environment and privilege flags.
         *
         * @return an immutable snapshot of enabled flags in registration order
         */
        public static List<Flag> getAllFlagsEnable() {
                return flagSnapshot(Flag.class, false, true);
        }

        /** Returns enabled configurable flags, excluding legacy aliases. */
        @ApiStatus.Internal
        public static List<Flag> getActiveFlagsEnable() {
                return flagSnapshot(Flag.class, true, true);
        }

        /** Returns enabled configurable environment flags, excluding legacy aliases. */
        @ApiStatus.Internal
        public static List<EnvFlag> getActiveEnvFlagsEnable() {
                return flagSnapshot(EnvFlag.class, true, true);
        }

        /** Returns enabled configurable privilege flags, excluding legacy aliases. */
        @ApiStatus.Internal
        public static List<PriFlag> getActivePriFlagsEnable() {
                return flagSnapshot(PriFlag.class, true, true);
        }

        private static synchronized <T extends Flag> T findFlag(String name, Class<T> type, boolean activeOnly) {
                Flag flag = registered_flags.get(name);
                return type.isInstance(flag) && (!activeOnly || !isLegacyFlag(flag)) ? type.cast(flag) : null;
        }

        /**
         * Finds a flag by its stable name, including read-only legacy aliases.
         *
         * @param name the name of the flag
         * @return the flag with the given name, or null if not found
         */
        public static Flag getFlag(String name) {
                return findFlag(name, Flag.class, false);
        }

        /**
         * Finds an environment flag by its stable name, including legacy aliases.
         *
         * @param name the name of the environment flag
         * @return the environment flag with the given name, or null if not found
         */
        public static EnvFlag getEnvFlag(String name) {
                return findFlag(name, EnvFlag.class, false);
        }

        /**
         * Finds a privilege flag by its stable name, including legacy aliases.
         *
         * @param name the name of the privilege flag
         * @return the privilege flag with the given name, or {@code null} if not found
         */
        public static PriFlag getPreFlag(String name) {
                return findFlag(name, PriFlag.class, false);
        }

        /** Finds a configurable flag by name, excluding legacy aliases. */
        @ApiStatus.Internal
        public static Flag getActiveFlag(String name) {
                return findFlag(name, Flag.class, true);
        }

        /** Finds a configurable environment flag by name, excluding legacy aliases. */
        @ApiStatus.Internal
        public static EnvFlag getActiveEnvFlag(String name) {
                return findFlag(name, EnvFlag.class, true);
        }

        /** Finds a configurable privilege flag by name, excluding legacy aliases. */
        @ApiStatus.Internal
        public static PriFlag getActivePriFlag(String name) {
                return findFlag(name, PriFlag.class, true);
        }

        private static String registrationName(Flag flag, Class<? extends Flag> type) {
                if (!type.isInstance(flag) || isLegacyFlag(flag)) return null;
                String name = flag.getFlagName();
                return name == null || name.isBlank() ? null : name;
        }

        private static boolean registerFlag(JavaPlugin plugin, Flag proposed, Class<? extends Flag> type) {
                String proposedName = registrationName(proposed, type);
                if (proposedName == null) return false;
                synchronized (Flags.class) {
                        if (registered_flags.containsKey(proposedName)) return false;
                }
                FlagRegisterEvent event = new FlagRegisterEvent(plugin, proposed);
                if (!event.call()) return false;
                Flag accepted = event.getFlag();
                String acceptedName = registrationName(accepted, type);
                if (acceptedName == null) return false;
                synchronized (Flags.class) {
                        if (registered_flags.putIfAbsent(acceptedName, accepted) != null) return false;
                        revision.incrementAndGet();
                        return true;
                }
        }

        /**
         * Registers a custom environment flag.
         * <p>
         * Call {@link #applyChanges()} after registration so the new flag and its
         * configured groups are applied asynchronously.
         *
         * @param plugin the plugin registering the flag
         * @param flag   the environment flag to register
         * @return {@code true} if the event's final flag was registered; {@code false}
         *         if cancelled, the flag type or name is invalid, or the name is
         *         already registered (including reserved legacy aliases)
         */
        public static boolean registerEnvFlag(JavaPlugin plugin, EnvFlag flag) {
                return registerFlag(plugin, flag, EnvFlag.class);
        }

        /**
         * Registers a custom privilege flag.
         * <p>
         * Call {@link #applyChanges()} after registration so the new flag and its
         * configured groups are applied asynchronously.
         *
         * @param plugin the plugin registering the flag
         * @param flag   the privilege flag to register
         * @return {@code true} if the event's final flag was registered; {@code false}
         *         if cancelled, the flag type or name is invalid, or the name is
         *         already registered (including reserved legacy aliases)
         */
        public static boolean registerPriFlag(JavaPlugin plugin, PriFlag flag) {
                return registerFlag(plugin, flag, PriFlag.class);
        }

        /**
         * Queues pending custom flag and flag-group changes for application.
         * Use the returned future to observe completion of the asynchronous pass.
         * Calls made in the same server tick may be coalesced.
         *
         * @return a future completed after the pending changes have been applied
         */
        public static CompletableFuture<Void> applyChanges() {
                return DominionAPI.getInstance().applyFlagChanges();
        }

        /**
         * Queues registered flag and flag-group changes for application without
         * exposing the completion future.
         *
         * @deprecated use {@link #applyChanges()} and observe the returned future
         * @throws Exception retained for source compatibility; current implementations
         *                   report asynchronous failures through the returned future of
         *                   {@link #applyChanges()}
         */
        @Deprecated
        public static void applyNewCustomFlags() throws Exception {
                applyChanges();
        }

        /**
         * Gets the revision of the active custom-flag registry.
         *
         * @return the current flag revision
         */
        public static long getRevision() {
                return revision.get();
        }

        /**
         * Returns the legacy flag whose value should seed a newly split flag.
         *
         * @param flag the active flag being migrated
         * @return the legacy source flag, or {@code null} when no source exists
         */
        @ApiStatus.Internal
        public static Flag getLegacySource(Flag flag) {
                if (flag == ANIMAL_BREED)
                        return ANIMAL_SPAWN;
                if (flag == VILLAGER_BREED || flag == VILLAGER_SPAWN_EGG)
                        return VILLAGER_SPAWN;
                if (flag == MONSTER_SPAWN_EGG || flag == DRAGON_SPAWN)
                        return MONSTER_SPAWN;
                if (flag == ENDER_MAN_PICKUP_BLOCK || flag == ENDER_MAN_PLACE_BLOCK
                                || flag == ENDER_MAN_SPAWN || flag == ENDER_MAN_TELEPORT)
                        return ENDER_MAN;
                if (flag == WITHER_EXPLODE || flag == WITHER_BREAK_BLOCK)
                        return WITHER_SPAWN;
                if (flag == BED_EXPLODE || flag == ANCHOR_EXPLODE)
                        return BLOCK_EXPLODE;
                if (flag == ENDER_CRYSTAL_EXPLODE || flag == ENDER_CRYSTAL_DAMAGE_ENTITY
                                || flag == FIREBALL_EXPLODE || flag == FIREBALL_DAMAGE_ENTITY)
                        return CREEPER_EXPLODE;
                if (flag == TNT_DAMAGE_ENTITY)
                        return TNT_EXPLODE;
                if (flag == TNT_DAMAGE_ARMOR_STAND || flag == ENDER_CRYSTAL_DAMAGE_ARMOR_STAND
                                || flag == FIREBALL_DAMAGE_ARMOR_STAND)
                        return ARMOR_STAND_EXPLOSION_DAMAGE;
                if (flag == TNT_DAMAGE_HANGING_ENTITY || flag == ENDER_CRYSTAL_DAMAGE_HANGING_ENTITY
                                || flag == FIREBALL_DAMAGE_HANGING_ENTITY)
                        return HANGING_ENTITY_EXPLOSION_DAMAGE;
                if (flag == BURN_BLOCK)
                        return BURN;
                if (flag == BURN_ENTITY_FIRE || flag == BURN_ENTITY_LAVA)
                        return BURN_ENTITY;
                if (flag == FLOW_IN_WATER || flag == FLOW_IN_LAVA)
                        return FLOW_IN_PROTECTION;
                if (flag == ICE_FORM_NATURAL || flag == ICE_FORM_FROST_WALKER)
                        return ICE_FORM;
                if (flag == MOB_TRAMPLE)
                        return TRAMPLE;
                if (flag == PLACE_LIQUID || flag == PLACE_FLOWER_POT_CONTENT || flag == PLACE_ENTITY)
                        return PLACE;
                if (flag == PLACE_ARMOR_STAND || flag == PLACE_HANGING_ENTITY)
                        return PLACE_ENTITY;
                if (flag == BREAK_LIQUID || flag == BREAK_FLOWER_POT_CONTENT || flag == BREAK_ENTITY)
                        return BREAK_BLOCK;
                if (flag == ARMOR_STAND_DIRECT_BREAK || flag == ARMOR_STAND_PROJECTILE_BREAK)
                        return ARMOR_STAND_PLAYER_DAMAGE;
                if (flag == HANGING_ENTITY_DIRECT_BREAK || flag == HANGING_ENTITY_PROJECTILE_BREAK)
                        return HANGING_ENTITY_PLAYER_DAMAGE;
                if (flag == TRAPDOOR || flag == FENCE_GATE)
                        return DOOR;
                if (flag == HANGING_ENTITY_MOB_DAMAGE)
                        return ITEM_FRAME_PROJ_DAMAGE;
                if (flag == ARMOR_STAND_INTERACTIVE || flag == ITEM_FRAME_CONTENT)
                        return CONTAINER;
                if (flag == CHEST || flag == BARREL || flag == SHULKER_BOX
                                || flag == COPPER_CHEST || flag == SHELF)
                        return CONTAINER;
                if (flag == DROPPER || flag == DISPENSER || flag == FURNACE
                                || flag == BLAST_FURNACE || flag == SMOKER || flag == FLOWER_POT)
                        return HOPPER;
                if (flag == FERTILIZER || flag == PLANT_TREE)
                        return SOWING;
                if (flag == PROJECTILE_CHARGE || flag == ARROW_LAUNCH || flag == ARROW_HIT || flag == ARROW_DAMAGE
                                || flag == TRIDENT_LAUNCH || flag == TRIDENT_HIT
                                || flag == FIREBALL_LAUNCH || flag == FIREBALL_HIT
                                || flag == WIND_CHARGE_LAUNCH || flag == WIND_CHARGE_HIT || flag == WIND_CHARGE_EXPLODE)
                        return SHOOT;
                return null;
        }

        /**
         * Returns all legacy flags whose values should seed a newly split flag.
         * Most split flags have one source. The historical {@code burn} flag
         * is included as a fallback for installations that never had the
         * intermediate {@code burn_entity} column.
         *
         * @param flag the active flag being migrated
         * @return the legacy source flags, in fallback order
         */
        @ApiStatus.Internal
        public static List<Flag> getLegacySources(Flag flag) {
                if (flag == BURN_ENTITY_FIRE || flag == BURN_ENTITY_LAVA) {
                        return List.of(BURN_ENTITY, BURN);
                }
                Flag source = getLegacySource(flag);
                return source == null ? List.of() : List.of(source);
        }

        /**
         * Checks whether migration should preserve a spawn-egg flag's existing
         * allowed value instead of applying the normal legacy default.
         *
         * @param flag the flag being migrated
         * @return {@code true} for the monster spawn-egg flag
         */
        @ApiStatus.Internal
        public static boolean preserveAllowedSpawnEggValue(Flag flag) {
                return flag == MONSTER_SPAWN_EGG;
        }
}
