package cn.lunadeer.dominion.storage;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

/**
 * A split-flag migration that died between "add column" and "copy values" must be completed on
 * the next startup instead of being skipped forever.
 */
class FlagReconcilerBackfillTest {

    @TempDir
    Path tempDir;

    @Test
    void interruptedSplitMigrationIsBackfilledOnTheNextRun() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + tempDir.resolve("backfill.db"));
        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE dominion (id INTEGER PRIMARY KEY, "
                    + "trample BOOLEAN NOT NULL DEFAULT 1, mob_trample BOOLEAN NOT NULL DEFAULT 1)");
            statement.execute("INSERT INTO dominion (id, trample) VALUES (1, 0)");
        }

        reconcile(dataSource);

        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT mob_trample FROM dominion WHERE id = 1")) {
            assertTrue(rs.next());
            assertFalse(rs.getBoolean("mob_trample"),
                    "the legacy value must be copied into the already existing column");
        }
    }

    @Test
    void alreadyMatchingRowsAreNotReportedAsChanged() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + tempDir.resolve("matching.db"));
        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE dominion (id INTEGER PRIMARY KEY, "
                    + "trample BOOLEAN NOT NULL DEFAULT 1, mob_trample BOOLEAN NOT NULL DEFAULT 1)");
            statement.execute("INSERT INTO dominion (id, trample, mob_trample) VALUES (1, 1, 1)");
        }

        try (var registry = mockStatic(Flags.class, CALLS_REAL_METHODS)) {
            stubFlags(registry);
            FlagReconciler.SyncResult result = new FlagReconciler(dataSource, DatabaseType.SQLITE).reconcile();
            org.junit.jupiter.api.Assertions.assertEquals(0, result.changedEntries());
        }
    }

    @Test
    void operatorChangesSurviveLaterReconciles() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + tempDir.resolve("no-rollback.db"));
        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE dominion (id INTEGER PRIMARY KEY, "
                    + "trample BOOLEAN NOT NULL DEFAULT 1, mob_trample BOOLEAN NOT NULL DEFAULT 1)");
            statement.execute("INSERT INTO dominion (id, trample, mob_trample) VALUES (1, 1, 1)");
        }

        reconcile(dataSource);

        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("UPDATE dominion SET mob_trample = 0 WHERE id = 1");
        }

        try (var registry = mockStatic(Flags.class, CALLS_REAL_METHODS)) {
            stubFlags(registry);
            FlagReconciler.SyncResult result = new FlagReconciler(dataSource, DatabaseType.SQLITE).reconcile();
            org.junit.jupiter.api.Assertions.assertEquals(0, result.changedEntries());
        }
        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT mob_trample FROM dominion WHERE id = 1")) {
            assertTrue(rs.next());
            assertFalse(rs.getBoolean("mob_trample"),
                    "an operator change must never be reverted to the legacy column");
        }
    }

    @Test
    void burnEntitySplitDoesNotRevertOperatorChanges() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + tempDir.resolve("burn-no-rollback.db"));
        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE dominion (id INTEGER PRIMARY KEY, "
                    + "burn_entity BOOLEAN NOT NULL DEFAULT 1, "
                    + "burn_entity_fire BOOLEAN NOT NULL DEFAULT 0)");
            statement.execute("INSERT INTO dominion (id, burn_entity, burn_entity_fire) VALUES (1, 1, 1)");
        }

        try (var registry = mockStatic(Flags.class, CALLS_REAL_METHODS)) {
            registry.when(Flags::getActiveFlags).thenReturn(List.of(Flags.BURN_ENTITY_FIRE));
            registry.when(Flags::getActiveEnvFlags).thenReturn(List.of(Flags.BURN_ENTITY_FIRE));
            registry.when(Flags::getActivePriFlags).thenReturn(List.of());
            new FlagReconciler(dataSource, DatabaseType.SQLITE).reconcile();
        }

        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("UPDATE dominion SET burn_entity_fire = 0 WHERE id = 1");
        }

        try (var registry = mockStatic(Flags.class, CALLS_REAL_METHODS)) {
            registry.when(Flags::getActiveFlags).thenReturn(List.of(Flags.BURN_ENTITY_FIRE));
            registry.when(Flags::getActiveEnvFlags).thenReturn(List.of(Flags.BURN_ENTITY_FIRE));
            registry.when(Flags::getActivePriFlags).thenReturn(List.of());
            new FlagReconciler(dataSource, DatabaseType.SQLITE).reconcile();
        }
        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(
                     "SELECT burn_entity_fire FROM dominion WHERE id = 1")) {
            assertTrue(rs.next());
            assertFalse(rs.getBoolean("burn_entity_fire"));
        }
    }

    private static void reconcile(SQLiteDataSource dataSource) {
        try (var registry = mockStatic(Flags.class, CALLS_REAL_METHODS)) {
            stubFlags(registry);
            new FlagReconciler(dataSource, DatabaseType.SQLITE).reconcile();
        }
    }

    private static void stubFlags(org.mockito.MockedStatic<Flags> registry) {
        registry.when(Flags::getActiveFlags).thenReturn(List.of(Flags.MOB_TRAMPLE));
        registry.when(Flags::getActiveEnvFlags).thenReturn(List.of(Flags.MOB_TRAMPLE));
        registry.when(Flags::getActivePriFlags).thenReturn(List.of());
    }
}
