package cn.lunadeer.dominion.storage;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    @TempDir
    Path directory;

    @AfterEach
    void tearDown() {
        DatabaseManager.instance = previous;
    }

    private DatabaseManager newManager() {
        previous = DatabaseManager.instance;
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("hcdom-test"));
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        return new DatabaseManager(plugin, "sqlite", "localhost", "3306", "hcdom-test", "u", "p");
    }

    @Test
    void reconnectCreatesThePoolOnFirstStartup() {
        DatabaseManager manager = newManager();

        manager.reconnect();

        assertEquals(DatabaseManager.State.RUNNING, manager.getState());
        assertNotNull(manager.dataSource(),
                "the first reconnect must create the pool instead of assuming one exists");
        manager.close();
        assertEquals(DatabaseManager.State.CLOSED, manager.getState());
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

        assertTrue(manager.beginOperation());
        assertTrue(manager.beginOperation());
        assertEquals(2, manager.inFlightOperations());

        manager.endOperation();
        manager.endOperation();
        assertEquals(0, manager.inFlightOperations());
    }

    @Test
    void closedManagerRefusesNewOperations() {
        DatabaseManager manager = newManager();

        manager.close();

        assertFalse(manager.beginOperation(), "a closed manager must not accept new work");
        assertEquals(0, manager.inFlightOperations());
    }

    @Test
    void closeWaitsWithoutClosingThePoolUnderAnAcceptedOperation() throws Exception {
        DatabaseManager manager = newManager();
        assertTrue(manager.beginOperation());

        Thread closer = new Thread(manager::close);
        closer.start();
        Thread.sleep(80);

        assertEquals(DatabaseManager.State.DRAINING, manager.getState(),
                "close must drain before marking the database closed");
        manager.endOperation();
        closer.join(5000);
        assertEquals(DatabaseManager.State.CLOSED, manager.getState());
        assertEquals(0, manager.inFlightOperations());
    }

    @Test
    void reconnectDoesNotReviveADrainingManager() {
        DatabaseManager manager = newManager();
        manager.beginDrain();

        manager.reconnect();

        assertEquals(DatabaseManager.State.DRAINING, manager.getState());
        manager.close();
        assertEquals(DatabaseManager.State.CLOSED, manager.getState());
    }
}
