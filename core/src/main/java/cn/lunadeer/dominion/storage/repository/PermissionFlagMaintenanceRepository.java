package cn.lunadeer.dominion.storage.repository;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flag;

import java.sql.SQLException;
import java.util.List;

import static cn.lunadeer.dominion.storage.DatabaseSchema.DOMINION;
import static cn.lunadeer.dominion.storage.DatabaseSchema.GROUP;
import static cn.lunadeer.dominion.storage.DatabaseSchema.MEMBER;
import static cn.lunadeer.dominion.storage.DatabaseSchema.TEMPLATE;

/**
 * Operator-wide flag overrides used by {@code /hcdom pnode force}.
 * <p>
 * Only rows whose current value differs from the target are written, so repeated runs are
 * cheap and do not touch unrelated data. All tables are updated in one transaction.
 */
public class PermissionFlagMaintenanceRepository extends RepositorySupport {

    /**
     * Rows actually changed per table.
     *
     * @param dominion {@code dominion} rows changed
     * @param member   {@code dominion_member} rows changed
     * @param group    {@code dominion_group} rows changed
     * @param template {@code privilege_template} rows changed
     */
    public record ForceResult(int dominion, int member, int group, int template) {
        public int total() {
            return dominion + member + group + template;
        }
    }

    /**
     * Returns the tables that store this flag's value.
     *
     * @param flag the flag
     * @return the tables in update order
     */
    public static List<String> targetTables(Flag flag) {
        if (flag instanceof EnvFlag) {
            return List.of(DOMINION);
        }
        return List.of(DOMINION, MEMBER, GROUP, TEMPLATE);
    }

    /**
     * Forces one flag to the value on every stored row that currently differs.
     *
     * @param flag  the flag; its name is the database column name
     * @param value the value to enforce
     * @return changed row counts per table
     * @throws SQLException when any update fails; the whole transaction is rolled back
     */
    public static ForceResult forceFlag(Flag flag, boolean value) throws SQLException {
        return sql((session, mapper) -> {
            String column = flag.getFlagName();
            int dominion = 0;
            int member = 0;
            int group = 0;
            int template = 0;
            for (String table : targetTables(flag)) {
                int changed = mapper.updateAllChanged(table, column, value);
                switch (table) {
                    case DOMINION -> dominion = changed;
                    case MEMBER -> member = changed;
                    case GROUP -> group = changed;
                    case TEMPLATE -> template = changed;
                    default -> {
                    }
                }
            }
            return new ForceResult(dominion, member, group, template);
        });
    }
}
