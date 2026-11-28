package com.devisri.seatlock.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.autoconfigure.jdbc.JdbcConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chooses the database. With DATABASE_URL set (Neon gives {@code postgresql://user:pass@host/db?sslmode=require}),
 * that Postgres is used; otherwise the H2 settings in application.properties (in-memory, no setup).
 * Tests that start a Postgres container provide their own connection details and skip this.
 */
@Configuration
public class DatabaseConfig {

    /** A JDBC URL plus the user and password taken out of a postgres:// URL. */
    record Jdbc(String url, String user, String password) {
    }

    @Bean
    @ConditionalOnMissingBean(JdbcConnectionDetails.class)
    public DataSource dataSource(@Value("${seatlock.database-url:}") String databaseUrl, DataSourceProperties defaults) {
        HikariDataSource ds;
        if (databaseUrl == null || databaseUrl.isBlank()) {
            ds = defaults.initializeDataSourceBuilder().type(HikariDataSource.class).build();
        } else {
            Jdbc jdbc = toJdbc(databaseUrl.strip());
            ds = new HikariDataSource();
            ds.setJdbcUrl(jdbc.url());
            ds.setUsername(jdbc.user());
            ds.setPassword(jdbc.password());
        }
        ds.setMaximumPoolSize(5); // free Neon plan and a 512 MB server: a few connections are plenty
        ds.setPoolName("seatlock");
        return ds;
    }

    /** Accepts postgres://, postgresql:// (Neon, Render, Supabase style) or a ready jdbc: URL. */
    static Jdbc toJdbc(String url) {
        if (url.startsWith("jdbc:")) {
            return new Jdbc(url, null, null);
        }
        if (!url.startsWith("postgres://") && !url.startsWith("postgresql://")) {
            throw new IllegalArgumentException("DATABASE_URL must start with postgresql://, postgres:// or jdbc:");
        }
        URI uri;
        try {
            uri = URI.create(url.replaceFirst("^postgres(ql)?://", "http://"));
        } catch (IllegalArgumentException e) {
            // Not chained: the parser's message contains the whole URL, password included.
            throw new IllegalArgumentException("DATABASE_URL is not a valid address. Paste only the address itself, "
                    + "without quotes or a 'DATABASE_URL=' prefix.");
        }
        String user = null;
        String password = null;
        if (uri.getRawUserInfo() != null) {
            String[] parts = uri.getRawUserInfo().split(":", 2);
            user = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            password = parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : null;
        }
        String port = uri.getPort() > 0 ? ":" + uri.getPort() : "";
        String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
        return new Jdbc("jdbc:postgresql://" + uri.getHost() + port + uri.getRawPath() + query, user, password);
    }
}
