package org.example.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.example.config.AppConfig;
import org.example.config.DbSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

public final class Database {

    private static final Logger LOG = LoggerFactory.getLogger(Database.class);

    private static volatile HikariDataSource dataSource;

    private Database() {
    }

    public static synchronized void init() {
        if (dataSource != null) {
            return;
        }
        DbSettings db = AppConfig.get().getDb();

        HikariConfig cfg = new HikariConfig();
        cfg.setPoolName("netty-poc-pool");
        cfg.setDriverClassName("org.postgresql.Driver");
        cfg.setJdbcUrl(db.url());
        cfg.setUsername(db.username());
        cfg.setPassword(db.password());
        cfg.setMaximumPoolSize(db.maxPoolSize());
        cfg.setMinimumIdle(db.minIdle());
        cfg.setConnectionTimeout(10_000); // 10s to obtain a connection before failing

        dataSource = new HikariDataSource(cfg); // validates connectivity eagerly (fail-fast)
        LOG.info("DB pool initialized ({} -> maxPoolSize={})", db.url(), db.maxPoolSize());
    }

    public static DataSource dataSource() {
        if (dataSource == null) {
            throw new IllegalStateException("Database not initialized; call Database.init() at startup");
        }
        return dataSource;
    }

    public static Connection getConnection() throws SQLException {
        return dataSource().getConnection();
    }

    public static synchronized void close() {
        if (dataSource != null) {
            dataSource.close();
            dataSource = null;
            LOG.info("DB pool closed");
        }
    }
}
