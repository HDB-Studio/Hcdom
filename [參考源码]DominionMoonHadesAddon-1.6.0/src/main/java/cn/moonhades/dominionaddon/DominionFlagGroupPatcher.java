package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.api.dtos.flag.PriFlagGroup;
import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Objects;
import java.util.Set;

final class DominionFlagGroupPatcher {

    private DominionFlagGroupPatcher() {
    }

    static int organizeFlagGroups() {
        int removed = 0;
        removed += retainOnly("natural-changes", Set.of(
                Flags.DECAY
        ));
        removed += retainOnly("entity-protection", Set.of(
                Flags.ARMOR_STAND_MOB_DAMAGE,
                Flags.HANGING_ENTITY_MOB_DAMAGE
        ));

        EnvFlagGroup redundantExplosionGroup = FlagGroups.unregisterEnvFlagGroup("explosions");
        if (redundantExplosionGroup != null) {
            removed += redundantExplosionGroup.getFlags().size();
        }
        EnvFlagGroup farmlandGroup = FlagGroups.unregisterEnvFlagGroup("farmland");
        if (farmlandGroup != null) {
            removed += farmlandGroup.getFlags().size();
        }
        EnvFlagGroup mobGriefingGroup = FlagGroups.unregisterEnvFlagGroup("mob-griefing");
        if (mobGriefingGroup != null) {
            removed += mobGriefingGroup.getFlags().size();
        }

        removed += replaceEnvironmentGroupFlags(
                "creature-behavior",
                CreatureBehaviorFlags.orderedFlags()
        );

        removed += replaceEnvironmentGroupFlags(
                "explosion-block-damage",
                AddonFlags.explosionBlockFlags()
        );
        removed += replaceEnvironmentGroupFlags(
                "explosion-entity-damage",
                AddonFlags.explosionEntityFlags()
        );

        removed += replaceEnvironmentGroupFlags(
                "ice-and-snow",
                AddonFlags.iceAndSnowFlags()
        );
        removed += replaceEnvironmentGroupFlags(
                "mechanisms",
                AddonFlags.mechanismFlags()
        );

        movePrivilegeFlagsToGroup(
                "building",
                AddonFlags.PLAYER_TRAMPLE_FARMLAND,
                AddonFlags.PLAYER_FROST_WALKER_ICE
        );
        movePrivilegeFlagsToGroup(
                "projectiles",
                AddonFlags.PLAYER_SPLASH_POTION_LAUNCH,
                AddonFlags.PLAYER_LINGERING_POTION_LAUNCH
        );
        removed += installEntityBoundaryGroup();
        verifyOrganizedFlagGroups();
        applyRegisteredStructure();
        return removed;
    }

    private static void applyRegisteredStructure() {
        JavaPlugin addon = JavaPlugin.getProvidingPlugin(DominionFlagGroupPatcher.class);
        Flags.applyChanges().whenComplete((ignored, failure) -> {
            if (failure != null) {
                addon.getLogger().severe("Dominion 权限与分组结构异步应用失败：" + failure.getMessage());
            }
        });
    }

    private static int installEntityBoundaryGroup() {
        int removedDuplicates = 0;
        List<EnvFlag> boundaryFlags = AddonFlags.entityBoundaryFlags();
        for (EnvFlagGroup group : FlagGroups.getEnvFlagGroups()) {
            boolean replacingTargetGroup = group.getId().equals(AddonFlags.ENTITY_BOUNDARY_GROUP_ID);
            for (EnvFlag flag : boundaryFlags) {
                if (group.removeFlag(flag) && !replacingTargetGroup) {
                    removedDuplicates++;
                }
            }
        }

        FlagGroups.unregisterEnvFlagGroup(AddonFlags.ENTITY_BOUNDARY_GROUP_ID);
        EnvFlagGroup boundaryGroup = new EnvFlagGroup(
                AddonFlags.ENTITY_BOUNDARY_GROUP_ID,
                AddonFlags.ENTITY_BOUNDARY_GROUP_DISPLAY_NAME,
                AddonFlags.ENTITY_BOUNDARY_GROUP_DESCRIPTION,
                Material.IRON_BARS,
                "minecraft:items/item/iron_bars",
                boundaryFlags
        );
        JavaPlugin addon = JavaPlugin.getProvidingPlugin(DominionFlagGroupPatcher.class);
        if (!FlagGroups.registerEnvFlagGroup(addon, boundaryGroup)) {
            throw new IllegalStateException("Dominion 拒绝注册环境设置分组："
                    + AddonFlags.ENTITY_BOUNDARY_GROUP_ID);
        }
        return removedDuplicates;
    }

    private static int replaceEnvironmentGroupFlags(String groupId, List<EnvFlag> desiredFlags) {
        EnvFlagGroup group = requireEnvironmentGroup(groupId);
        int removed = 0;
        for (EnvFlag current : group.getFlags()) {
            if (group.removeFlag(current)) {
                removed++;
            }
        }
        for (EnvFlag desired : desiredFlags) {
            group.addFlag(desired);
        }
        return removed;
    }

    private static void verifyOrganizedFlagGroups() {
        requireExactFlags("creature-behavior", CreatureBehaviorFlags.orderedFlags());
        requireExactFlags("natural-changes", List.of(
                Flags.DECAY
        ));
        requireExactFlags("entity-protection", List.of(
                Flags.ARMOR_STAND_MOB_DAMAGE,
                Flags.HANGING_ENTITY_MOB_DAMAGE
        ));
        requireExactFlags(AddonFlags.ENTITY_BOUNDARY_GROUP_ID, AddonFlags.entityBoundaryFlags());
        requireExactFlags("explosion-block-damage", AddonFlags.explosionBlockFlags());
        requireExactFlags("explosion-entity-damage", AddonFlags.explosionEntityFlags());
        requireExactFlags("ice-and-snow", AddonFlags.iceAndSnowFlags());
        requireExactFlags("mechanisms", AddonFlags.mechanismFlags());

        requireMissingEnvironmentGroup("mob-griefing");
        for (EnvFlag flag : CreatureBehaviorFlags.orderedFlags()) {
            requireEnabledOnlyInGroup(flag, "creature-behavior");
            if (flag.getDefaultValue() != CreatureBehaviorFlags.expectedDefaultValue(flag)) {
                throw new IllegalStateException("生物行为权限默认值不符合预期："
                        + flag.getFlagName());
            }
        }
        for (EnvFlag flag : CreatureBehaviorFlags.customFlags()) {
            requireRegisteredEnvironmentFlag(flag);
        }
        requireEnabledOnlyInGroup(Flags.DECAY, "natural-changes");
        requireEnabledOnlyInGroup(Flags.ARMOR_STAND_MOB_DAMAGE, "entity-protection");
        requireEnabledOnlyInGroup(Flags.HANGING_ENTITY_MOB_DAMAGE, "entity-protection");
        for (EnvFlag restored : AddonFlags.restoredIceAndSnowFlags()) {
            requireEnabledOnlyInGroup(restored, "ice-and-snow");
        }
        requireEnabledOnlyInGroup(
                AddonFlags.WIND_CHARGE_AFFECT_REDSTONE,
                "mechanisms"
        );

        EnvFlagGroup boundaryGroup = requireEnvironmentGroup(AddonFlags.ENTITY_BOUNDARY_GROUP_ID);
        long boundaryGroupCount = FlagGroups.getEnvFlagGroups().stream()
                .filter(group -> group.getId().equals(AddonFlags.ENTITY_BOUNDARY_GROUP_ID))
                .count();
        if (boundaryGroupCount != 1L) {
            throw new IllegalStateException("外界实体边界分组数量不符合预期：" + boundaryGroupCount);
        }
        if (!boundaryGroup.getDisplayName().equals(AddonFlags.ENTITY_BOUNDARY_GROUP_DISPLAY_NAME)
                || !boundaryGroup.getDescription().equals(AddonFlags.ENTITY_BOUNDARY_GROUP_DESCRIPTION)
                || boundaryGroup.getMaterial() != Material.IRON_BARS
                || !Objects.equals(boundaryGroup.getIcon(), "minecraft:items/item/iron_bars")) {
            throw new IllegalStateException("外界实体边界分组的名称、说明或图标不符合预期。");
        }
        for (EnvFlag boundaryFlag : AddonFlags.entityBoundaryFlags()) {
            requireRegisteredEnvironmentFlag(boundaryFlag);
            requireEnabledOnlyInGroup(boundaryFlag, AddonFlags.ENTITY_BOUNDARY_GROUP_ID);
            if (boundaryFlag.getDefaultValue()) {
                throw new IllegalStateException("外界实体边界权限默认值必须关闭："
                        + boundaryFlag.getFlagName());
            }
        }

        for (EnvFlag blockFlag : AddonFlags.explosionBlockFlags()) {
            if (!blockFlag.getEnable()) {
                throw new IllegalStateException("爆炸方块破坏权限被意外禁用：" + blockFlag.getFlagName());
            }
            requireEnvironmentFlagOnlyInGroup(blockFlag, "explosion-block-damage");
        }

        if (Flags.ICE_FORM_FROST_WALKER.getEnable() || Flags.TRAMPLE.getEnable()) {
            throw new IllegalStateException("Dominion 已替代的冰霜行者或玩家踩踏权限仍处于启用状态。");
        }
        for (EnvFlag obsolete : AddonFlags.supersededCreatureBehaviorFlags()) {
            if (obsolete.getEnable()) {
                throw new IllegalStateException("Dominion 已合并的末影人权限仍处于启用状态："
                        + obsolete.getFlagName());
            }
            requireEnvironmentFlagInNoGroup(obsolete);
        }
        for (EnvFlag obsolete : AddonFlags.supersededExplosionEntityFlags()) {
            if (obsolete.getEnable()) {
                throw new IllegalStateException("Dominion 旧爆炸实体细分权限仍处于启用状态："
                        + obsolete.getFlagName());
            }
        }
        for (EnvFlag replacement : AddonFlags.explosionEntityFlags()) {
            if (!replacement.getEnable()) {
                throw new IllegalStateException("领地附属爆炸实体权限被意外禁用："
                        + replacement.getFlagName());
            }
            requireEnvironmentFlagOnlyInGroup(replacement, "explosion-entity-damage");
        }
        if (!AddonFlags.NON_PLAYER_FROST_WALKER_ICE.getEnable()
                || !AddonFlags.PLAYER_FROST_WALKER_ICE.getEnable()) {
            throw new IllegalStateException("领地附属需要显示的环境或玩家权限被意外禁用。");
        }

        requireEnvironmentFlagOnlyInGroup(AddonFlags.NON_PLAYER_FROST_WALKER_ICE, "ice-and-snow");
        requirePrivilegeFlagOnlyInGroup(AddonFlags.PLAYER_FROST_WALKER_ICE, "building");
        requirePrivilegeFlagOnlyInGroup(AddonFlags.PLAYER_TRAMPLE_FARMLAND, "building");
        for (PriFlag flag : AddonFlags.playerPotionFlags()) {
            if (!flag.getEnable() || flag.getDefaultValue()
                    || Flags.getFlag(flag.getFlagName()) != flag) {
                throw new IllegalStateException("玩家药水权限注册或默认值不符合预期："
                        + flag.getFlagName());
            }
            requirePrivilegeFlagOnlyInGroup(flag, "projectiles");
        }
        requireNoDuplicateEnabledEnvironmentFlags();
    }

    private static void requireRegisteredEnvironmentFlag(EnvFlag expected) {
        List<EnvFlag> sameName = Flags.getAllEnvFlags().stream()
                .filter(flag -> flag.getFlagName().equals(expected.getFlagName()))
                .toList();
        if (sameName.size() != 1
                || sameName.getFirst() != expected
                || Flags.getEnvFlag(expected.getFlagName()) != expected) {
            throw new IllegalStateException("环境权限注册结构不符合预期：" + expected.getFlagName());
        }
    }

    private static void requireExactFlags(String groupId, List<EnvFlag> expected) {
        List<EnvFlag> actual = requireEnvironmentGroup(groupId).getFlags();
        if (!actual.equals(expected)) {
            throw new IllegalStateException("Dominion 环境设置分组内容不符合预期：" + groupId);
        }
    }

    private static void requireEnvironmentFlagOnlyInGroup(EnvFlag flag, String expectedGroupId) {
        List<String> containingGroups = FlagGroups.getEnvFlagGroups().stream()
                .filter(group -> group.containsFlag(flag))
                .map(EnvFlagGroup::getId)
                .toList();
        if (!containingGroups.equals(List.of(expectedGroupId))) {
            throw new IllegalStateException("环境权限分组位置不符合预期：" + flag.getFlagName());
        }
    }

    private static void requireEnvironmentFlagInNoGroup(EnvFlag flag) {
        List<String> containingGroups = FlagGroups.getEnvFlagGroups().stream()
                .filter(group -> group.containsFlag(flag))
                .map(EnvFlagGroup::getId)
                .toList();
        if (!containingGroups.isEmpty()) {
            throw new IllegalStateException("已停用的环境权限仍出现在分组中："
                    + flag.getFlagName());
        }
    }

    private static void requireMissingEnvironmentGroup(String groupId) {
        if (FlagGroups.getEnvFlagGroup(groupId) != null) {
            throw new IllegalStateException("应移除的环境设置分组仍然存在：" + groupId);
        }
    }

    private static void requireNoDuplicateEnabledEnvironmentFlags() {
        for (EnvFlag flag : Flags.getAllEnvFlags()) {
            if (!flag.getEnable()) {
                continue;
            }
            List<String> containingGroups = FlagGroups.getEnvFlagGroups().stream()
                    .filter(group -> group.containsFlag(flag))
                    .map(EnvFlagGroup::getId)
                    .toList();
            if (containingGroups.size() > 1) {
                throw new IllegalStateException("启用的环境权限仍在多个分组重复显示："
                        + flag.getFlagName() + " -> " + containingGroups);
            }
        }
    }

    private static void requireEnabledOnlyInGroup(EnvFlag flag, String expectedGroupId) {
        if (!flag.getEnable()) {
            throw new IllegalStateException("需要保留的环境权限被意外禁用：" + flag.getFlagName());
        }
        requireEnvironmentFlagOnlyInGroup(flag, expectedGroupId);
    }

    private static void requirePrivilegeFlagOnlyInGroup(PriFlag flag, String expectedGroupId) {
        List<String> containingGroups = FlagGroups.getPriFlagGroups().stream()
                .filter(group -> group.containsFlag(flag))
                .map(PriFlagGroup::getId)
                .toList();
        if (!containingGroups.equals(List.of(expectedGroupId))) {
            throw new IllegalStateException("玩家权限分组位置不符合预期：" + flag.getFlagName());
        }
    }

    private static void movePrivilegeFlagsToGroup(String targetGroupId, PriFlag... flags) {
        for (PriFlagGroup group : FlagGroups.getPriFlagGroups()) {
            for (PriFlag flag : flags) {
                group.removeFlag(flag);
            }
        }

        PriFlagGroup targetGroup = requirePrivilegeGroup(targetGroupId);
        for (PriFlag flag : flags) {
            targetGroup.addFlag(flag);
        }
    }

    private static int retainOnly(String groupId, Set<EnvFlag> retainedFlags) {
        EnvFlagGroup group = requireEnvironmentGroup(groupId);

        int removed = 0;
        for (EnvFlag flag : group.getFlags()) {
            if (!retainedFlags.contains(flag) && group.removeFlag(flag)) {
                removed++;
            }
        }
        return removed;
    }

    private static EnvFlagGroup requireEnvironmentGroup(String groupId) {
        EnvFlagGroup group = FlagGroups.getEnvFlagGroup(groupId);
        if (group == null) {
            throw new IllegalStateException("Dominion 缺少环境设置分组：" + groupId);
        }
        return group;
    }

    private static PriFlagGroup requirePrivilegeGroup(String groupId) {
        PriFlagGroup group = FlagGroups.getPriFlagGroup(groupId);
        if (group == null) {
            throw new IllegalStateException("Dominion 缺少玩家设置分组：" + groupId);
        }
        return group;
    }
}
