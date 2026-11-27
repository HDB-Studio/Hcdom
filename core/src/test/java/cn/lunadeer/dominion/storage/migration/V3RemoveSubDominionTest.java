package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * R21: dropping the sub-dominion column must keep the former hierarchy auditable instead of
 * silently discarding it.
 */
class V3RemoveSubDominionTest {

    private Connection connection;
    private Context context;

    @BeforeEach
    void setUp() throws Exception {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        context = mock(Context.class);
        when(context.getConnection()).thenReturn(connection);
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE dominion (id INTEGER PRIMARY KEY, name TEXT, parent_dom_id INTEGER)");
            statement.execute("INSERT INTO dominion (id, name, parent_dom_id) VALUES (1, 'parent', -1)");
            statement.execute("INSERT INTO dominion (id, name, parent_dom_id) VALUES (2, 'child-a', 1)");
            statement.execute("INSERT INTO dominion (id, name, parent_dom_id) VALUES (3, 'child-b', 1)");
            statement.execute("INSERT INTO dominion (id, name, parent_dom_id) VALUES (4, 'flat', -1)");
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        connection.close();
    }

    @Test
    void copiesNestingRelationsBeforeDroppingTheColumn() throws Exception {
        new V3__RemoveSubDominion(DatabaseType.SQLITE).migrate(context);

        assertEquals(2, count("SELECT COUNT(*) FROM dominion_parent_backup"),
                "only dominions that actually had a parent are backed up");
        assertEquals(1, parentOf(2));
        assertEquals(1, parentOf(3));
    }

    @Test
    void dropsTheParentColumnAndKeepsEveryDominion() throws Exception {
        new V3__RemoveSubDominion(DatabaseType.SQLITE).migrate(context);

        assertFalse(columnExists("parent_dom_id"), "the legacy column must be gone");
        assertEquals(4, count("SELECT COUNT(*) FROM dominion"), "no dominion may be deleted");
    }

    @Test
    void runningTwiceKeepsTheBackupIntact() throws Exception {
        new V3__RemoveSubDominion(DatabaseType.SQLITE).migrate(context);
        new V3__RemoveSubDominion(DatabaseType.SQLITE).migrate(context);

        assertEquals(2, count("SELECT COUNT(*) FROM dominion_parent_backup"));
    }

    private int parentOf(int dominionId) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(
                     "SELECT parent_dom_id FROM dominion_parent_backup WHERE id = " + dominionId)) {
            return rs.next() ? rs.getInt(1) : -1;
        }
    }

    private boolean columnExists(String column) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("PRAGMA table_info(dominion)")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) return true;
            }
        }
        return false;
    }

    private int count(String sql) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
