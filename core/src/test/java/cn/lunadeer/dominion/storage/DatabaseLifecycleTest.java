package cn.lunadeer.dominion.storage;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * R14: shutdown and reload must stop taking work, wait for what was accepted, and never let a
 * closed manager reopen a connection by itself.
 */
class DatabaseLifecycleTest {

    private DatabaseManager previous;

    @AfterEach
    void tearDown() {
        DatabaseManager.instance = previous;
    }

    private DatabaseManager newManager() {
        previous = DatabaseManager.instance;
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("hcdom-test"));
        return new DatabaseManager(plugin, "sqlite", "localhost", "3306", "hcdom-test", "u", "p");
    }

    @Test
    void drainingWaitsForInFlightOperations() {
        DatabaseManager manager = newManager();

        manager.beginOperation();
        assertFalse(manager.awaitQuiescence(30), "an unfinished operation must block quiescence");
        manager.endOperation();

        assertTrue(manager.awaitQuiescence(30));
    }

    @Test
    void beginDrainStopsTakingNewWorkAndCloseIsTerminal() {
        DatabaseManager manager = newManager();

        manager.beginDrain();
        assertEquals(DatabaseManager.State.DRAINING, manager.getState());

        manager.close();
        assertEquals(DatabaseManager.State.CLOSED, manager.getState());

        // A closed manager must not reopen a pool behind the shutdown path's back.
        assertThrows(IllegalStateException.class, manager::dataSource);
        assertThrows(IllegalStateException.class, manager::sqlSessionFactory);

        manager.beginDrain();
        assertEquals(DatabaseManager.State.CLOSED, manager.getState(),
                "draining must never revive a closed manager");
    }

    @Test
    void operationCounterIsBalanced() {
        DatabaseManager manager = newManager();

        manager.beginOperation();
        manager.beginOperation();
        assertEquals(2, manager.inFlightOperations());

        manager.endOperation();
        manager.endOperation();
        assertEquals(0, manager.inFlightOperations());
    }
}
