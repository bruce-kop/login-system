package com.example.loginsystem.state;

import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
public class RedisSecurityStateStore implements SecurityStateStore {
    private static final DefaultRedisScript<String> CONSUME_SCRIPT = new DefaultRedisScript<>(
            "local value = redis.call('GET', KEYS[1]); " +
            "if value then redis.call('DEL', KEYS[1]); end; return value;", String.class);
    private static final DefaultRedisScript<Long> INCREMENT_AND_EXPIRE_SCRIPT = new DefaultRedisScript<>(
            "local value = redis.call('INCR', KEYS[1]); " +
            "redis.call('EXPIRE', KEYS[1], ARGV[1]); return value;", Long.class);
    private static final DefaultRedisScript<Long> INCREMENT_FIXED_WINDOW_SCRIPT = new DefaultRedisScript<>(
            "local value = redis.call('INCR', KEYS[1]); " +
            "if value == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; return value;", Long.class);

    private final StringRedisTemplate redis;

    public RedisSecurityStateStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        redis.opsForValue().set(key, value, ttl);
    }

    @Override
    public Optional<String> get(String key) {
        return Optional.ofNullable(redis.opsForValue().get(key));
    }

    @Override
    public String consume(String key) {
        return redis.execute(CONSUME_SCRIPT, List.of(key));
    }

    @Override
    public long incrementAndExpire(String key, Duration ttl) {
        Long value = redis.execute(INCREMENT_AND_EXPIRE_SCRIPT, List.of(key), String.valueOf(seconds(ttl)));
        return value == null ? 0 : value;
    }

    @Override
    public long incrementFixedWindow(String key, Duration ttl) {
        Long value = redis.execute(INCREMENT_FIXED_WINDOW_SCRIPT, List.of(key), String.valueOf(seconds(ttl)));
        return value == null ? 0 : value;
    }

    @Override
    public Optional<Long> ttlSeconds(String key) {
        Long ttl = redis.getExpire(key);
        return ttl != null && ttl > 0 ? Optional.of(ttl) : Optional.empty();
    }

    @Override
    public void addToSet(String key, String value) {
        redis.opsForSet().add(key, value);
    }

    @Override
    public Set<String> members(String key) {
        Set<String> values = redis.opsForSet().members(key);
        return values == null ? Set.of() : values;
    }

    @Override
    public void removeFromSet(String key, String value) {
        redis.opsForSet().remove(key, value);
    }

    @Override
    public void expire(String key, Duration ttl) {
        redis.expire(key, ttl);
    }

    @Override
    public void delete(String key) {
        redis.delete(key);
    }

    @Override
    public void deleteByPrefix(String prefix) {
        List<String> keys = new ArrayList<>();
        ScanOptions options = ScanOptions.scanOptions().match(prefix + "*").count(200).build();
        try (Cursor<String> cursor = redis.scan(options)) {
            cursor.forEachRemaining(keys::add);
        }
        if (!keys.isEmpty()) {
            redis.delete(keys);
        }
    }

    private static long seconds(Duration duration) {
        return Math.max(1, duration.toSeconds());
    }
}
