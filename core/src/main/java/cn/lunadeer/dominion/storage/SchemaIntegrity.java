package cn.lunadeer.dominion.storage;

import cn.lunadeer.dominion.utils.XLogger;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

/**
 * Business uniqueness constraints that old databases may still lack.
 * <p>
 * Duplicates are never deleted automatically. When duplicates exist the index is skipped with
 * a warning, and the check runs again on every startup so the index is created as soon as an
 * operator has cleaned the data.
 */
public final class SchemaIntegrity {

    private SchemaIntegrity() {
    }

    /**
     * Creates the unique indexes whose tables exist and whose data is free of duplicates.
     * Safe to call repeatedly.
     */
    public static void ensureUniqueIndexes(Connection connection, DatabaseType type) throws SQLException {
        createUniqueIfClean(connection, type, "dominion", "uk_dominion_name", "name");
        createUniqueIfClean(connection, type, "dominion_member", "uk_dominion_member_player_dom",
                "player_uuid, dom_id");
    }

    private static void createUniqueIfClean(Connection connection, DatabaseType type, String table,
                                            String indexName, String columns) throws SQLException {
        if (!tableExists(connection, type, table) || indexExists(connection, type, table, indexName)) {
            return;
        }
        List<String> duplicates = findDuplicates(connection, table, columns);
        if (!duplicates.isEmpty()) {
            XLogger.warn("Skipped unique index {0} on {1}: {2} duplicate group(s) must be resolved first, e.g. {3}. "
                            + "The check runs again on the next startup.",
                    indexName, table, duplicates.size(),
                    String.join(" | ", duplicates.subList(0, Math.min(5, duplicates.size()))));
            return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE UNIQUE INDEX " + indexName + " ON " + table + " (" + columns + ")");
        }
    }

    private static List<String> findDuplicates(Connection connection, String table,
                                               String columns) throws SQLException {
        // A unique index allows any number of rows where one of the columns is NULL, so such
        // rows must not be reported as duplicates; otherwise the index would be skipped forever.
        StringJoiner notNull = new StringJoiner(" AND ");
        for (String column : columns.split("\\s*,\\s*")) {
            notNull.add(column.trim() + " IS NOT NULL");
        }
        String sql = "SELECT " + columns + ", COUNT(*) AS duplicate_count FROM " + table
                + " WHERE " + notNull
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

    private static boolean tableExists(Connection connection, DatabaseType type,
                                       String tableName) throws SQLException {
        String normalized = tableName.toLowerCase(Locale.ROOT);
        DatabaseMetaData metaData = connection.getMetaData();
        try (ResultSet rs = metaData.getTables(DatabaseMetadataScope.catalog(connection),
                DatabaseMetadataScope.schema(connection, type), "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                if (normalized.equals(rs.getString("TABLE_NAME").toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean indexExists(Connection connection, DatabaseType type, String tableName,
                                       String indexName) throws SQLException {
        String normalized = indexName.toLowerCase(Locale.ROOT);
        DatabaseMetaData metaData = connection.getMetaData();
        try (ResultSet rs = metaData.getIndexInfo(DatabaseMetadataScope.catalog(connection),
                DatabaseMetadataScope.schema(connection, type), tableName, false, false)) {
            while (rs.next()) {
                String name = rs.getString("INDEX_NAME");
                if (name != null && normalized.equals(name.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }
}
