package cn.lunadeer.dominion.storage;

import cn.lunadeer.dominion.storage.mapper.GenericMapper;
import cn.lunadeer.dominion.storage.migration.V1__LegacySchema;
import cn.lunadeer.dominion.storage.migration.V2__CacheSyncSchema;
import cn.lunadeer.dominion.storage.migration.V3__RemoveSubDominion;
import cn.lunadeer.dominion.storage.migration.V4__DominionIcon;
import cn.lunadeer.dominion.storage.migration.V5__RemoveGroupTitle;
import cn.lunadeer.dominion.storage.migration.V6__TeleportRequestExpiry;
import cn.lunadeer.dominion.storage.migration.V7__EconomyLedger;
import cn.lunadeer.dominion.storage.migration.V8__SchemaIntegrity;
import cn.lunadeer.dominion.storage.migration.V9__CacheLogProducer;
import cn.lunadeer.dominion.storage.migration.V10__FlagBackfillState;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.plugin.java.JavaPlugin;
import org.flywaydb.core.Flyway;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

public class DatabaseManager {

    /**
     * Lifecycle of the database layer.
     * <p>
     * Shutdown and reload must not race with business work: new work is refused once the state
     * leaves {@link State#RUNNING}, in-flight operations are awaited, and only then is the pool
     * closed. A closed manager never reconnects on its own, because a background task that
     * reopens the pool after {@code onDisable} would write to the database again.
     */
    public enum State {
        RUNNING,
        DRAINING,
        CLOSED
    }

    private static final long DRAIN_TIMEOUT_MILLIS = 5000L;

    public static DatabaseManager instance;

    private final JavaPlugin plugin;
    private final HikariConfig config = new HikariConfig();
    private DatabaseType type;
    private volatile HikariDataSource dataSource;
    private volatile SqlSessionFactory sqlSessionFactory;
    private volatile State state = State.RUNNING;
    private final AtomicInteger inFlight = new AtomicInteger();
    private final ReentrantLock poolLock = new ReentrantLock();

    public DatabaseManager(JavaPlugin plugin, String type, String host, String port, String name, String user, String pass) {
        instance = this;
        this.plugin = plugin;
        set(type, host, port, name, user, pass, 10);
    }

    public void set(String type, String host, String port, String name, String user, String pass, int poolSize) {
        try {
            this.type = DatabaseType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unsupported database type: " + type, e);
        }

        config.setPoolName("Dominion-" + this.type.name().toLowerCase());
        config.setUsername(user);
        config.setPassword(pass);
        config.setMaximumPoolSize(poolSize);
        config.setMinimumIdle(Math.min(2, poolSize));
        config.setIdleTimeout(60000);
        config.setConnectionTimeout(30000);
        config.setMaxLifetime(1800000);

        switch (this.type) {
            case PGSQL -> {
                config.setDriverClassName("org.postgresql.Driver");
                config.setJdbcUrl("jdbc:postgresql://" + host + ":" + port + "/" + name);
            }
            case SQLITE -> {
                config.setDriverClassName("org.sqlite.JDBC");
                config.setJdbcUrl("jdbc:sqlite:" + plugin.getDataFolder() + "/" + name + ".db");
                config.setMaximumPoolSize(1);
                config.setMinimumIdle(1);
                config.addDataSourceProperty("foreign_keys", "true");
            }
            case MYSQL -> {
                config.setDriverClassName("com.mysql.cj.jdbc.Driver");
                config.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + name + "?useUnicode=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true");
            }
            case MARIADB -> {
                config.setDriverClassName("org.mariadb.jdbc.Driver");
                config.setJdbcUrl("jdbc:mariadb://" + host + ":" + port + "/" + name + "?useUnicode=true&characterEncoding=utf8&useSSL=false");
            }
        }
    }

    /**
     * Rebuilds the pool. Any operation already running is allowed to finish, and no new
     * operation starts until the new pool is ready.
     */
    public void reconnect() {
        poolLock.lock();
        try {
            State before = state;
            if (before == State.CLOSED) {
                throw new IllegalStateException("The database is closed; it cannot be reopened.");
            }
            // Only a manager that was serving work may reopen its pool. A draining manager is
            // on the shutdown path and must stay closed. Note that the pool must be created even
            // when it did not exist yet: this is how the first startup connects.
            boolean reopen = before == State.RUNNING;
            state = State.DRAINING;
            awaitQuiescence(DRAIN_TIMEOUT_MILLIS);
            closePool();
            if (reopen) {
                initializePoolLocked();
                state = State.RUNNING;
            }
        } finally {
            poolLock.unlock();
        }
    }

    /**
     * Creates the pool when it does not exist yet. Unlike {@link #reconnect()} this never
     * changes the lifecycle state and therefore never waits for the calling operation.
     */
    private void initializePool() {
        poolLock.lock();
        try {
            initializePoolLocked();
        } finally {
            poolLock.unlock();
        }
    }

    private void initializePoolLocked() {
        if (dataSource != null) {
            return;
        }
        dataSource = new HikariDataSource(config);
        org.apache.ibatis.session.Configuration configuration = new org.apache.ibatis.session.Configuration();
        configuration.setEnvironment(new Environment("Dominion", new JdbcTransactionFactory(), dataSource));
        configuration.addMapper(GenericMapper.class);
        sqlSessionFactory = new SqlSessionFactoryBuilder().build(configuration);
    }

    public void migrate() {
        if (!beginOperation()) {
            throw new IllegalStateException("The database is draining; migration refused.");
        }
        try {
            Flyway.configure(plugin.getClass().getClassLoader())
                    .dataSource(dataSource())
                    .baselineOnMigrate(true)
                    .baselineVersion("0")
                    .javaMigrations(new V1__LegacySchema(type), new V2__CacheSyncSchema(type),
                            new V3__RemoveSubDominion(type), new V4__DominionIcon(type),
                            new V5__RemoveGroupTitle(type), new V6__TeleportRequestExpiry(type),
                            new V7__EconomyLedger(type), new V8__SchemaIntegrity(type),
                            new V9__CacheLogProducer(type), new V10__FlagBackfillState(type))
                    .load()
                    .migrate();
            reconcileFlags();
            ensureSchemaIntegrity();
        } finally {
            endOperation();
        }
    }

    /**
     * Re-runs the uniqueness check on every startup so an index that was skipped because of
     * duplicate rows is created after the operator cleaned the data.
     */
    private void ensureSchemaIntegrity() {
        try (Connection connection = dataSource().getConnection()) {
            SchemaIntegrity.ensureUniqueIndexes(connection, type);
        } catch (SQLException e) {
            plugin.getLogger().warning("Failed to verify schema integrity: " + e.getMessage());
        }
    }

    public void reconcileFlags() {
        if (!beginOperation()) {
            return;
        }
        try {
            FlagReconciler.SyncResult result = new FlagReconciler(dataSource(), type).reconcile();
            if (result.changedEntries() > 0) {
                plugin.getLogger().info("Reconciled " + result.changedEntries() + " flag columns/values.");
            }
        } finally {
            endOperation();
        }
    }

    public Connection getConnection() throws SQLException {
        return dataSource().getConnection();
    }

    public DataSource dataSource() {
        if (state == State.CLOSED) {
            throw new IllegalStateException("The database is closed; no further access is allowed.");
        }
        if (dataSource == null) {
            initializePool();
        }
        return dataSource;
    }

    public SqlSessionFactory sqlSessionFactory() {
        if (state == State.CLOSED) {
            throw new IllegalStateException("The database is closed; no further access is allowed.");
        }
        if (sqlSessionFactory == null) {
            initializePool();
        }
        return sqlSessionFactory;
    }

    public SqlSession openSession() {
        return sqlSessionFactory().openSession(false);
    }

    /**
     * Counts a database operation so shutdown can wait for it instead of racing with it.
     *
     * @return {@code true} when the operation may start; {@code false} once the database is
     *         draining or closed
     */
    public boolean beginOperation() {
        if (state != State.RUNNING) {
            return false;
        }
        inFlight.incrementAndGet();
        // The state may have changed between the check and the increment; refuse and undo.
        if (state != State.RUNNING) {
            inFlight.decrementAndGet();
            return false;
        }
        return true;
    }

    public void endOperation() {
        inFlight.decrementAndGet();
    }

    public int inFlightOperations() {
        return inFlight.get();
    }

    /**
     * Stops accepting new work and waits for the operations already running to finish.
     *
     * @param timeoutMillis maximum time to wait
     * @return true when nothing is in flight any more
     */
    public boolean awaitQuiescence(long timeoutMillis) {
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000L;
        while (inFlight.get() > 0) {
            if (System.nanoTime() > deadline) {
                plugin.getLogger().warning("Database still has " + inFlight.get()
                        + " in-flight operation(s) after " + timeoutMillis + " ms.");
                return false;
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    /** Stops accepting new operations without closing the pool. */
    public void beginDrain() {
        if (state == State.RUNNING) {
            state = State.DRAINING;
        }
    }

    public State getState() {
        return state;
    }

    /**
     * Permanently closes the database. In-flight operations are awaited first, and later access
     * is refused instead of silently reopening a pool while the server is shutting down.
     */
    public void close() {
        poolLock.lock();
        try {
            if (state == State.CLOSED) {
                closePool();
                return;
            }
            // Stop accepting new work first, then let already accepted operations finish.
            state = State.DRAINING;
            awaitQuiescence(DRAIN_TIMEOUT_MILLIS);
            state = State.CLOSED;
            closePool();
        } finally {
            poolLock.unlock();
        }
    }

    private void closePool() {
        sqlSessionFactory = null;
        if (dataSource != null) {
            dataSource.close();
            dataSource = null;
        }
    }

    public DatabaseType getType() {
        return type;
    }
}
