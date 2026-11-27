package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Adds the business uniqueness constraints the schema was missing.
 * <p>
 * Old databases may already contain duplicates, so every constraint is created only after the
 * duplicate rows were counted and reported. Nothing is deleted to force a constraint through:
 * a duplicate has to be resolved by a human first.
 */
public class V8__SchemaIntegrity extends AbstractJavaMigration {

    public V8__SchemaIntegrity(DatabaseType type) {
        super(type);
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        createUniqueIfClean(connection, "dominion", "uk_dominion_name", "name");
        createUniqueIfClean(connection, "dominion_member", "uk_dominion_member_player_dom", "player_uuid, dom_id");
    }

    private void createUniqueIfClean(Connection connection, String table, String indexName, String columns)
            throws SQLException {
        if (!tableExists(connection, table) || indexExists(connection, table, indexName)) {
            return;
        }
        List<String> duplicates = findDuplicates(connection, table, columns);
        if (!duplicates.isEmpty()) {
            System.out.println("[hcdom] Skipped creating " + indexName + " on " + table
                    + ": " + duplicates.size() + " duplicate group(s) must be resolved first, e.g. "
                    + String.join(" | ", duplicates.subList(0, Math.min(5, duplicates.size()))));
            return;
        }
        execute(connection, "CREATE UNIQUE INDEX " + indexName + " ON " + table + " (" + columns + ")");
    }

    private List<String> findDuplicates(Connection connection, String table, String columns) throws SQLException {
        String sql = "SELECT " + columns + ", COUNT(*) AS duplicate_count FROM " + table
                + " GROUP BY " + columns + " HAVING COUNT(*) > 1";
        List<String> duplicates = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                StringBuilder row = new StringBuilder();
                for (String column : columns.split("\\s*,\\s*")) {
                    if (row.length() > 0) row.append('/');
                    row.append(rs.getString(column.trim()));
                }
                row.append(" x").append(rs.getInt("duplicate_count"));
                duplicates.add(row.toString());
            }
        }
        return duplicates;
    }
}
