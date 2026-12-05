package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Defines the addon's creature-behavior permissions and their UI order. */
final class CreatureBehaviorFlags {

    static final EnvFlag MOB_DROP_EXPERIENCE = new EnvFlag(
            "mob_drop_experience",
            "生物死亡经验掉落",
            "是否允许生物死亡时掉落经验。",
            true,
            true,
            Material.EXPERIENCE_BOTTLE,
            "minecraft:items/item/experience_bottle"
    );

    static final EnvFlag ENDER_MAN_MOVE_BLOCK = new EnvFlag(
            "ender_man_move_block",
            "末影人搬运方块",
            "是否允许末影人拾取和放置方块；两个方向由同一个权限控制。",
            false,
            true,
            Material.ENDERMAN_SPAWN_EGG,
            "minecraft:items/item/enderman_spawn_egg"
    );

    static final EnvFlag VILLAGER_FARMING = new EnvFlag(
            "villager_farming",
            "村民耕作",
            "是否允许村民种植和收获作物。",
            false,
            true,
            Material.WHEAT,
            "minecraft:items/item/wheat"
    );

    static final EnvFlag SHEEP_EAT_GRASS = new EnvFlag(
            "sheep_eat_grass",
            "绵羊吃草",
            "是否允许绵羊吃掉草并改变对应方块。",
            false,
            true,
            Material.GRASS_BLOCK,
            "minecraft:blocks/block/grass_block_side"
    );

    static final EnvFlag OTHER_MOB_PICKUP_ITEM = new EnvFlag(
            "other_mob_pickup_item",
            "其他生物拾取地面物品",
            "是否允许未单独列出的生物拾取领地内的地面物品；不包括玩家、硫方怪和铜傀儡。",
            false,
            true,
            Material.LEAD,
            "minecraft:items/item/lead"
    );

    static final EnvFlag COPPER_GOLEM_SORT_ITEMS = new EnvFlag(
            "copper_golem_sort_items",
            "铜傀儡整理物品",
            "是否允许铜傀儡选择领地内的容器，并从中取出或向其中存入物品。",
            false,
            true,
            Material.COPPER_GOLEM_SPAWN_EGG,
            "minecraft:items/item/copper_golem_spawn_egg"
    );

    private static final List<MobPickupPermission> MOB_PICKUP_PERMISSIONS = List.of(
            pickup(EntityType.ALLAY, "allay_pickup_item", "悦灵", Material.ALLAY_SPAWN_EGG),
            pickup(EntityType.DOLPHIN, "dolphin_pickup_item", "海豚", Material.DOLPHIN_SPAWN_EGG),
            pickup(EntityType.FOX, "fox_pickup_item", "狐狸", Material.FOX_SPAWN_EGG),
            pickup(EntityType.PANDA, "panda_pickup_item", "熊猫", Material.PANDA_SPAWN_EGG),
            pickup(EntityType.VILLAGER, "villager_pickup_item", "村民", Material.VILLAGER_SPAWN_EGG),
            pickup(EntityType.PIGLIN, "piglin_pickup_item", "猪灵", Material.PIGLIN_SPAWN_EGG),
            pickup(EntityType.PIGLIN_BRUTE, "piglin_brute_pickup_item", "猪灵蛮兵", Material.PIGLIN_BRUTE_SPAWN_EGG),
            pickup(EntityType.ZOMBIE, "zombie_pickup_item", "僵尸", Material.ZOMBIE_SPAWN_EGG),
            pickup(EntityType.HUSK, "husk_pickup_item", "尸壳", Material.HUSK_SPAWN_EGG),
            pickup(EntityType.DROWNED, "drowned_pickup_item", "溺尸", Material.DROWNED_SPAWN_EGG),
            pickup(EntityType.ZOMBIE_VILLAGER, "zombie_villager_pickup_item", "僵尸村民", Material.ZOMBIE_VILLAGER_SPAWN_EGG),
            pickup(EntityType.ZOMBIFIED_PIGLIN, "zombified_piglin_pickup_item", "僵尸猪灵", Material.ZOMBIFIED_PIGLIN_SPAWN_EGG),
            pickup(EntityType.SKELETON, "skeleton_pickup_item", "骷髅", Material.SKELETON_SPAWN_EGG),
            pickup(EntityType.STRAY, "stray_pickup_item", "流浪者", Material.STRAY_SPAWN_EGG),
            pickup(EntityType.BOGGED, "bogged_pickup_item", "沼骸", Material.BOGGED_SPAWN_EGG),
            pickup(EntityType.PARCHED, "parched_pickup_item", "焦骸", Material.PARCHED_SPAWN_EGG),
            pickup(EntityType.WITHER_SKELETON, "wither_skeleton_pickup_item", "凋灵骷髅", Material.WITHER_SKELETON_SPAWN_EGG),
            pickup(EntityType.PILLAGER, "pillager_pickup_item", "掠夺者", Material.PILLAGER_SPAWN_EGG),
            pickup(EntityType.VINDICATOR, "vindicator_pickup_item", "卫道士", Material.VINDICATOR_SPAWN_EGG),
            pickup(EntityType.EVOKER, "evoker_pickup_item", "唤魔者", Material.EVOKER_SPAWN_EGG)
    );

    private static final Map<EntityType, EnvFlag> MOB_PICKUP_FLAGS = createMobPickupFlagMap();
    private static final List<EnvFlag> CUSTOM_FLAGS = createCustomFlags();
    private static final List<EnvFlag> ORDERED_FLAGS = createOrderedFlags();

    private CreatureBehaviorFlags() {
    }

    static List<EnvFlag> customFlags() {
        return CUSTOM_FLAGS;
    }

    static List<EnvFlag> orderedFlags() {
        return ORDERED_FLAGS;
    }

    static EnvFlag pickupFlag(EntityType entityType) {
        return MOB_PICKUP_FLAGS.get(entityType);
    }

    static boolean doesNotUsePickupFallback(EntityType entityType) {
        // Paper 26.2 exposes no cancellable event for a sulfur cube's automatic
        // ground-item absorption. Copper golems use their dedicated container
        // transport permission instead of the generic ground-pickup fallback.
        return entityType == EntityType.SULFUR_CUBE || entityType == EntityType.COPPER_GOLEM;
    }

    static boolean expectedDefaultValue(EnvFlag flag) {
        return flag == Flags.MOB_DROP_ITEM || flag == MOB_DROP_EXPERIENCE;
    }

    private static List<EnvFlag> createCustomFlags() {
        List<EnvFlag> flags = new ArrayList<>();
        flags.add(MOB_DROP_EXPERIENCE);
        flags.add(ENDER_MAN_MOVE_BLOCK);
        flags.add(VILLAGER_FARMING);
        flags.add(SHEEP_EAT_GRASS);
        for (MobPickupPermission permission : MOB_PICKUP_PERMISSIONS) {
            flags.add(permission.flag());
        }
        flags.add(OTHER_MOB_PICKUP_ITEM);
        flags.add(COPPER_GOLEM_SORT_ITEMS);
        return List.copyOf(flags);
    }

    private static List<EnvFlag> createOrderedFlags() {
        List<EnvFlag> flags = new ArrayList<>();
        flags.add(Flags.MOB_DROP_ITEM);
        flags.add(MOB_DROP_EXPERIENCE);
        flags.add(Flags.ENDER_MAN_TELEPORT);
        flags.add(ENDER_MAN_MOVE_BLOCK);
        flags.add(Flags.WITHER_BREAK_BLOCK);
        flags.add(Flags.DRAGON_BREAK_BLOCK);
        flags.add(Flags.MOB_TRAMPLE);
        flags.add(VILLAGER_FARMING);
        flags.add(SHEEP_EAT_GRASS);
        for (MobPickupPermission permission : MOB_PICKUP_PERMISSIONS) {
            flags.add(permission.flag());
        }
        flags.add(OTHER_MOB_PICKUP_ITEM);
        flags.add(COPPER_GOLEM_SORT_ITEMS);
        if (flags.size() != 31 || flags.stream().distinct().count() != flags.size()) {
            throw new IllegalStateException("生物行为权限清单数量或唯一性不符合预期。");
        }
        return List.copyOf(flags);
    }

    private static Map<EntityType, EnvFlag> createMobPickupFlagMap() {
        EnumMap<EntityType, EnvFlag> flags = new EnumMap<>(EntityType.class);
        for (MobPickupPermission permission : MOB_PICKUP_PERMISSIONS) {
            if (flags.put(permission.entityType(), permission.flag()) != null) {
                throw new IllegalStateException("生物拾取权限重复映射：" + permission.entityType());
            }
        }
        if (flags.size() != 20 || flags.containsKey(EntityType.SULFUR_CUBE)) {
            throw new IllegalStateException("生物拾取权限映射数量或硫方怪排除规则不符合预期。");
        }
        return Collections.unmodifiableMap(flags);
    }

    private static MobPickupPermission pickup(
            EntityType entityType,
            String flagName,
            String creatureName,
            Material material
    ) {
        EnvFlag flag = new EnvFlag(
                flagName,
                creatureName + "拾取地面物品",
                "是否允许" + creatureName + "拾取领地内的地面物品。",
                false,
                true,
                material,
                "minecraft:items/item/" + material.getKey().getKey()
        );
        return new MobPickupPermission(entityType, flag);
    }

    private record MobPickupPermission(EntityType entityType, EnvFlag flag) {
    }
}
