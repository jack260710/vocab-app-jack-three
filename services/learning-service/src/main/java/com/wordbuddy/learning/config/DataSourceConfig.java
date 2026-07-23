package com.wordbuddy.learning.config;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.Tracer;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.wordbuddy.shared.db.ConnectionDelegate;
import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * 数据源配置。Loop Engineering - DB 连接池打满拒绝：
 * {@link QueueingDataSource} 用 Semaphore（max-pool-size + 200 排队）控制并发借取，
 * 排队打满即抛 SQLException（映射 503）并上报 Sentinel block 事件。
 */
@Slf4j
@Configuration
public class DataSourceConfig {

    public static final String DS_RESOURCE = "db:connection:learning";

    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    public HikariDataSource hikariDataSource(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password,
            @Value("${spring.datasource.driver-class-name:org.postgresql.Driver}") String driver) {
        HikariDataSource ds = new HikariDataSource();
        ds.setJdbcUrl(url);
        ds.setUsername(username);
        ds.setPassword(password);
        ds.setDriverClassName(driver);
        ds.setPoolName("wordbuddy-learning-hikari");
        return ds;
    }

    @Bean
    @Primary
    @ConditionalOnMissingBean(name = "dataSource")
    public DataSource dataSource(HikariDataSource hikariDataSource,
                                 @Value("${wordbuddy.db.queue-capacity:200}") int queueCapacity,
                                 @Value("${wordbuddy.db.acquire-timeout-ms:3000}") long acquireTimeoutMs) {
        return new QueueingDataSource(hikariDataSource, queueCapacity, acquireTimeoutMs, DS_RESOURCE);
    }

    @Bean
    public HealthIndicator dbHealthIndicator(DataSource dataSource) {
        return () -> {
            try (Connection conn = dataSource.getConnection()) {
                return Health.up().withDetail("pool", "ok").build();
            } catch (SQLException e) {
                return Health.down().withDetail("error", e.getMessage()).build();
            }
        };
    }

    @Slf4j
    public static class QueueingDataSource implements DataSource {

        private final HikariDataSource delegate;
        private final Semaphore permits;
        private final long acquireTimeoutMs;
        private final String resource;

        public QueueingDataSource(HikariDataSource delegate, int queueCapacity,
                                  long acquireTimeoutMs, String resource) {
            this.delegate = delegate;
            int totalPermits = delegate.getMaximumPoolSize() + Math.max(queueCapacity, 0);
            this.permits = new Semaphore(totalPermits, true);
            this.acquireTimeoutMs = acquireTimeoutMs;
            this.resource = resource;
        }

        @Override
        public Connection getConnection() throws SQLException {
            Entry entry = null;
            try {
                entry = SphU.entry(resource);
            } catch (BlockException be) {
                throw new SQLException("DB acquire blocked by sentinel: " + resource, be);
            }
            boolean acquired = false;
            try {
                acquired = permits.tryAcquire(acquireTimeoutMs, TimeUnit.MILLISECONDS);
                if (!acquired) {
                    log.error("[db-queue] pool exhausted, reject (resource={})", resource);
                    if (entry != null) {
                        Tracer.traceEntry(new RuntimeException("db queue full"), entry);
                    }
                    throw new SQLException("DB connection pool exhausted (503): " + resource);
                }
                Connection raw = delegate.getConnection();
                return new PermitReleasingConnection(raw, permits);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new SQLException("DB acquire interrupted", ie);
            } finally {
                if (entry != null) {
                    entry.exit();
                }
            }
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return getConnection();
        }

        @Override
        public java.io.PrintWriter getLogWriter() {
            return delegate.getLogWriter();
        }

        @Override
        public void setLogWriter(java.io.PrintWriter out) {
            delegate.setLogWriter(out);
        }

        @Override
        public void setLoginTimeout(int seconds) {
            delegate.setLoginTimeout(seconds);
        }

        @Override
        public int getLoginTimeout() {
            return delegate.getLoginTimeout();
        }

        @Override
        public Logger getParentLogger() {
            return delegate.getParentLogger();
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            return delegate.unwrap(iface);
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) throws SQLException {
            return delegate.isWrapperFor(iface);
        }
    }

    private static final class PermitReleasingConnection extends ConnectionDelegate {
        private final Semaphore permits;
        private volatile boolean released = false;

        PermitReleasingConnection(Connection delegate, Semaphore permits) {
            super(delegate);
            this.permits = permits;
        }

        private void releaseOnce() {
            if (!released) {
                released = true;
                permits.release();
            }
        }

        @Override
        public void close() throws SQLException {
            try {
                super.close();
            } finally {
                releaseOnce();
            }
        }
    }
}
