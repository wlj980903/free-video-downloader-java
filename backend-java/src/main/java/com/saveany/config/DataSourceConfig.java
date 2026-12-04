package com.saveany.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;
import java.io.File;

/**
 * Optional SQLite DataSource ({@code sqlite} profile only).
 * {@code dev} / {@code prod} use Spring Boot auto-config + MySQL (HikariCP + Flyway).
 */
@Configuration
public class DataSourceConfig {

    @Bean
    @Profile("sqlite")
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
}
