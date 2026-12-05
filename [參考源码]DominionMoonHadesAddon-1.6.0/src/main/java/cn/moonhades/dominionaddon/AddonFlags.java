package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

final class AddonFlags {

    static final String ENTITY_BOUNDARY_GROUP_ID = "entity-boundary";
    static final String ENTITY_BOUNDARY_GROUP_DISPLAY_NAME = "外界实体边界";
    static final String ENTITY_BOUNDARY_GROUP_DESCRIPTION =
            "控制来自领地外的实体及其后续效果能否越过边界；开启允许进入，关闭挡在外面，进入后的具体行为仍读取 Dominion 原生权限。";

    static final EnvFlag OUTSIDE_VEHICLE_ENTRY = new EnvFlag(
            "outside_vehicle_entry",
            "外界载具进入",
            "开启时允许外界船、竹筏和矿车进入；关闭时挡在领地边界外。进入后的乘坐、破坏和爆炸等行为仍读取 Dominion 原生权限。",
            false,
            true,
            Material.MINECART,
            "minecraft:items/item/minecart"
    );

    static final EnvFlag OUTSIDE_DROPPED_ENTITY_ENTRY = new EnvFlag(
            "outside_dropped_entity_entry",
            "外界掉落实体进入",
            "开启时允许外界掉落物和经验球进入；关闭时挡在领地边界外。进入后的拾取和触发等行为仍读取 Dominion 原生权限。",
            false,
            true,
            Material.DIAMOND,
            "minecraft:items/item/diamond"
    );

    static final EnvFlag OUTSIDE_PROJECTILE_ENTRY = new EnvFlag(
            "outside_projectile_entry",
            "外界投射物进入",
            "开启时允许外界投射物及其后续效果进入；关闭时挡在领地边界外，并阻止爆炸、药水、击退和点火等效果跨界。进入后的命中、伤害和爆炸等行为仍读取 Dominion 原生权限。",
            false,
            true,
            Material.BOW,
            "minecraft:items/item/bow"
    );

    static final EnvFlag OUTSIDE_EFFECT_ENTITY_ENTRY = new EnvFlag(
            "outside_effect_entity_entry",
            "外界效果实体进入",
            "开启时允许外界独立生成的效果云、唤魔者尖牙和闪电影响领地；关闭时阻止其效果跨越边界。进入后的伤害、点火和状态效果等行为仍读取 Dominion 原生权限。",
            false,
            true,
            Material.LINGERING_POTION,
            "minecraft:items/item/lingering_potion"
    );

    static final EnvFlag OUTSIDE_SPECIAL_ENTITY_ENTRY = new EnvFlag(
            "outside_special_entity_entry",
            "外界特殊实体进入",
            "开启时允许外界盔甲架、末地水晶、展示与悬挂实体等进入；关闭时挡在领地边界外。进入后的放置、破坏、交互和爆炸等行为仍读取 Dominion 原生权限。",
            false,
            true,
            Material.ARMOR_STAND,
            "minecraft:items/item/armor_stand"
    );

    static final EnvFlag NON_PLAYER_FROST_WALKER_ICE = new EnvFlag(
            "non_player_frost_walker_ice",
            "非玩家冰霜行者结冰",
            "作用对象：生物、盔甲架等非玩家实体。是否允许其通过冰霜行者生成冰。",
            false,
            true,
            Material.PACKED_ICE,
            "minecraft:blocks/block/packed_ice"
    );

    static final EnvFlag WIND_CHARGE_AFFECT_REDSTONE = new EnvFlag(
            "wind_charge_affect_redstone",
            "风弹影响红石",
            "是否允许风弹切换领地内可被风弹触发的门、活板门、栅栏门、按钮、拉杆和钟等红石机关。此项不控制风弹发射、命中、爆炸或击退。",
            false,
            true,
            Material.WIND_CHARGE,
            "minecraft:items/item/wind_charge"
    );

    static final EnvFlag WITHER_SPAWN_DAMAGE_ENTITY = new EnvFlag(
            "wither_spawn_damage_entity",
            "凋灵生成爆炸伤害实体",
            "是否允许凋灵生成时的爆炸伤害领地内的任意实体。",
            false,
            true,
            Material.NETHER_STAR,
            "minecraft:items/item/nether_star"
    );

    static final EnvFlag TNT_DAMAGE_ENTITY = new EnvFlag(
            "addon_tnt_damage_entity",
            "TNT 爆炸伤害实体",
            "是否允许 TNT 爆炸伤害领地内的任意实体。",
            false,
            true,
            Material.TNT,
            "minecraft:blocks/block/tnt_side"
    );

    static final EnvFlag CREEPER_DAMAGE_ENTITY = new EnvFlag(
            "addon_creeper_damage_entity",
            "苦力怕爆炸伤害实体",
            "是否允许苦力怕爆炸伤害领地内的任意实体。",
            false,
            true,
            Material.CREEPER_HEAD,
            "minecraft:blocks/block/stone"
    );

    static final EnvFlag WITHER_SKULL_DAMAGE_ENTITY = new EnvFlag(
            "addon_wither_skull_damage_entity",
            "凋灵之首爆炸伤害实体",
            "是否允许凋灵之首爆炸伤害领地内的任意实体。",
            false,
            true,
            Material.WITHER_SKELETON_SKULL,
            "minecraft:blocks/block/stone"
    );

    static final EnvFlag ENDER_CRYSTAL_DAMAGE_ENTITY = new EnvFlag(
            "addon_ender_crystal_damage_entity",
            "末地水晶爆炸伤害实体",
            "是否允许末地水晶爆炸伤害领地内的任意实体。",
            false,
            true,
            Material.END_CRYSTAL,
            "minecraft:items/item/end_crystal"
    );

    static final EnvFlag FIREBALL_DAMAGE_ENTITY = new EnvFlag(
            "addon_fireball_damage_entity",
            "火球爆炸伤害实体",
            "是否允许火球爆炸伤害领地内的任意实体。",
            false,
            true,
            Material.FIRE_CHARGE,
            "minecraft:items/item/fire_charge"
    );

    static final EnvFlag BED_DAMAGE_ENTITY = new EnvFlag(
            "bed_damage_entity",
            "床爆炸伤害实体",
            "是否允许床爆炸伤害领地内的任意实体。",
            false,
            true,
            Material.RED_BED,
            "minecraft:blocks/block/red_bed_foot_east"
    );

    static final EnvFlag ANCHOR_DAMAGE_ENTITY = new EnvFlag(
            "anchor_damage_entity",
            "重生锚爆炸伤害实体",
            "是否允许重生锚爆炸伤害领地内的任意实体。",
            false,
            true,
            Material.RESPAWN_ANCHOR,
            "minecraft:blocks/block/respawn_anchor_top"
    );

    static final PriFlag PLAYER_FROST_WALKER_ICE = new PriFlag(
            "player_frost_walker_ice",
            "冰霜行者结冰",
            "作用对象：玩家。是否允许该玩家通过冰霜行者生成冰。",
            false,
            true,
            Material.LEATHER_BOOTS,
            "minecraft:items/item/leather_boots"
    );

    static final PriFlag PLAYER_TRAMPLE_FARMLAND = new PriFlag(
            "player_trample_farmland",
            "耕地破坏",
            "作用对象：玩家。是否允许该玩家通过踩踏破坏耕地。",
            false,
            true,
            Material.FARMLAND,
            "minecraft:blocks/block/farmland"
    );

    static final PriFlag PLAYER_SPLASH_POTION_LAUNCH = new PriFlag(
            "player_splash_potion_launch",
            "投掷喷溅药水",
            "是否允许该玩家在领地内投掷喷溅药水（含喷溅水瓶）。只控制投掷，不控制饮用；跨界及后续效果仍遵循对应权限。",
            false, true, Material.SPLASH_POTION, "minecraft:items/item/splash_potion"
    );

    static final PriFlag PLAYER_LINGERING_POTION_LAUNCH = new PriFlag(
            "player_lingering_potion_launch",
            "投掷滞留药水",
            "是否允许该玩家在领地内投掷滞留药水。只控制投掷，不控制饮用；跨界及后续效果仍遵循对应权限。",
            false, true, Material.LINGERING_POTION, "minecraft:items/item/lingering_potion"
    );

    static List<PriFlag> playerPotionFlags() {
        return List.of(PLAYER_SPLASH_POTION_LAUNCH, PLAYER_LINGERING_POTION_LAUNCH);
    }

    private AddonFlags() {
    }

    static void register(JavaPlugin plugin) {
        for (EnvFlag flag : customEntityBoundaryFlags()) {
            registerEnvironmentFlag(plugin, flag);
        }
        for (EnvFlag flag : CreatureBehaviorFlags.customFlags()) {
            registerEnvironmentFlag(plugin, flag);
        }
        registerEnvironmentFlag(plugin, NON_PLAYER_FROST_WALKER_ICE);
        registerEnvironmentFlag(plugin, WIND_CHARGE_AFFECT_REDSTONE);
        registerEnvironmentFlag(plugin, TNT_DAMAGE_ENTITY);
        registerEnvironmentFlag(plugin, CREEPER_DAMAGE_ENTITY);
        registerEnvironmentFlag(plugin, WITHER_SPAWN_DAMAGE_ENTITY);
        registerEnvironmentFlag(plugin, WITHER_SKULL_DAMAGE_ENTITY);
        registerEnvironmentFlag(plugin, ENDER_CRYSTAL_DAMAGE_ENTITY);
        registerEnvironmentFlag(plugin, FIREBALL_DAMAGE_ENTITY);
        registerEnvironmentFlag(plugin, BED_DAMAGE_ENTITY);
        registerEnvironmentFlag(plugin, ANCHOR_DAMAGE_ENTITY);
        registerPrivilegeFlag(plugin, PLAYER_FROST_WALKER_ICE);
        registerPrivilegeFlag(plugin, PLAYER_TRAMPLE_FARMLAND);
        for (PriFlag flag : playerPotionFlags()) {
            registerPrivilegeFlag(plugin, flag);
        }
    }

    static void disableSupersededOriginalFlags() {
        NON_PLAYER_FROST_WALKER_ICE.setEnable(true);
        PLAYER_FROST_WALKER_ICE.setEnable(true);
        PLAYER_TRAMPLE_FARMLAND.setEnable(true);
        WIND_CHARGE_AFFECT_REDSTONE.setEnable(true);
        for (PriFlag flag : playerPotionFlags()) {
            flag.setEnable(true);
        }
        for (EnvFlag flag : entityBoundaryFlags()) {
            flag.setEnable(true);
        }
        for (EnvFlag flag : restoredIceAndSnowFlags()) {
            flag.setEnable(true);
        }
        for (EnvFlag flag : CreatureBehaviorFlags.orderedFlags()) {
            flag.setEnable(true);
        }
        Flags.DECAY.setEnable(true);
        Flags.ARMOR_STAND_MOB_DAMAGE.setEnable(true);
        Flags.HANGING_ENTITY_MOB_DAMAGE.setEnable(true);
        for (EnvFlag flag : explosionBlockFlags()) {
            flag.setEnable(true);
        }
        for (EnvFlag flag : explosionEntityFlags()) {
            flag.setEnable(true);
        }

        Flags.ICE_FORM_FROST_WALKER.setEnable(false);
        Flags.TRAMPLE.setEnable(false);
        for (EnvFlag flag : supersededCreatureBehaviorFlags()) {
            flag.setEnable(false);
        }
        for (EnvFlag flag : supersededExplosionEntityFlags()) {
            flag.setEnable(false);
        }
    }

    static List<EnvFlag> iceAndSnowFlags() {
        return List.of(
                Flags.ICE_MELT,
                Flags.ICE_FORM_NATURAL,
                NON_PLAYER_FROST_WALKER_ICE,
                Flags.SNOW_ACCUMULATION,
                Flags.SNOW_MELT
        );
    }

    static List<EnvFlag> restoredIceAndSnowFlags() {
        return List.of(
                Flags.ICE_MELT,
                Flags.ICE_FORM_NATURAL,
                Flags.SNOW_ACCUMULATION,
                Flags.SNOW_MELT
        );
    }

    static List<EnvFlag> mechanismFlags() {
        return List.of(
                Flags.HOPPER_OUTSIDE,
                Flags.PISTON_OUTSIDE,
                Flags.TRIG_PRESSURE_PROJ,
                Flags.TRIG_PRESSURE_MOB,
                Flags.TRIG_PRESSURE_DROP,
                WIND_CHARGE_AFFECT_REDSTONE
        );
    }

    static List<EnvFlag> customEntityBoundaryFlags() {
        return List.of(
                OUTSIDE_VEHICLE_ENTRY,
                OUTSIDE_DROPPED_ENTITY_ENTRY,
                OUTSIDE_PROJECTILE_ENTRY,
                OUTSIDE_EFFECT_ENTITY_ENTRY,
                OUTSIDE_SPECIAL_ENTITY_ENTRY
        );
    }

    static List<EnvFlag> entityBoundaryFlags() {
        return List.of(
                Flags.GRAVITY_BLOCK,
                OUTSIDE_VEHICLE_ENTRY,
                OUTSIDE_DROPPED_ENTITY_ENTRY,
                OUTSIDE_PROJECTILE_ENTRY,
                OUTSIDE_EFFECT_ENTITY_ENTRY,
                OUTSIDE_SPECIAL_ENTITY_ENTRY
        );
    }

    static List<EnvFlag> supersededExplosionEntityFlags() {
        return List.of(
                Flags.TNT_DAMAGE_ENTITY,
                Flags.CREEPER_DAMAGE_ENTITY,
                Flags.WITHER_SKULL_DAMAGE_ENTITY,
                Flags.ENDER_CRYSTAL_DAMAGE_ENTITY,
                Flags.FIREBALL_DAMAGE_ENTITY,
                Flags.TNT_DAMAGE_ARMOR_STAND,
                Flags.TNT_DAMAGE_HANGING_ENTITY,
                Flags.CREEPER_DAMAGE_ARMOR_STAND,
                Flags.CREEPER_DAMAGE_HANGING_ENTITY,
                Flags.WITHER_SKULL_DAMAGE_ARMOR_STAND,
                Flags.WITHER_SKULL_DAMAGE_HANGING_ENTITY,
                Flags.ENDER_CRYSTAL_DAMAGE_ARMOR_STAND,
                Flags.ENDER_CRYSTAL_DAMAGE_HANGING_ENTITY,
                Flags.FIREBALL_DAMAGE_ARMOR_STAND,
                Flags.FIREBALL_DAMAGE_HANGING_ENTITY
        );
    }

    static List<EnvFlag> supersededCreatureBehaviorFlags() {
        return List.of(
                Flags.ANIMAL_MOVE,
                Flags.MONSTER_MOVE,
                Flags.MONSTER_DAMAGE,
                Flags.ENDER_MAN_PICKUP_BLOCK,
                Flags.ENDER_MAN_PLACE_BLOCK
        );
    }

    static List<EnvFlag> explosionEntityFlags() {
        return List.of(
                TNT_DAMAGE_ENTITY,
                CREEPER_DAMAGE_ENTITY,
                WITHER_SPAWN_DAMAGE_ENTITY,
                WITHER_SKULL_DAMAGE_ENTITY,
                ENDER_CRYSTAL_DAMAGE_ENTITY,
                FIREBALL_DAMAGE_ENTITY,
                BED_DAMAGE_ENTITY,
                ANCHOR_DAMAGE_ENTITY
        );
    }

    static List<EnvFlag> explosionBlockFlags() {
        return List.of(
                Flags.TNT_EXPLODE,
                Flags.CREEPER_EXPLODE,
                Flags.WITHER_EXPLODE,
                Flags.WITHER_SKULL_EXPLODE,
                Flags.ENDER_CRYSTAL_EXPLODE,
                Flags.FIREBALL_EXPLODE,
                Flags.BED_EXPLODE,
                Flags.ANCHOR_EXPLODE
        );
    }

    private static void registerEnvironmentFlag(JavaPlugin plugin, EnvFlag flag) {
        requireUnusedName(flag);
        if (!Flags.registerEnvFlag(plugin, flag)) {
            throw new IllegalStateException("Dominion 拒绝注册环境权限：" + flag.getFlagName());
        }
    }

    private static void registerPrivilegeFlag(JavaPlugin plugin, PriFlag flag) {
        requireUnusedName(flag);
        if (!Flags.registerPriFlag(plugin, flag)) {
            throw new IllegalStateException("Dominion 拒绝注册玩家权限：" + flag.getFlagName());
        }
    }

    private static void requireUnusedName(Flag flag) {
        if (Flags.getFlag(flag.getFlagName()) != null) {
            throw new IllegalStateException("Dominion 权限名称已存在：" + flag.getFlagName());
        }
    }
}
