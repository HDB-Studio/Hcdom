package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import cn.lunadeer.dominion.storage.SchemaIntegrity;
import org.flywaydb.core.api.migration.Context;

/**
 * Adds the business uniqueness constraints the schema was missing.
 * <p>
 * The actual work lives in {@link SchemaIntegrity} so the same check can run again on every
 * startup: a skipped index (duplicate data) is retried after an operator cleans the table.
 */
public class V8__SchemaIntegrity extends AbstractJavaMigration {

    public V8__SchemaIntegrity(DatabaseType type) {
        super(type);
    }

    @Override
    public void migrate(Context context) throws Exception {
        SchemaIntegrity.ensureUniqueIndexes(context.getConnection(), type);
    }
}
