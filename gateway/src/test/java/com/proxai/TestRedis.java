package com.proxai;

import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;

/** One real, temporary Redis for all tests that need it. Testcontainers removes it at the end. */
public class TestRedis {

    private static final GenericContainer<?> container = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    public static StringRedisTemplate connect() {
        container.start();  // does nothing when it is already running
        return connect(container.getHost(), container.getMappedPort(6379));
    }

    public static StringRedisTemplate notAvailable() {
        return connect("localhost", 1);
    }

    private static StringRedisTemplate connect(String host, int port) {
        var connection = new LettuceConnectionFactory(host, port);
        connection.afterPropertiesSet();
        connection.start();
        return new StringRedisTemplate(connection);
    }
}
