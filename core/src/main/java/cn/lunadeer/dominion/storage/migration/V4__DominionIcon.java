package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Adds the {@code icon} column that stores the custom dominion icon.
 */
public class V4__DominionIcon extends AbstractJavaMigration {

    public V4__DominionIcon(DatabaseType type) {
        super(type);
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        addIconColumn(connection);
    }

    private void addIconColumn(Connection connection) throws SQLException {
        if (!tableExists(connection, "dominion")) return;
        addColumnIfMissing(connection, "dominion", "icon " + iconType());
    }

    private String iconType() {
        return type.isMySqlFamily() ? "LONGTEXT" : "TEXT";
    }
}
