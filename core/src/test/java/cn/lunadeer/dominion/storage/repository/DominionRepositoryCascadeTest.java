package cn.lunadeer.dominion.storage.repository;

import cn.lunadeer.dominion.storage.DatabaseManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * R26: deleting a dominion must not leave members, groups or teleport requests pointing at a
 * row that no longer exists.
 */
class DominionRepositoryCascadeTest {

    @TempDir
    Path tempDir;

    private DatabaseManager previous;
    private DatabaseManager manager;

    @BeforeEach
    void setUp() throws Exception {
        previous = DatabaseManager.instance;
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("hcdom-cascade-test"));
        manager = new DatabaseManager(plugin, "sqlite", "localhost", "3306", "cascade", "u", "p");
        manager.reconnect();

        try (Connection connection = manager.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE dominion (id INTEGER PRIMARY KEY, name TEXT)");
            statement.execute("CREATE TABLE dominion_member (id INTEGER PRIMARY KEY, player_uuid TEXT, dom_id INTEGER)");
            statement.execute("CREATE TABLE dominion_group (id INTEGER PRIMARY KEY, dom_id INTEGER)");
            statement.execute("CREATE TABLE tp_cache (uuid TEXT, dom_id INTEGER)");
            statement.execute("INSERT INTO dominion (id, name) VALUES (1, 'gone'), (2, 'kept')");
            statement.execute("INSERT INTO dominion_member (player_uuid, dom_id) VALUES ('a', 1), ('b', 2)");
            statement.execute("INSERT INTO dominion_group (dom_id) VALUES (1), (2)");
            statement.execute("INSERT INTO tp_cache (uuid, dom_id) VALUES ('t1', 1), ('t2', 2)");
        }
    }

    @AfterEach
    void tearDown() {
        manager.close();
        DatabaseManager.instance = previous;
    }

    @Test
    void deleteRemovesMembersGroupsAndTeleportRequestsTogether() throws Exception {
        int removed = DominionRepository.deleteById(1);
        assertEquals(1, removed);

        assertEquals(0, count("SELECT COUNT(*) FROM dominion WHERE id = 1"));
        assertEquals(0, count("SELECT COUNT(*) FROM dominion_member WHERE dom_id = 1"),
                "members of a deleted dominion would be orphaned otherwise");
        assertEquals(0, count("SELECT COUNT(*) FROM dominion_group WHERE dom_id = 1"));
        assertEquals(0, count("SELECT COUNT(*) FROM tp_cache WHERE dom_id = 1"));
    }

    @Test
    void deleteKeepsTheRowsOfOtherDominions() throws Exception {
        DominionRepository.deleteById(1);

        assertEquals(1, count("SELECT COUNT(*) FROM dominion WHERE id = 2"));
        assertEquals(1, count("SELECT COUNT(*) FROM dominion_member WHERE dom_id = 2"));
        assertEquals(1, count("SELECT COUNT(*) FROM dominion_group WHERE dom_id = 2"));
        assertEquals(1, count("SELECT COUNT(*) FROM tp_cache WHERE dom_id = 2"));
    }

    @Test
    void deletingAnAlreadyGoneDominionChangesNothing() throws Exception {
        assertEquals(0, DominionRepository.deleteById(999));

        assertEquals(2, count("SELECT COUNT(*) FROM dominion"));
        assertEquals(2, count("SELECT COUNT(*) FROM dominion_member"));
    }

    private int count(String sql) throws SQLException {
        try (Connection connection = manager.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
