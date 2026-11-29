package cn.lunadeer.dominion.protection;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The ghast branch switch must follow the shooter, not the shared {@code LargeFireball} type.
 */
class ProtectionSupportTest {

    @Test
    void ghastShotFireballIsRecognized() {
        Fireball fireball = mock(Fireball.class);
        when(fireball.getShooter()).thenReturn(mock(Ghast.class));

        assertTrue(ProtectionSupport.isGhastFireball(fireball));
    }

    @Test
    void playerShotFireballIsNotAGhastSource() {
        Fireball fireball = mock(Fireball.class);
        when(fireball.getShooter()).thenReturn(mock(Player.class));

        assertFalse(ProtectionSupport.isGhastFireball(fireball));
    }

    @Test
    void nonFireballAndNullSourcesAreIgnored() {
        assertFalse(ProtectionSupport.isGhastFireball(mock(Entity.class)));
        assertFalse(ProtectionSupport.isGhastFireball(null));
    }
}
