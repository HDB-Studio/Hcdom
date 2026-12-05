package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.List;

final class DominionUiLayoutPatcher {

    private static final List<String> MAIN_LAYOUT = List.of(
            "####I####",
            "#M#C#T#H#",
            "##A###P##",
            "#########"
    );

    private static final List<String> LIST_LAYOUT = List.of(
            "B########",
            "#A******#",
            "#*******#",
            "#*******#",
            "#*******#",
            "P#S###Q#N"
    );

    private static final List<String> TEMPLATE_LAYOUT = List.of(
            "B########",
            "#A******#",
            "#*******#",
            "#*******#",
            "#*******#",
            "P#S###Q#N"
    );

    private static final List<String> PLAIN_LIST_LAYOUT = List.of(
            "B########",
            "#*******#",
            "#*******#",
            "#*******#",
            "#*******#",
            "P#S#####N"
    );

    private static final List<String> DASHBOARD_LAYOUT = List.of(
            "B###I####",
            "#S#R#P#M#",
            "##V#C#O##",
            "####H####"
    );

    private static final List<String> RESIZE_LAYOUT = List.of(
            "B###I####",
            "#N#S#E#W#",
            "####H####"
    );

    private DominionUiLayoutPatcher() {
    }

    static boolean patch(JavaPlugin dominion) throws IOException {
        boolean changed = patchLayout(dominion);
        changed = patchChineseText(dominion) || changed;
        return patchChineseCommandText(dominion) || changed;
    }

    private static boolean patchLayout(JavaPlugin dominion) throws IOException {
        File file = new File(dominion.getDataFolder(), "languages/chest-ui/layout.yml");
        if (!file.isFile()) {
            return false;
        }

        YamlConfiguration layout = YamlConfiguration.loadConfiguration(file);
        boolean changed = false;
        changed |= setList(layout, "menus.main.layout", MAIN_LAYOUT);
        changed |= setList(layout, "menus.dominion-list.layout", LIST_LAYOUT);
        changed |= setString(layout, "menus.dominion-list.items.status.material", "WRITABLE_BOOK");
        changed |= setList(layout, "menus.member-list.layout", LIST_LAYOUT);
        changed |= setString(layout, "menus.member-list.items.status.material", "WRITABLE_BOOK");
        changed |= setList(layout, "menus.flag-list.layout", PLAIN_LIST_LAYOUT);
        changed |= setString(layout, "menus.flag-list.items.status.material", "WRITABLE_BOOK");
        changed |= setList(layout, "menus.template-list.layout", TEMPLATE_LAYOUT);
        changed |= setString(layout, "menus.template-list.symbols.Q", "search");
        changed |= setString(layout, "menus.template-list.items.search.material", "SPYGLASS");
        changed |= setString(layout, "menus.template-list.items.status.material", "WRITABLE_BOOK");
        changed |= setList(layout, "menus.dashboard.layout", DASHBOARD_LAYOUT);
        changed |= setString(layout, "menus.dashboard.symbols.S", "set-teleport-addon");
        changed |= setString(layout, "menus.dashboard.symbols.R", "resize-addon");
        changed |= setString(layout, "menus.dashboard.symbols.H", "home");
        changed |= setString(layout, "menus.dashboard.items.set-teleport-addon.material", "COMPASS");
        changed |= setString(layout, "menus.dashboard.items.resize-addon.material", "PISTON");
        changed |= setString(layout, "menus.dashboard.items.home.material", "NETHER_STAR");
        changed |= setList(layout, "menus.resize.layout", RESIZE_LAYOUT);
        if (changed) {
            layout.save(file);
        }
        return changed;
    }

    private static boolean patchChineseText(JavaPlugin dominion) throws IOException {
        File file = new File(dominion.getDataFolder(), "languages/chest-ui/texts/zh_cn.yml");
        if (!file.isFile()) {
            return false;
        }

        YamlConfiguration text = YamlConfiguration.loadConfiguration(file);
        boolean changed = false;
        changed |= setString(text, "menus.dominion-list.items.status.name", "<white>信息");
        changed |= setList(text, "menus.dominion-list.items.status.lore", List.of());
        changed |= setList(text, "menus.dominion-list.items.local-content.lore", List.of(
                "<gray>所有者：<white>{owner}",
                "<gray>世界：<white>{world}",
                "",
                "<yellow>左键<white> | 调整领地配置",
                "<aqua>右键<white> | 传送至领地"
        ));
        changed |= setList(text, "menus.dominion-list.items.remote-content.lore", List.of(
                "<gray>所有者：<white>{owner}",
                "<gray>服务器：<white>{server}",
                "",
                "<aqua>右键<white> | 传送至领地"
        ));
        changed |= setList(text, "menus.dominion-list.items.admin-content.lore", List.of(
                "<gray>所有者：<white>{owner}",
                "<gray>世界：<white>{world}",
                "<gray>你拥有此领地的管理权限。",
                "",
                "<yellow>左键<white> | 调整领地配置",
                "<aqua>右键<white> | 传送至领地"
        ));
        changed |= setString(text, "menus.member-list.items.status.name", "<white>信息");
        changed |= setList(text, "menus.member-list.items.status.lore", List.of());
        changed |= setString(text, "menus.flag-list.items.status.name", "<white>信息");
        changed |= setList(text, "menus.flag-list.items.status.lore", List.of());
        changed |= setString(text, "menus.template-list.items.status.name", "<white>信息");
        changed |= setList(text, "menus.template-list.items.status.lore", List.of());
        changed |= setString(text, "menus.template-list.items.search.name", "<aqua>搜索权限模板");
        changed |= setList(text, "menus.template-list.items.search.lore", List.of());
        changed |= setString(text, "input.resize", "请输入要调整的区块数；正数扩展，负数收缩。");
        changed |= setString(text, "menus.dashboard.items.set-teleport-addon.name", "<aqua>传送点");
        changed |= setList(text, "menus.dashboard.items.set-teleport-addon.lore", List.of(
                "<gray>使用你当前所在的位置。"
        ));
        changed |= setString(text, "menus.dashboard.items.resize-addon.name", "<yellow>拓展");
        changed |= setList(text, "menus.dashboard.items.resize-addon.lore", List.of(
                "<gray>按区块扩展或收缩各方向的边界。"
        ));
        changed |= setString(text, "menus.dashboard.items.permissions.name", "<red>权限设置");
        changed |= setString(text, "menus.dashboard.items.people.name", "<yellow>成员");
        changed |= setString(text, "menus.dashboard.items.appearance.name", "<light_purple>告示牌");
        changed |= setString(text, "menus.dashboard.items.copy.name", "<gold>箱子");
        changed |= setString(text, "menus.dashboard.items.ownership.name", "<dark_red>图腾");
        changed |= setString(text, "menus.dashboard.items.home.name", "<white>领地主菜单");
        changed |= setList(text, "menus.dashboard.items.home.lore", List.of());
        changed |= setList(text, "menus.resize.items.info.lore", List.of(
                "<gray>输入正数按区块扩展，输入负数按区块收缩。"
        ));
        for (String direction : List.of("north", "south", "east", "west")) {
            changed |= setList(text, "menus.resize.items." + direction + ".lore", List.of(
                    "<gray>每输入 1，边界调整 1 个区块。"
            ));
        }
        if (changed) {
            text.save(file);
        }
        return changed;
    }

    private static boolean patchChineseCommandText(JavaPlugin dominion) throws IOException {
        File file = new File(dominion.getDataFolder(), "languages/zh_cn.yml");
        if (!file.isFile()) {
            return false;
        }

        YamlConfiguration text = YamlConfiguration.loadConfiguration(file);
        boolean changed = false;
        changed |= setString(text, "dominion-operate-command-text.resize-description",
                "按区块数和方向调整领地范围。");
        changed |= setString(text, "dominion-operate-command-text.easy-expand-description",
                "按区块扩张当前位置的领地范围。");
        changed |= setString(text, "dominion-operate-command-text.easy-contract-description",
                "按区块收缩当前位置的领地范围。");
        changed |= setString(text, "flag-groups.environment.creature-behavior.description",
                "控制生物死亡掉落、特殊行为、耕作、拾取地面物品与铜傀儡整理物品，共 31 项。");
        changed |= setString(text, "flag-groups.environment.natural-changes.description",
                "树叶衰败等自然变化。");
        changed |= setString(text, "flag-groups.environment.entity-boundary.display-name",
                AddonFlags.ENTITY_BOUNDARY_GROUP_DISPLAY_NAME);
        changed |= setString(text, "flag-groups.environment.entity-boundary.description",
                AddonFlags.ENTITY_BOUNDARY_GROUP_DESCRIPTION);
        changed |= setString(text, "flags.gravity_block.display-name",
                "外界方块与TNT");
        changed |= setString(text, "flags.gravity_block.description",
                "开启时允许外界下落方块和点燃的 TNT 进入；关闭时保持实体状态并挡在领地边界外。进入后的落地、爆炸、方块破坏和实体伤害仍读取 Dominion 原生权限。");
        changed |= setString(text, "flags.mob_drop_item.display-name",
                "生物死亡物品掉落");
        changed |= setString(text, "flags.mob_drop_item.description",
                "是否允许生物死亡时掉落物品。");
        changed |= setString(text, "flags.ender_man_teleport.display-name",
                "末影人传送");
        changed |= setString(text, "flags.ender_man_teleport.description",
                "是否允许末影人在领地内传送或跨越领地边界传送。");
        changed |= setString(text, "flags.wither_break_block.display-name",
                "凋灵直接破坏方块");
        changed |= setString(text, "flags.wither_break_block.description",
                "是否允许受伤的凋灵直接破坏方块；不控制凋灵生成或凋灵之首爆炸。");
        changed |= setString(text, "flags.dragon_break_block.display-name",
                "末影龙破坏方块");
        changed |= setString(text, "flags.dragon_break_block.description",
                "是否允许末影龙直接破坏方块。");
        changed |= setString(text, "flags.mob_trample.display-name",
                "生物踩坏耕地");
        changed |= setString(text, "flags.mob_trample.description",
                "是否允许非玩家实体踩坏耕地；玩家踩踏由玩家设置中的“耕地破坏”控制。");
        for (EnvFlag creatureFlag : CreatureBehaviorFlags.customFlags()) {
            changed |= setString(text, creatureFlag.getDisplayNameKey(), creatureFlag.getDisplayName());
            changed |= setString(text, creatureFlag.getDescriptionKey(), creatureFlag.getDescription());
        }
        for (EnvFlag boundaryFlag : AddonFlags.customEntityBoundaryFlags()) {
            changed |= setString(text, boundaryFlag.getDisplayNameKey(), boundaryFlag.getDisplayName());
            changed |= setString(text, boundaryFlag.getDescriptionKey(), boundaryFlag.getDescription());
        }
        changed |= setString(text, "flags.non_player_frost_walker_ice.display-name",
                "非玩家冰霜行者结冰");
        changed |= setString(text, "flags.non_player_frost_walker_ice.description",
                "作用对象：生物、盔甲架等非玩家实体。是否允许其通过冰霜行者生成冰。");
        changed |= setString(text, "flags.player_frost_walker_ice.display-name",
                "冰霜行者结冰");
        changed |= setString(text, "flags.player_frost_walker_ice.description",
                "作用对象：玩家。是否允许该玩家通过冰霜行者生成冰。");
        changed |= setString(text, "flags.player_trample_farmland.display-name",
                "耕地破坏");
        changed |= setString(text, "flags.player_trample_farmland.description",
                "作用对象：玩家。是否允许该玩家通过踩踏破坏耕地。");
        changed |= setString(text, "flag-groups.environment.explosion-block-damage.description",
                "按爆炸来源分别控制方块破坏，共 8 项。");
        changed |= setString(text, "flag-groups.environment.explosion-entity-damage.description",
                "按爆炸来源分别控制全部实体伤害，共 8 项；不再区分盔甲架或悬挂实体。");
        changed |= setString(text, "flags.addon_tnt_damage_entity.display-name",
                "TNT 爆炸伤害实体");
        changed |= setString(text, "flags.addon_tnt_damage_entity.description",
                "是否允许 TNT 爆炸伤害领地内的任意实体。");
        changed |= setString(text, "flags.addon_creeper_damage_entity.display-name",
                "苦力怕爆炸伤害实体");
        changed |= setString(text, "flags.addon_creeper_damage_entity.description",
                "是否允许苦力怕爆炸伤害领地内的任意实体。");
        changed |= setString(text, "flags.wither_spawn_damage_entity.display-name",
                "凋灵生成爆炸伤害实体");
        changed |= setString(text, "flags.wither_spawn_damage_entity.description",
                "是否允许凋灵生成时的爆炸伤害领地内的任意实体。");
        changed |= setString(text, "flags.addon_wither_skull_damage_entity.display-name",
                "凋灵之首爆炸伤害实体");
        changed |= setString(text, "flags.addon_wither_skull_damage_entity.description",
                "是否允许凋灵之首爆炸伤害领地内的任意实体。");
        changed |= setString(text, "flags.addon_ender_crystal_damage_entity.display-name",
                "末地水晶爆炸伤害实体");
        changed |= setString(text, "flags.addon_ender_crystal_damage_entity.description",
                "是否允许末地水晶爆炸伤害领地内的任意实体。");
        changed |= setString(text, "flags.addon_fireball_damage_entity.display-name",
                "火球爆炸伤害实体");
        changed |= setString(text, "flags.addon_fireball_damage_entity.description",
                "是否允许火球爆炸伤害领地内的任意实体。");
        changed |= setString(text, "flags.bed_damage_entity.display-name",
                "床爆炸伤害实体");
        changed |= setString(text, "flags.bed_damage_entity.description",
                "是否允许床爆炸伤害领地内的任意实体。");
        changed |= setString(text, "flags.anchor_damage_entity.display-name",
                "重生锚爆炸伤害实体");
        changed |= setString(text, "flags.anchor_damage_entity.description",
                "是否允许重生锚爆炸伤害领地内的任意实体。");
        changed |= setString(text, "flag-groups.environment.entity-protection.description",
                "保护盔甲架和悬挂实体免受生物伤害。");
        if (changed) {
            text.save(file);
        }
        return changed;
    }

    private static boolean setString(YamlConfiguration yaml, String path, String value) {
        if (value.equals(yaml.getString(path))) {
            return false;
        }
        yaml.set(path, value);
        return true;
    }

    private static boolean setList(YamlConfiguration yaml, String path, List<String> value) {
        if (value.equals(yaml.getStringList(path))) {
            return false;
        }
        yaml.set(path, value);
        return true;
    }
}
