package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Drops the legacy {@code parent_dom_id} column.
 * <p>
 * Sub-dominions have been removed from the plugin, so every dominion is now a top-level
 * dominion and the parent column is no longer read or written. The nesting relations are copied
 * into {@code dominion_parent_backup} first so the original hierarchy stays auditable after the
 * column is gone; nested ranges that now overlap are reported by the unique/overlap checks.
 */
public class V3__RemoveSubDominion extends AbstractJavaMigration {

    public V3__RemoveSubDominion(DatabaseType type) {
        super(type);
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        backupParentColumn(connection);
        dropParentColumn(connection);
    }

    private void backupParentColumn(Connection connection) throws SQLException {
        if (!tableExists(connection, "dominion")) return;
        if (!columnExists(connection, "dominion", "parent_dom_id")) return;
        execute(connection, "CREATE TABLE IF NOT EXISTS dominion_parent_backup (" +
                "id INT NOT NULL, " +
                "parent_dom_id INT NOT NULL, " +
                "backed_up_at " + timestamp() + " NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                "PRIMARY KEY (id)" +
                ")");
        execute(connection, "INSERT INTO dominion_parent_backup (id, parent_dom_id) " +
                "SELECT id, parent_dom_id FROM dominion WHERE parent_dom_id IS NOT NULL AND parent_dom_id >= 0");
        int count = countNestedDominions(connection);
        if (count > 0) {
            System.out.println("[hcdom] Backed up " + count + " sub-dominion relation(s) to "
                    + "dominion_parent_backup before dropping parent_dom_id. Their former nested "
                    + "ranges are now flat and may overlap; review the backup table if ownership "
                    + "of those areas matters.");
        }
    }

    private int countNestedDominions(Connection connection) throws SQLException {
        try (java.sql.Statement statement = connection.createStatement();
             java.sql.ResultSet rs = statement.executeQuery(
                     "SELECT COUNT(*) FROM dominion WHERE parent_dom_id IS NOT NULL AND parent_dom_id >= 0")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private void dropParentColumn(Connection connection) throws SQLException {
        if (!tableExists(connection, "dominion")) return;
        if (!columnExists(connection, "dominion", "parent_dom_id")) return;
        execute(connection, "ALTER TABLE dominion DROP COLUMN parent_dom_id");
    }
}
