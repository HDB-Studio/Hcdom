package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Animals;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Wither;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Verifies that a spawn reason is routed to the matching creature flag. Before this routing
 * existed the spawn flags were configurable but never enforced.
 */
class CreatureProtectionListenerTest {

    private final LivingEntity animal = mock(Animals.class);
    private final LivingEntity villager = mock(AbstractVillager.class);
    private final LivingEntity monster = mock(Monster.class);
    private final LivingEntity enderman = mock(Enderman.class);
    private final LivingEntity wither = mock(Wither.class);
    private final LivingEntity dragon = mock(EnderDragon.class);

    @Test
    void naturalSpawnUsesTheNaturalFlag() {
        assertEquals(Flags.ANIMAL_SPAWN, CreatureProtectionListener.spawnFlag(animal, "NATURAL"));
        assertEquals(Flags.VILLAGER_SPAWN, CreatureProtectionListener.spawnFlag(villager, "NATURAL"));
        assertEquals(Flags.MONSTER_SPAWN, CreatureProtectionListener.spawnFlag(monster, "NATURAL"));
    }

    @Test
    void spawnerSpawningFollowsThePerCreatureSwitch() {
        assertEquals(Flags.ANIMAL_SPAWN, CreatureProtectionListener.spawnFlag(animal, "SPAWNER"));
        assertEquals(Flags.VILLAGER_SPAWN, CreatureProtectionListener.spawnFlag(villager, "SPAWNER"));
        assertEquals(Flags.MONSTER_SPAWN, CreatureProtectionListener.spawnFlag(monster, "SPAWNER"));
        assertEquals(Flags.MONSTER_SPAWN, CreatureProtectionListener.spawnFlag(monster, "TRIAL_SPAWNER"));
    }

    @Test
    void onlySpawnerReasonsUseTheSpawnerMasterSwitch() {
        assertTrue(CreatureProtectionListener.isSpawnerReason("SPAWNER"));
        assertTrue(CreatureProtectionListener.isSpawnerReason("TRIAL_SPAWNER"));
        assertFalse(CreatureProtectionListener.isSpawnerReason("NATURAL"));
        assertFalse(CreatureProtectionListener.isSpawnerReason("SPAWNER_EGG"));
    }

    @Test
    void spawnEggUsesTheEggFlagOnlyForGuardedCreatures() {
        assertNull(CreatureProtectionListener.spawnFlag(animal, "SPAWNER_EGG"));
        assertEquals(Flags.VILLAGER_SPAWN_EGG, CreatureProtectionListener.spawnFlag(villager, "SPAWNER_EGG"));
        assertEquals(Flags.MONSTER_SPAWN_EGG, CreatureProtectionListener.spawnFlag(monster, "SPAWNER_EGG"));
    }

    @Test
    void bossesUseTheirOwnSpawnSwitchesInsteadOfMonsterSpawn() {
        assertEquals(Flags.WITHER_SPAWN, CreatureProtectionListener.spawnFlag(wither, "BUILD_WITHER"));
        assertEquals(Flags.WITHER_SPAWN, CreatureProtectionListener.spawnFlag(wither, "NATURAL"));
        assertEquals(Flags.DRAGON_SPAWN, CreatureProtectionListener.spawnFlag(dragon, "NATURAL"));
        assertEquals(Flags.DRAGON_SPAWN, CreatureProtectionListener.spawnFlag(dragon, "COMMAND"));
    }

    @Test
    void endermanSpawningIsControlledIndependently() {
        assertEquals(Flags.ENDER_MAN_SPAWN, CreatureProtectionListener.spawnFlag(enderman, "NATURAL"));
        assertEquals(Flags.ENDER_MAN_SPAWN, CreatureProtectionListener.spawnFlag(enderman, "CHUNK_GEN"));
        assertEquals(Flags.ENDER_MAN_SPAWN, CreatureProtectionListener.spawnFlag(enderman, "SPAWNER_EGG"));
        assertEquals(Flags.ENDER_MAN_SPAWN, CreatureProtectionListener.spawnFlag(enderman, "SPAWNER"));
    }

    @Test
    void villagerNaturalSpawnIsSeparateFromBreeding() {
        assertEquals(Flags.VILLAGER_SPAWN, CreatureProtectionListener.spawnFlag(villager, "NATURAL"));
        assertEquals(Flags.VILLAGER_SPAWN, CreatureProtectionListener.spawnFlag(villager, "VILLAGE_INVASION"));
        assertEquals(Flags.VILLAGER_BREED, CreatureProtectionListener.spawnFlag(villager, "BREEDING"));
    }

    @Test
    void breedingUsesTheBreedingFlag() {
        assertEquals(Flags.ANIMAL_BREED, CreatureProtectionListener.spawnFlag(animal, "BREEDING"));
        assertEquals(Flags.VILLAGER_BREED, CreatureProtectionListener.spawnFlag(villager, "BREEDING"));
    }

    @Test
    void unknownReasonsAndUnrelatedEntitiesAreIgnored() {
        assertNull(CreatureProtectionListener.spawnFlag(animal, "CUSTOM"));
        EnvFlag unknown = CreatureProtectionListener.spawnFlag(mock(LivingEntity.class), "NATURAL");
        assertNull(unknown);
    }
}
