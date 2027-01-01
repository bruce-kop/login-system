package com.example.loginsystem.state;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RedisSecurityStateStoreTest {
    @Test
    void incrementScriptsSerializeTtlAsStringsAndWriteCounters() {
        SerializerCheckingRedisTemplate redis = new SerializerCheckingRedisTemplate();
        RedisSecurityStateStore store = new RedisSecurityStateStore(redis);

        assertThat(store.incrementAndExpire("login:fail:alice", Duration.ofSeconds(900))).isEqualTo(1);
        assertThat(store.incrementAndExpire("login:fail:alice", Duration.ofSeconds(900))).isEqualTo(2);
        assertThat(store.incrementFixedWindow("rate:forgot:username:alice", Duration.ofMinutes(1))).isEqualTo(1);
        assertThat(store.incrementFixedWindow("rate:forgot:username:alice", Duration.ofMinutes(1))).isEqualTo(2);

        assertThat(redis.counters).containsEntry("login:fail:alice", 2L)
                .containsEntry("rate:forgot:username:alice", 2L);
        assertThat(redis.scriptArguments).containsExactly("900", "900", "60", "60");
    }

    /**
     * Reproduces the cast performed by StringRedisTemplate's default argument serializer. Passing a
     * Long causes serialize((String) argument) to fail before any Redis command can run.
     */
    private static final class SerializerCheckingRedisTemplate extends StringRedisTemplate {
        private final StringRedisSerializer serializer = new StringRedisSerializer();
        private final Map<String, Long> counters = new HashMap<>();
        private final List<String> scriptArguments = new ArrayList<>();

        @Override
        public <T> T execute(RedisScript<T> script, List<String> keys, Object... args) {
            for (Object argument : args) {
                String stringArgument = (String) argument;
                serializer.serialize(stringArgument);
                scriptArguments.add(stringArgument);
            }
            if (!Long.class.equals(script.getResultType())) {
                throw new AssertionError("Increment scripts must return Long");
            }
            String key = keys.get(0);
            long result = counters.merge(key, 1L, Long::sum);
            return (T) Long.valueOf(result);
        }
    }
}
