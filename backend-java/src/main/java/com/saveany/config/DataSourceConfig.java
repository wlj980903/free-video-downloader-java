package com.saveany.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;
import java.io.File;

/**
 * Profile-aware DataSource:
 * - dev: SQLite with busy_timeout (Hikari pool size 1)
 * - prod: MySQL via HikariCP (URL/user/pass from env)
 */
@Configuration
public class DataSourceConfig {

    @Bean
    @Profile("dev")
    public DataSource sqliteDataSource(@Value("${spring.datasource.url}") String url) {
        String path = url;
        if (path.startsWith("jdbc:sqlite:")) {
            path = path.substring("jdbc:sqlite:".length());
        }
        File db = new File(path);
        File parent = db.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        SQLiteConfig sqliteConfig = new SQLiteConfig();
        sqliteConfig.setBusyTimeout(10000);
        sqliteConfig.enforceForeignKeys(true);
        sqliteConfig.setJournalMode(SQLiteConfig.JournalMode.DELETE);

        SQLiteDataSource sqlite = new SQLiteDataSource(sqliteConfig);
        sqlite.setUrl("jdbc:sqlite:" + db.getAbsolutePath());

        HikariConfig hikari = new HikariConfig();
        hikari.setDataSource(sqlite);
        hikari.setMaximumPoolSize(1);
        hikari.setPoolName("saveany-sqlite");
        hikari.setConnectionTimeout(10000);
        return new HikariDataSource(hikari);
    }

    @Bean
    @Profile("prod")
    @ConditionalOnProperty(name = "spring.datasource.url")
    public DataSource mysqlDataSource(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password:}") String password,
            @Value("${spring.datasource.hikari.maximum-pool-size:20}") int maxPool,
            @Value("${spring.datasource.hikari.minimum-idle:5}") int minIdle) {
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(url);
        hikari.setUsername(username);
        hikari.setPassword(password == null ? "" : password);
        hikari.setDriverClassName("com.mysql.cj.jdbc.Driver");
        hikari.setMaximumPoolSize(maxPool);
        hikari.setMinimumIdle(minIdle);
        hikari.setPoolName("saveany-mysql");
        hikari.setConnectionTimeout(30000);
        hikari.setIdleTimeout(600000);
        hikari.setMaxLifetime(1800000);
        return new HikariDataSource(hikari);
    }
}
