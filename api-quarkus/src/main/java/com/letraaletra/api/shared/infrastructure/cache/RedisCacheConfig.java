package com.letraaletra.api.shared.infrastructure.cache;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

import java.time.Duration;

@ConfigMapping(prefix = "app.cache")
public interface RedisCacheConfig {

    @WithDefault("false")
    boolean enabled();

    RedisSection redis();

    @ConfigMapping(prefix = "redis")
    interface RedisSection {

        @WithDefault("redis")
        String host();

        @WithDefault("6379")
        int port();

        @WithDefault("")
        String password();

        @WithName("key-prefix")
        @WithDefault("lal:dev:")
        String keyPrefix();

        @WithName("connect-timeout-ms")
        @WithDefault("200")
        long connectTimeoutMs();

        @WithName("command-timeout-ms")
        @WithDefault("250")
        long commandTimeoutMs();

        default Duration commandTimeout() {
            return Duration.ofMillis(commandTimeoutMs());
        }

        @WithName("breaker-failure-threshold")
        @WithDefault("5")
        int breakerFailureThreshold();

        @WithName("breaker-open-duration")
        @WithDefault("30s")
        Duration breakerOpenDuration();

        @WithName("jitter-percent")
        @WithDefault("20")
        int jitterPercent();

        @WithName("max-value-bytes")
        @WithDefault("262144")
        int maxValueBytes();
    }
}
