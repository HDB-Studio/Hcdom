package cn.lunadeer.dominion.handler;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.GroupDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.events.dominion.DominionCreateEvent;
import cn.lunadeer.dominion.misc.Asserts;
import cn.lunadeer.dominion.utils.Notification;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * R24: when a listener cancels an operation, the future owned by the event must still be
 * completed, and the cancelled operation must not run its side effects.
 */
class EventCancellationTest {

    @Test
    void cancelledCreateStillCompletesTheEventFuture() {
        CommandSender operator = mock(CommandSender.class);
        World world = mock(World.class);
        AtomicBoolean callbackRan = new AtomicBoolean();
        AtomicReference<DominionCreateEvent> captured = new AtomicReference<>();

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            PluginManager pluginManager = mock(PluginManager.class);
            bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
            doAnswer(invocation -> {
                DominionCreateEvent event = invocation.getArgument(0);
                captured.set(event);
                event.afterCreated(result -> callbackRan.set(true));
                event.setCancelled(true);
                return null;
            }).when(pluginManager).callEvent(any(Event.class));

            DominionProviderHandler handler = new DominionProviderHandler(mock(JavaPlugin.class));
            CompletableFuture<DominionDTO> result = handler.createDominion(
                    operator, "test", UUID.randomUUID(), world, CuboidDTO.ZERO, false);

            assertTrue(result.isDone(), "a cancelled operation must return an already settled future");
            assertNull(result.join());
            assertTrue(captured.get() != null, "the event must have been dispatched");
            assertTrue(callbackRan.get(),
                    "a listener waiting in afterCreated must be released even when the event is cancelled");
        }
    }

    @Test
    void cancelledGroupFlagChangeDoesNotRunTheOperation() throws Exception {
        CommandSender operator = mock(CommandSender.class);
        DominionDTO dominion = mock(DominionDTO.class);
        GroupDTO group = mock(GroupDTO.class);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<Asserts> asserts = mockStatic(Asserts.class);
             MockedStatic<Notification> notification = mockStatic(Notification.class)) {
            PluginManager pluginManager = mock(PluginManager.class);
            bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
            doAnswer(invocation -> {
                ((Cancellable) invocation.getArgument(0)).setCancelled(true);
                return null;
            }).when(pluginManager).callEvent(any(Event.class));

            GroupProviderHandler handler = new GroupProviderHandler(mock(JavaPlugin.class));
            CompletableFuture<GroupDTO> result = handler.setGroupFlag(operator, dominion, group, Flags.CHEST, true);

            assertNull(result.join());
            verify(group, never()).setFlagValue(any(PriFlag.class), any());
        }
    }
}
