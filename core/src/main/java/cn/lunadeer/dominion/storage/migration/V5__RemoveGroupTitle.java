package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Drops the legacy {@code using_group_title_id} column.
 * <p>
 * Group titles have been removed from the plugin, so the selected title is no longer
 * read or written. Historical selections are discarded together with the column.
 */
public class V5__RemoveGroupTitle extends AbstractJavaMigration {

    public V5__RemoveGroupTitle(DatabaseType type) {
        super(type);
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        dropTitleColumn(connection);
    }

    private void dropTitleColumn(Connection connection) throws SQLException {
        if (!tableExists(connection, "player_name")) return;
        if (!columnExists(connection, "player_name", "using_group_title_id")) return;
        execute(connection, "ALTER TABLE player_name DROP COLUMN using_group_title_id");
    }
}
