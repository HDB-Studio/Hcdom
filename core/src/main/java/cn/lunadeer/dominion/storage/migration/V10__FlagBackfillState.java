package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;

/**
 * Remembers which legacy flag columns have already been copied into their replacements.
 * <p>
 * Without this marker the reconciler cannot tell "migration was interrupted" from "an operator
 * changed the new value", so it used to copy the stale legacy value over the new one on every
 * startup. The table is also created lazily by
 * {@link cn.lunadeer.dominion.storage.FlagReconciler} for databases that skip Flyway in tests.
 */
public class V10__FlagBackfillState extends AbstractJavaMigration {

    public V10__FlagBackfillState(DatabaseType type) {
        super(type);
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        String textType = type.isMySqlFamily() ? "VARCHAR(255)" : "TEXT";
        execute(connection, "CREATE TABLE IF NOT EXISTS flag_backfill_state ("
                + "table_name " + textType + " NOT NULL, "
                + "flag_name " + textType + " NOT NULL, "
                + "completed_at BIGINT NOT NULL, "
                + "PRIMARY KEY (table_name, flag_name))");
    }
}
