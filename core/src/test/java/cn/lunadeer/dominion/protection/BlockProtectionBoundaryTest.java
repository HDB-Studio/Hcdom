package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * Border-aware checks: ice formation, liquid flow and piston movement must only act on an
 * actual crossing, not on every change inside a dominion.
 */
class BlockProtectionBoundaryTest {

    @Test
    void frostWalkerAndNaturalIceUseTheirOwnSwitches() {
        assertEquals(Flags.ICE_FORM_FROST_WALKER, BlockProtectionListener.formFlag(Material.FROSTED_ICE, true));
        assertEquals(Flags.ICE_FORM_NATURAL, BlockProtectionListener.formFlag(Material.ICE, false));
        assertEquals(Flags.ICE_FORM_NATURAL, BlockProtectionListener.formFlag(Material.FROSTED_ICE, false));
        assertEquals(Flags.SNOW_ACCUMULATION, BlockProtectionListener.formFlag(Material.SNOW, false));
        assertNull(BlockProtectionListener.formFlag(Material.STONE, false));
    }

    @Test
    void flowInsideTheSameDominionIsNotTreatedAsIncoming() {
        World world = mock(World.class);
        Block source = blockAt(world, 0, 64, 0);
        Block target = blockAt(world, 1, 64, 0);
        Block outside = blockAt(world, 200, 64, 200);
        DominionDTO dominion = dominion(1);
        CacheManager manager = mock(CacheManager.class);
        CacheManager previous = CacheManager.instance;
        CacheManager.instance = manager;
        try {
            when(manager.getDominion(source.getLocation())).thenReturn(dominion);
            when(manager.getDominion(target.getLocation())).thenReturn(dominion);
            when(manager.getDominion(outside.getLocation())).thenReturn(null);

            assertFalse(BlockProtectionListener.crossesBoundary(source, target),
                    "water moving inside its own dominion must stay allowed");
            assertTrue(BlockProtectionListener.crossesBoundary(outside, target),
                    "external water entering a dominion is an incoming flow");
            assertFalse(BlockProtectionListener.crossesBoundary(source, outside));
        } finally {
            CacheManager.instance = previous;
        }
    }

    @Test
    void pistonIsProtectedWhenEitherSideCrossesTheBorder() {
        World world = mock(World.class);
        Block inside = blockAt(world, 0, 64, 0);
        Block inside2 = blockAt(world, 2, 64, 2);
        Block outside = blockAt(world, 200, 64, 200);
        DominionDTO dominion = dominion(1);
        CacheManager manager = mock(CacheManager.class);
        CacheManager previous = CacheManager.instance;
        CacheManager.instance = manager;
        try {
            when(manager.getDominion(inside.getLocation())).thenReturn(dominion);
            when(manager.getDominion(inside2.getLocation())).thenReturn(dominion);
            when(manager.getDominion(outside.getLocation())).thenReturn(null);

            assertTrue(BlockProtectionListener.pistonCrossesBoundary(inside, outside),
                    "pushing a block out of a dominion must be protected");
            assertTrue(BlockProtectionListener.pistonCrossesBoundary(outside, inside),
                    "pulling a block into a dominion must be protected");
            assertFalse(BlockProtectionListener.pistonCrossesBoundary(inside, inside2));
        } finally {
            CacheManager.instance = previous;
        }
    }

    @Test
    void pistonHandlerChecksTheSourceWhenPushingOutOfADominion() {
        World world = mock(World.class);
        Block inside = blockAt(world, 0, 64, 0);
        Block outside = blockAt(world, 1, 64, 0);
        when(inside.getRelative(BlockFace.EAST)).thenReturn(outside);
        DominionDTO dominion = dominion(1);
        CacheManager manager = mock(CacheManager.class);
        CacheManager previous = CacheManager.instance;
        CacheManager.instance = manager;
        try {
            when(manager.getDominion(inside.getLocation())).thenReturn(dominion);
            when(manager.getDominion(outside.getLocation())).thenReturn(null);

            JavaPlugin plugin = mock(JavaPlugin.class);
            org.bukkit.Server server = mock(org.bukkit.Server.class);
            PluginManager pluginManager = mock(PluginManager.class);
            when(plugin.getServer()).thenReturn(server);
            when(server.getPluginManager()).thenReturn(pluginManager);

            BlockPistonExtendEvent event = mock(BlockPistonExtendEvent.class);
            when(event.getBlocks()).thenReturn(List.of(inside));
            when(event.getDirection()).thenReturn(BlockFace.EAST);

            try (MockedStatic<ProtectionSupport> support = mockStatic(ProtectionSupport.class)) {
                support.when(() -> ProtectionSupport.denyEnvironment(
                        eq(inside.getLocation()), eq(Flags.PISTON_OUTSIDE), eq(event))).thenReturn(true);

                new BlockProtectionListener(plugin).onPistonExtend(event);

                support.verify(() -> ProtectionSupport.denyEnvironment(
                        eq(inside.getLocation()), eq(Flags.PISTON_OUTSIDE), eq(event)));
            }
        } finally {
            CacheManager.instance = previous;
        }
    }

    private static Block blockAt(World world, int x, int y, int z) {
        Block block = mock(Block.class);
        when(block.getLocation()).thenReturn(new Location(world, x, y, z));
        return block;
    }

    private static DominionDTO dominion(int id) {
        DominionDTO dominion = mock(DominionDTO.class);
        when(dominion.getId()).thenReturn(id);
        return dominion;
    }
}
