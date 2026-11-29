package cn.lunadeer.dominion.api.dtos.flag;

import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlagGroupsTest {

    @AfterEach
    void restoreDefaults() {
        FlagGroups.replaceConfiguredGroups(
                FlagGroups.defaultEnvironmentGroups(),
                FlagGroups.defaultPrivilegeGroups()
        );
    }

    @Test
    void preservesFlagOrderAndDeduplicatesMembership() {
        EnvFlagGroup group = new EnvFlagGroup(
                "ordered",
                "Ordered",
                "",
                Material.PAPER,
                List.of(Flags.MONSTER_SPAWN, Flags.ANIMAL_SPAWN, Flags.MONSTER_SPAWN)
        );

        assertEquals(List.of(Flags.MONSTER_SPAWN, Flags.ANIMAL_SPAWN), group.getFlags());
        assertFalse(group.addFlag(Flags.ANIMAL_SPAWN));
        assertThrows(UnsupportedOperationException.class, () -> group.getFlags().add(Flags.ANIMAL_MOVE));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void rejectsWrongFlagTypeAtRuntimeForRawApiCallers() {
        FlagGroup raw = new PriFlagGroup("privilege", "Privilege", "", Material.PAPER);
        assertThrows(IllegalArgumentException.class, () -> raw.addFlag(Flags.ANIMAL_MOVE));
    }

    @Test
    void supportsOverlappingGroupsAndBuildsUngroupedLastSet() {
        EnvFlagGroup first = new EnvFlagGroup(
                "first", "First", "", Material.PAPER, List.of(Flags.ANIMAL_SPAWN, Flags.ANIMAL_MOVE));
        EnvFlagGroup second = new EnvFlagGroup(
                "second", "Second", "", Material.PAPER, List.of(Flags.ANIMAL_MOVE));
        FlagGroups.replaceConfiguredGroups(List.of(first, second), List.of());

        assertEquals(List.of(first, second), FlagGroups.getEnvFlagGroups());
        assertTrue(first.containsFlag(Flags.ANIMAL_MOVE));
        assertTrue(second.containsFlag(Flags.ANIMAL_MOVE));
        assertFalse(FlagGroups.getUngroupedEnvFlags().containsFlag(Flags.ANIMAL_SPAWN));
        assertFalse(FlagGroups.getUngroupedEnvFlags().containsFlag(Flags.ANIMAL_MOVE));
        assertTrue(FlagGroups.getUngroupedEnvFlags().containsFlag(Flags.MONSTER_SPAWN));
    }

    @Test
    void groupMutationAdvancesRegistryRevision() {
        EnvFlagGroup group = new EnvFlagGroup("mutable", "Mutable", "", Material.PAPER);
        FlagGroups.replaceConfiguredGroups(List.of(group), List.of());
        long before = FlagGroups.getRevision();

        group.addFlag(Flags.ANIMAL_SPAWN);
        group.setDisplayName("Changed");

        assertEquals(before + 2, FlagGroups.getRevision());
    }

    @Test
    void environmentAndPrivilegeGroupsUseSeparateLanguageNamespaces() {
        EnvFlagGroup environment = new EnvFlagGroup("shared", "Environment", "", Material.PAPER);
        PriFlagGroup privilege = new PriFlagGroup("shared", "Privilege", "", Material.PAPER);

        assertEquals("flag-groups.environment.shared.display-name", environment.getDisplayNameKey());
        assertEquals("flag-groups.environment.shared.description", environment.getDescriptionKey());
        assertEquals("flag-groups.privilege.shared.display-name", privilege.getDisplayNameKey());
        assertEquals("flag-groups.privilege.shared.description", privilege.getDescriptionKey());
    }

    @Test
    void containersGroupContainsOneFlagPerSupportedContainerType() {
        PriFlagGroup containers = privilegeGroup("containers");

        assertEquals(List.of(
                Flags.CHEST,
                Flags.BARREL,
                Flags.SHULKER_BOX,
                Flags.COPPER_CHEST,
                Flags.SHELF,
                Flags.BOOKSHELF,
                Flags.HOPPER,
                Flags.DROPPER,
                Flags.DISPENSER,
                Flags.FURNACE,
                Flags.BLAST_FURNACE,
                Flags.SMOKER
        ), containers.getFlags());
        assertFalse(containers.containsFlag(Flags.CONTAINER));
        assertFalse(Flags.getActivePriFlags().contains(Flags.CONTAINER));
    }

    @Test
    void flowerPotFlagsStayTogetherInTheBuildingGroup() {
        PriFlagGroup building = privilegeGroup("building");

        assertTrue(building.containsFlag(Flags.FLOWER_POT));
        assertTrue(building.containsFlag(Flags.PLACE_FLOWER_POT_CONTENT));
        assertTrue(building.containsFlag(Flags.BREAK_FLOWER_POT_CONTENT));
        assertFalse(privilegeGroup("containers").containsFlag(Flags.FLOWER_POT));
    }

    @Test
    void creatureGroupsExposeTheRequiredSwitchesWithoutOverlap() {
        // Creature damage holds one explosion switch per creature source.
        assertEquals(List.of(
                Flags.MOB_TRAMPLE,
                Flags.ENDER_MAN_PICKUP_BLOCK,
                Flags.GHAST_DAMAGE,
                Flags.WITHER_BREAK_BLOCK,
                Flags.DRAGON_BREAK_BLOCK,
                Flags.SNOW_GOLEM_LEAVE_TRAIL,
                Flags.CREEPER_EXPLODE,
                Flags.ARMOR_STAND_MOB_DAMAGE,
                Flags.MOB_BREAK_CROPS,
                Flags.COPPER_GOLEM_CHEST,
                Flags.ALLAY_PICKUP_ITEM,
                Flags.BREEZE_SHOOT_WIND_CHARGE,
                Flags.BREEZE_WIND_CHARGE_INTERACT,
                Flags.SILVERFISH_INFEST_BLOCK,
                Flags.RAVAGER_BREAK_BLOCK,
                Flags.MOB_PROJECTILE,
                Flags.EVOKER_FANGS_DAMAGE,
                Flags.WARDEN_SONIC_BOOM_DAMAGE,
                Flags.GUARDIAN_LASER_DAMAGE
        ), environmentGroup("block-changes").getFlags());

        assertEquals(List.of(
                Flags.MONSTER_DAMAGE,
                Flags.MOB_DROP_ITEM
        ), environmentGroup("creature-items").getFlags());

        assertEquals(List.of(
                Flags.CUSHION_MOB_DAMAGE,
                Flags.CUSHION_ENVIRONMENT_BREAK
        ), environmentGroup("decorations").getFlags());

        // Non-creature sources only; creature explosions live in the creature damage group.
        // Entity, hanging entity and armor stand damage share one switch per source.
        assertEquals(List.of(
                Flags.TNT_EXPLODE,
                Flags.TNT_DAMAGE_ENTITY,
                Flags.ENDER_CRYSTAL_EXPLODE,
                Flags.ENDER_CRYSTAL_DAMAGE_ENTITY,
                Flags.FIREBALL_EXPLODE,
                Flags.FIREBALL_DAMAGE_ENTITY,
                Flags.BED_EXPLODE,
                Flags.BED_DAMAGE_ENTITY,
                Flags.ANCHOR_EXPLODE,
                Flags.ANCHOR_DAMAGE_ENTITY,
                Flags.FIREWORK_DAMAGE_ENTITY
        ), environmentGroup("explosions").getFlags());

        assertTrue(environmentGroup("visuals").containsFlag(Flags.PISTON_OUTSIDE));

        assertTrue(environmentGroup("spawning").containsFlag(Flags.OMINOUS_SPAWN));
        assertTrue(environmentGroup("mechanisms").containsFlag(Flags.BUTTON_PROJECTILE));
        assertTrue(environmentGroup("mechanisms").containsFlag(Flags.TARGET_PROJECTILE));
        assertFalse(environmentGroup("mechanisms").containsFlag(Flags.BREEZE_WIND_CHARGE_INTERACT),
                "the breeze interaction switch now lives with the breeze wind charge switch");
        assertTrue(environmentGroup("mechanisms").containsFlag(Flags.WIND_CHARGE_INTERACT));

        assertTrue(environmentGroup("spawning").containsFlag(Flags.MONSTER_SPAWN_EGG));
        assertTrue(environmentGroup("spawning").containsFlag(Flags.ENDER_MAN_SPAWN));
        assertTrue(environmentGroup("spawning").containsFlag(Flags.WITHER_SPAWN));
        assertTrue(environmentGroup("spawning").containsFlag(Flags.DRAGON_SPAWN));
        assertTrue(environmentGroup("movement").containsFlag(Flags.MONSTER_MOVE));
        assertTrue(environmentGroup("natural-changes").containsFlag(Flags.SNOW_ACCUMULATION));
    }

    @Test
    void mechanismAndRedstoneFlagsShareOnePlayerGroup() {
        PriFlagGroup mechanisms = privilegeGroup("mechanisms");

        assertTrue(mechanisms.containsFlag(Flags.DOOR));
        assertTrue(mechanisms.containsFlag(Flags.PRESSURE));
        assertTrue(mechanisms.containsFlag(Flags.RED_STONE_POWDER));
        assertTrue(mechanisms.containsFlag(Flags.NOTE_BLOCK));
    }

    @Test
    void defaultGroupsCoverActiveFlagsAndExcludeLegacyAliases() {
        Set<EnvFlag> environmentFlags = new LinkedHashSet<>();
        FlagGroups.defaultEnvironmentGroups().forEach(group -> environmentFlags.addAll(group.getFlags()));
        Set<PriFlag> privilegeFlags = new LinkedHashSet<>();
        FlagGroups.defaultPrivilegeGroups().forEach(group -> privilegeFlags.addAll(group.getFlags()));

        assertEquals(Set.copyOf(Flags.getActiveEnvFlags()), environmentFlags);
        assertEquals(Set.copyOf(Flags.getActivePriFlags()), privilegeFlags);
        assertFalse(environmentFlags.contains(Flags.ENDER_MAN));
        assertFalse(environmentFlags.contains(Flags.BLOCK_EXPLODE));
        assertFalse(privilegeFlags.contains(Flags.SHOOT));
        assertTrue(privilegeGroup("farming").containsFlag(Flags.CAKE));
        assertTrue(privilegeGroup("creature-care").containsFlag(Flags.TRADE));
    }

    private static EnvFlagGroup environmentGroup(String id) {
        return FlagGroups.defaultEnvironmentGroups().stream()
                .filter(group -> group.getId().equals(id))
                .findFirst()
                .orElseThrow();
    }

    private static PriFlagGroup privilegeGroup(String id) {
        return FlagGroups.defaultPrivilegeGroups().stream()
                .filter(group -> group.getId().equals(id))
                .findFirst()
                .orElseThrow();
    }
}
