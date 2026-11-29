package cn.lunadeer.dominion.managers;

import cn.lunadeer.dominion.storage.DatabaseSchema;
import cn.lunadeer.dominion.storage.DatabaseType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseBackupConflictKeyTest {

    @Test
    void everyExportedTableDeclaresAPrimaryKey() {
        for (String table : DatabaseBackupManager.EXPORT_TABLES) {
            assertNotNull(DatabaseSchema.PRIMARY_KEYS.get(table), table);
        }
    }

    @Test
    void exportListOnlyContainsSchemaTables() {
        for (String table : DatabaseBackupManager.EXPORT_TABLES) {
            assertTrue(DatabaseSchema.TABLES.contains(table),
                    table + " is exported but not declared in DatabaseSchema.TABLES");
        }
    }

    @Test
    void transientCacheTablesAreNotExported() {
        assertFalse(DatabaseBackupManager.EXPORT_TABLES.contains(DatabaseSchema.CACHE_UPDATE_LOG));
        assertFalse(DatabaseBackupManager.EXPORT_TABLES.contains(DatabaseSchema.CACHE_UPDATE_ACK));
    }

    @Test
    void conflictClauseUsesTheRealPrimaryKey() {
        String economy = DatabaseBackupManager.insertIgnoreSql("economy_operation",
                List.of("operation_id", "kind"), DatabaseSchema.primaryKey("economy_operation"),
                DatabaseType.SQLITE);
        assertTrue(economy.endsWith("ON CONFLICT(operation_id) DO NOTHING"), economy);

        String teleport = DatabaseBackupManager.insertIgnoreSql("tp_cache",
                List.of("uuid", "dom_id"), DatabaseSchema.primaryKey("tp_cache"),
                DatabaseType.SQLITE);
        assertTrue(teleport.endsWith("ON CONFLICT(uuid) DO NOTHING"), teleport);
    }
}
