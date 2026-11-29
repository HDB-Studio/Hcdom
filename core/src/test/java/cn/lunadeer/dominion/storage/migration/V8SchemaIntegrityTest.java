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
 * R26: the uniqueness constraints must never delete data to force themselves through, and must
 * be reported instead when history already contains duplicates.
 */
class V8SchemaIntegrityTest {

    private Connection connection;
    private Context context;

    @BeforeEach
    void setUp() throws Exception {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        context = mock(Context.class);
        when(context.getConnection()).thenReturn(connection);
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE dominion (id INTEGER PRIMARY KEY, name TEXT)");
            statement.execute("CREATE TABLE dominion_member (id INTEGER PRIMARY KEY, player_uuid TEXT, dom_id INTEGER)");
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        connection.close();
    }

    @Test
    void createsBothConstraintsOnCleanData() throws Exception {
        new V8__SchemaIntegrity(DatabaseType.SQLITE).migrate(context);

        assertTrue(indexExists("uk_dominion_name"), "dominion name must be unique");
        assertTrue(indexExists("uk_dominion_member_player_dom"), "a player may join each dominion once");
    }

    @Test
    void migratingTwiceIsIdempotent() throws Exception {
        new V8__SchemaIntegrity(DatabaseType.SQLITE).migrate(context);
        new V8__SchemaIntegrity(DatabaseType.SQLITE).migrate(context);

        assertTrue(indexExists("uk_dominion_name"));
    }

    @Test
    void duplicateNamesSkipTheConstraintAndKeepEveryRow() throws Exception {
        insertDominion("dup");
        insertDominion("dup");

        new V8__SchemaIntegrity(DatabaseType.SQLITE).migrate(context);

        assertFalse(indexExists("uk_dominion_name"),
                "a constraint must not be forced onto existing duplicates");
        assertEquals(2, count("SELECT COUNT(*) FROM dominion"),
                "no row may be deleted to make the constraint possible");
        assertTrue(indexExists("uk_dominion_member_player_dom"),
                "an unrelated table must still be constrained");
    }

    @Test
    void skippedConstraintIsCreatedOnceTheDuplicatesAreCleaned() throws Exception {
        insertDominion("dup");
        insertDominion("dup");
        new V8__SchemaIntegrity(DatabaseType.SQLITE).migrate(context);
        assertFalse(indexExists("uk_dominion_name"));

        try (Statement statement = connection.createStatement()) {
            statement.execute("DELETE FROM dominion WHERE id = (SELECT MAX(id) FROM dominion)");
        }
        new V8__SchemaIntegrity(DatabaseType.SQLITE).migrate(context);

        assertTrue(indexExists("uk_dominion_name"),
                "the check must run again after the operator cleaned the data");
    }

    @Test
    void duplicateMembershipsSkipTheConstraint() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO dominion_member (player_uuid, dom_id) VALUES ('u1', 1)");
            statement.execute("INSERT INTO dominion_member (player_uuid, dom_id) VALUES ('u1', 1)");
        }

        new V8__SchemaIntegrity(DatabaseType.SQLITE).migrate(context);

        assertFalse(indexExists("uk_dominion_member_player_dom"));
        assertEquals(2, count("SELECT COUNT(*) FROM dominion_member"));
    }

    @Test
    void nullRowsDoNotBlockTheConstraint() throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO dominion_member (player_uuid, dom_id) VALUES (NULL, 1)");
            statement.execute("INSERT INTO dominion_member (player_uuid, dom_id) VALUES (NULL, 1)");
        }

        new V8__SchemaIntegrity(DatabaseType.SQLITE).migrate(context);

        assertTrue(indexExists("uk_dominion_member_player_dom"),
                "a unique index allows many NULL rows, so they are not duplicates");
    }

    @Test
    void constraintRejectsANewDuplicateOnceCreated() throws Exception {
        new V8__SchemaIntegrity(DatabaseType.SQLITE).migrate(context);
        insertDominion("unique-name");

        boolean rejected = false;
        try {
            insertDominion("unique-name");
        } catch (SQLException expected) {
            rejected = true;
        }
        assertTrue(rejected, "the database must reject a duplicate claim");
    }

    private void insertDominion(String name) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO dominion (name) VALUES ('" + name + "')");
        }
    }

    private boolean indexExists(String indexName) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("PRAGMA index_list(dominion)")) {
            while (rs.next()) {
                if (indexName.equalsIgnoreCase(rs.getString("name"))) return true;
            }
        }
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("PRAGMA index_list(dominion_member)")) {
            while (rs.next()) {
                if (indexName.equalsIgnoreCase(rs.getString("name"))) return true;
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
