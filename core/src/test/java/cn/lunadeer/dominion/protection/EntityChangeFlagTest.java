package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityChangeFlagTest {

    @Test
    void cropMaterialsAreRecognized() {
        assertTrue(BlockProtectionListener.isCrop(Material.WHEAT));
        assertTrue(BlockProtectionListener.isCrop(Material.CARROTS));
        assertTrue(BlockProtectionListener.isCrop(Material.POTATOES));
        assertTrue(BlockProtectionListener.isCrop(Material.BEETROOTS));
        assertFalse(BlockProtectionListener.isCrop(Material.STONE));
    }

    @Test
    void ravagerAndSilverfishKeepTheirOwnSwitches() {
        assertEquals(Flags.RAVAGER_BREAK_BLOCK,
                BlockProtectionListener.creatureBlockChangeFlag("RAVAGER", Material.WHEAT));
        assertEquals(Flags.SILVERFISH_INFEST_BLOCK,
                BlockProtectionListener.creatureBlockChangeFlag("SILVERFISH", Material.STONE));
    }

    @Test
    void otherCreaturesBreakingCropsUseTheGenericSwitch() {
        assertEquals(Flags.MOB_BREAK_CROPS,
                BlockProtectionListener.creatureBlockChangeFlag("RABBIT", Material.CARROTS));
        assertNull(BlockProtectionListener.creatureBlockChangeFlag("RABBIT", Material.STONE));
        assertNull(BlockProtectionListener.creatureBlockChangeFlag("PLAYER", Material.WHEAT));
    }
}
