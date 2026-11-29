package cn.lunadeer.dominion.managers;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.configuration.Limitation;
import cn.lunadeer.dominion.misc.Others;
import cn.lunadeer.dominion.utils.Misc;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.SafeLocationFinder;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class TeleportManagerTest {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void mountedPlayerCanTeleportAfterDismounting(boolean paper) {
        checkTeleport(paper, true);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void unmountedPlayerCanTeleport(boolean paper) {
        checkTeleport(paper, false);
    }

    private void checkTeleport(boolean paper, boolean mounted) {
        Player player = mock(Player.class);
        Entity vehicle = mock(Entity.class);
        Entity passenger = mock(Entity.class);
        World world = mock(World.class);
        Location target = new Location(world, 100, 65, 100);
        Location safe = new Location(world, 100.5, 65, 100.5);
        AtomicReference<Entity> currentVehicle = new AtomicReference<>(mounted ? vehicle : null);
        when(player.isInsideVehicle()).thenAnswer(invocation -> currentVehicle.get() != null);
        when(player.getVehicle()).thenAnswer(invocation -> currentVehicle.get());
        when(player.leaveVehicle()).thenAnswer(invocation -> currentVehicle.getAndSet(null) != null);
        when(player.getPassengers()).thenReturn(List.of(passenger));
        when(player.teleport(any(Location.class), any(TeleportCause.class))).thenReturn(true);
        when(player.teleportAsync(any(Location.class), any(TeleportCause.class)))
                .thenReturn(CompletableFuture.completedFuture(true));
        CompletableFuture<Chunk> chunk = new CompletableFuture<>();
        when(world.getChunkAtAsyncUrgently(any(Location.class))).thenReturn(chunk);
        Queue<Runnable> tasks = new ArrayDeque<>();

        try (MockedStatic<Misc> misc = mockStatic(Misc.class);
             MockedStatic<SafeLocationFinder> finder = mockStatic(SafeLocationFinder.class);
             MockedStatic<Scheduler> scheduler = mockStatic(Scheduler.class)) {
            misc.when(Misc::isPaper).thenReturn(paper);
            finder.when(() -> SafeLocationFinder.findNearestSafeLocation(target)).thenReturn(safe);
            scheduler.when(() -> Scheduler.runEntityTask(any(Runnable.class), any(Entity.class)))
                    .thenAnswer(invocation -> { tasks.add(invocation.getArgument(0)); return null; });
            scheduler.when(() -> Scheduler.runLocationTask(any(Runnable.class), any(Location.class)))
                    .thenAnswer(invocation -> { tasks.add(invocation.getArgument(0)); return null; });

            TeleportManager.doTeleportSafely(player, target);
            assertNull(currentVehicle.get(), "dismount must finish before teleportation");
            // Entity tasks execute on a later tick, after leaveVehicle clears getVehicle().
            while (!tasks.isEmpty()) assertDoesNotThrow(tasks.remove()::run);
            if (paper) {
                verify(player, never()).teleportAsync(any(Location.class), any(TeleportCause.class));
                chunk.complete(mock(Chunk.class));
                while (!tasks.isEmpty()) assertDoesNotThrow(tasks.remove()::run);
                verify(player).teleportAsync(safe, TeleportCause.PLUGIN);
            } else {
                verify(player).teleport(safe, TeleportCause.PLUGIN);
            }
            verify(player).removePassenger(passenger);
            verify(player, times(mounted ? 1 : 0)).leaveVehicle();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void unsafeTargetIsNeverUsedAsFallback(boolean paper) {
        Player player = mock(Player.class);
        World world = mock(World.class);
        Location target = new Location(world, 100, 65, 100);
        when(player.getPassengers()).thenReturn(List.of());
        CompletableFuture<Chunk> chunk = new CompletableFuture<>();
        when(world.getChunkAtAsyncUrgently(any(Location.class))).thenReturn(chunk);
        Queue<Runnable> tasks = new ArrayDeque<>();

        try (MockedStatic<Misc> misc = mockStatic(Misc.class);
             MockedStatic<SafeLocationFinder> finder = mockStatic(SafeLocationFinder.class);
             MockedStatic<Notification> notification = mockStatic(Notification.class);
             MockedStatic<Scheduler> scheduler = mockStatic(Scheduler.class)) {
            misc.when(Misc::isPaper).thenReturn(paper);
            // No standable spot anywhere near the target.
            finder.when(() -> SafeLocationFinder.findNearestSafeLocation(target)).thenReturn(null);
            scheduler.when(() -> Scheduler.runEntityTask(any(Runnable.class), any(Entity.class)))
                    .thenAnswer(invocation -> { tasks.add(invocation.getArgument(0)); return null; });
            scheduler.when(() -> Scheduler.runLocationTask(any(Runnable.class), any(Location.class)))
                    .thenAnswer(invocation -> { tasks.add(invocation.getArgument(0)); return null; });

            TeleportManager.doTeleportSafely(player, target);
            if (paper) {
                chunk.complete(mock(Chunk.class));
            }
            while (!tasks.isEmpty()) assertDoesNotThrow(tasks.remove()::run);

            verify(player, never()).teleport(any(Location.class), any(TeleportCause.class));
            verify(player, never()).teleportAsync(any(Location.class), any(TeleportCause.class));
        }
    }

    @Test
    void revalidateRejectsADeletedDominion() {
        Player player = mock(Player.class);
        CacheManager manager = mock(CacheManager.class);
        CacheManager previous = CacheManager.instance;
        CacheManager.instance = manager;
        try (MockedStatic<Notification> notification = mockStatic(Notification.class)) {
            when(manager.getDominion(7)).thenReturn(null);

            assertNull(TeleportManager.revalidate(player, 7),
                    "a dominion deleted during the delay must abort the teleport");
        } finally {
            CacheManager.instance = previous;
        }
    }

    @Test
    void revalidateRejectsARevokedTeleportPermission() {
        Player player = mock(Player.class);
        DominionDTO dominion = mock(DominionDTO.class);
        when(dominion.getServerId()).thenReturn(1);
        CacheManager manager = mock(CacheManager.class);
        CacheManager previousInstance = CacheManager.instance;
        CacheManager.instance = manager;
        int previousServerId = Configuration.multiServer.serverId;
        Configuration.multiServer.serverId = 1;
        Limitation limitation = new Limitation();
        limitation.teleportation.enable = true;

        try (MockedStatic<Configuration> configuration = mockStatic(Configuration.class);
             MockedStatic<Others> others = mockStatic(Others.class)) {
            when(manager.getDominion(7)).thenReturn(dominion);
            configuration.when(() -> Configuration.getPlayerLimitation(player)).thenReturn(limitation);
            others.when(() -> Others.checkPrivilegeFlag(eq(dominion), eq(Flags.TELEPORT), eq(player), isNull()))
                    .thenReturn(false);

            assertNull(TeleportManager.revalidate(player, 7),
                    "a permission revoked during the delay must abort the teleport");
            others.verify(() -> Others.checkPrivilegeFlag(eq(dominion), eq(Flags.TELEPORT), eq(player), isNull()));
        } finally {
            CacheManager.instance = previousInstance;
            Configuration.multiServer.serverId = previousServerId;
        }
    }

    @Test
    void revalidateReturnsTheCurrentDominionWhenStillAllowed() {
        Player player = mock(Player.class);
        DominionDTO dominion = mock(DominionDTO.class);
        when(dominion.getServerId()).thenReturn(1);
        CacheManager manager = mock(CacheManager.class);
        CacheManager previousInstance = CacheManager.instance;
        CacheManager.instance = manager;
        int previousServerId = Configuration.multiServer.serverId;
        Configuration.multiServer.serverId = 1;
        Limitation limitation = new Limitation();
        limitation.teleportation.enable = true;

        try (MockedStatic<Configuration> configuration = mockStatic(Configuration.class);
             MockedStatic<Others> others = mockStatic(Others.class)) {
            when(manager.getDominion(7)).thenReturn(dominion);
            configuration.when(() -> Configuration.getPlayerLimitation(player)).thenReturn(limitation);
            others.when(() -> Others.checkPrivilegeFlag(eq(dominion), eq(Flags.TELEPORT), eq(player), isNull()))
                    .thenReturn(true);

            assertSame(dominion, TeleportManager.revalidate(player, 7),
                    "the freshly read dominion must be used, not the captured snapshot");
        } finally {
            CacheManager.instance = previousInstance;
            Configuration.multiServer.serverId = previousServerId;
        }
    }

    @Test
    void disabledTeleportSwitchIsTreatedAsAllowed() {
        Player player = mock(Player.class);
        DominionDTO dominion = mock(DominionDTO.class);
        when(dominion.getServerId()).thenReturn(1);
        CacheManager manager = mock(CacheManager.class);
        CacheManager previousInstance = CacheManager.instance;
        CacheManager.instance = manager;
        int previousServerId = Configuration.multiServer.serverId;
        Configuration.multiServer.serverId = 1;
        boolean previousEnable = Flags.TELEPORT.getEnable();
        Flags.TELEPORT.setEnable(false);
        Limitation limitation = new Limitation();
        limitation.teleportation.enable = true;

        try (MockedStatic<Configuration> configuration = mockStatic(Configuration.class);
             MockedStatic<Others> others = mockStatic(Others.class)) {
            when(manager.getDominion(7)).thenReturn(dominion);
            configuration.when(() -> Configuration.getPlayerLimitation(player)).thenReturn(limitation);
            others.when(() -> Others.checkPrivilegeFlag(eq(dominion), eq(Flags.TELEPORT), eq(player), isNull()))
                    .thenReturn(true);

            assertSame(dominion, TeleportManager.revalidate(player, 7),
                    "a hidden switch must not hard-reject teleportation");
        } finally {
            Flags.TELEPORT.setEnable(previousEnable);
            CacheManager.instance = previousInstance;
            Configuration.multiServer.serverId = previousServerId;
        }
    }

    @Test
    void crossServerRequestsExpireInsteadOfFiringOnALaterLogin() {
        long now = 1_000_000_000L;

        assertFalse(TeleportManager.isRequestExpired(now, now));
        assertFalse(TeleportManager.isRequestExpired(now - TeleportManager.REQUEST_TTL_MILLIS, now));
        assertTrue(TeleportManager.isRequestExpired(now - TeleportManager.REQUEST_TTL_MILLIS - 1, now));
        assertTrue(TeleportManager.isRequestExpired(0L, now),
                "rows written before the expiry column existed must count as expired");
    }
}
