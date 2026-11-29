package cn.lunadeer.dominion.storage;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the SQL table whitelist: every repository table must stay resolvable, while unknown
 * names and malformed identifiers must still be rejected.
 */
class DatabaseSchemaTablesTest {

    @Test
    void economyOperationIsWhitelisted() {
        assertEquals("economy_operation", DatabaseSchema.table(DatabaseSchema.ECONOMY_OPERATION));
    }

    @Test
    void whitelistCoversEveryBusinessTable() {
        List<String> tables = List.of(
                DatabaseSchema.PLAYER_NAME,
                DatabaseSchema.DOMINION,
                DatabaseSchema.MEMBER,
                DatabaseSchema.GROUP,
                DatabaseSchema.TEMPLATE,
                DatabaseSchema.SERVER_INFO,
                DatabaseSchema.TP_CACHE,
                DatabaseSchema.ECONOMY_OPERATION,
                DatabaseSchema.CACHE_UPDATE_LOG,
                DatabaseSchema.CACHE_UPDATE_ACK
        );
        assertEquals(List.copyOf(DatabaseSchema.TABLES).size(), tables.size());
        for (String table : tables) {
            assertTrue(DatabaseSchema.TABLES.contains(table), table);
            assertEquals(table, DatabaseSchema.table(table));
        }
    }

    @Test
    void unknownTablesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> DatabaseSchema.table("unknown_table"));
    }

    @Test
    void malformedIdentifiersAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> DatabaseSchema.identifier("dominion; DROP TABLE dominion"));
        assertThrows(IllegalArgumentException.class, () -> DatabaseSchema.identifier("1dominion"));
        assertThrows(IllegalArgumentException.class, () -> DatabaseSchema.identifier(null));
    }
}
