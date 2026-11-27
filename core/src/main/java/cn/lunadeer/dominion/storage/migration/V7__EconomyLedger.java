package cn.lunadeer.dominion.storage.migration;

import cn.lunadeer.dominion.storage.DatabaseType;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;

/**
 * Creates the economy operation ledger.
 * <p>
 * Every money movement is recorded before the provider is called, so a crash or a rejected
 * transaction leaves an auditable row instead of an unexplained balance change. The table is
 * deliberately independent from {@code dominion} so a charge can be compensated even when the
 * territory write never happened.
 */
public class V7__EconomyLedger extends AbstractJavaMigration {

    public V7__EconomyLedger(DatabaseType type) {
        super(type);
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        execute(connection, "CREATE TABLE IF NOT EXISTS economy_operation (" +
                "operation_id VARCHAR(36) NOT NULL, " +
                "kind VARCHAR(16) NOT NULL, " +
                "player_uuid VARCHAR(36) NOT NULL, " +
                "dominion_id INT, " +
                "chunks BIGINT NOT NULL, " +
                "amount " + decimal() + " NOT NULL, " +
                "status VARCHAR(16) NOT NULL, " +
                "detail VARCHAR(512), " +
                "created_at " + timestamp() + " NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                "updated_at " + timestamp() + " NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                "PRIMARY KEY (operation_id)" +
                ")");
    }

    private String decimal() {
        return type == DatabaseType.PGSQL ? "DOUBLE PRECISION" : "DOUBLE";
    }
}
