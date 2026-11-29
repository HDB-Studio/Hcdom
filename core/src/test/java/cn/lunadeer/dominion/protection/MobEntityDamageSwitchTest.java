package cn.lunadeer.dominion.protection;

import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Display;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Guards the single "mob entity damage" switch: non-player creatures and their projectiles
 * damage armor stands, hanging entities, displays and vehicles through one permission.
 */
class MobEntityDamageSwitchTest {

    @Test
    void decorativeEntitiesAndVehiclesAreProtected() {
        assertTrue(EntityProtectionListener.isProtectedDecoration(mock(ArmorStand.class)));
        assertTrue(EntityProtectionListener.isProtectedDecoration(mock(ItemFrame.class)));
        assertTrue(EntityProtectionListener.isProtectedDecoration(mock(Display.class)));
        assertTrue(EntityProtectionListener.isProtectedDecoration(mock(Boat.class)));
        assertFalse(EntityProtectionListener.isProtectedDecoration(mock(Zombie.class)));
    }

    @Test
    void creaturesAndTheirProjectilesUseTheSwitch() {
        assertTrue(EntityProtectionListener.isCreatureDamageSource(mock(Zombie.class)));
        assertTrue(EntityProtectionListener.isCreatureDamageSource(mock(EvokerFangs.class)));

        Arrow skeletonArrow = mock(Arrow.class);
        when(skeletonArrow.getShooter()).thenReturn(mock(Zombie.class));
        assertTrue(EntityProtectionListener.isCreatureDamageSource(skeletonArrow));

        Arrow dispenserArrow = mock(Arrow.class);
        when(dispenserArrow.getShooter()).thenReturn(null);
        assertTrue(EntityProtectionListener.isCreatureDamageSource(dispenserArrow));
    }

    @Test
    void playersAndDedicatedExplosivesAreExcluded() {
        assertFalse(EntityProtectionListener.isCreatureDamageSource(mock(Player.class)));

        Arrow playerArrow = mock(Arrow.class);
        when(playerArrow.getShooter()).thenReturn(mock(Player.class));
        assertFalse(EntityProtectionListener.isCreatureDamageSource(playerArrow));

        assertFalse(EntityProtectionListener.isCreatureDamageSource(mock(TNTPrimed.class)));
        assertFalse(EntityProtectionListener.isCreatureDamageSource(null));
    }
}
