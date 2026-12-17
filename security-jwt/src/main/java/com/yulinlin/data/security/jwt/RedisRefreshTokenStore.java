package com.yulinlin.data.security.jwt;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 基于 Redis 的共享存储，适合多实例部署。consume 用 Lua 脚本保证只有一个并发请求能成功。 */
public final class RedisRefreshTokenStore implements RefreshTokenStore {
    private static final RedisScript<Long> SAVE = new DefaultRedisScript<>("""
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], unpack(ARGV, 2))
            redis.call('PEXPIRE', KEYS[1], ARGV[1])
            return 1""", Long.class);
    private static final RedisScript<Long> CONSUME = new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[1], 'consumed') == '0' then
              redis.call('HSET', KEYS[1], 'consumed', '1')
              return 1
            end
            return 0""", Long.class);

    private final StringRedisTemplate redis;
    private final String prefix;

    public RedisRefreshTokenStore(StringRedisTemplate redis, String keyPrefix) {
        this.redis = Objects.requireNonNull(redis, "redis");
        if (keyPrefix == null || keyPrefix.isBlank()) throw new IllegalArgumentException("Redis 键前缀不能为空");
        this.prefix = keyPrefix;
    }

    @Override
    public void save(RefreshTokenRecord record, Duration ttl) {
        List<String> args = new ArrayList<>();
        args.add(Long.toString(Math.max(1, ttl.toMillis())));
        add(args, "familyId", record.familyId());
        add(args, "secretHash", record.secretHash());
        add(args, "userId", record.userId());
        add(args, "deviceType", record.deviceType());
        add(args, "authType", record.authType());
        add(args, "bindings", encode(record.bindings()));
        add(args, "familyExpiresAt", Long.toString(record.familyExpiresAt().toEpochMilli()));
        add(args, "lastUsedAt", Long.toString(record.lastUsedAt().toEpochMilli()));
        add(args, "consumed", record.consumed() ? "1" : "0");
        redis.execute(SAVE, List.of(tokenKey(record.id())), args.toArray());
    }

    @Override
    public RefreshTokenRecord find(String id) {
        Map<Object, Object> hash = redis.opsForHash().entries(tokenKey(id));
        if (hash == null || hash.isEmpty()) return null;
        return new RefreshTokenRecord(id, text(hash, "familyId"), text(hash, "secretHash"), text(hash, "userId"),
                text(hash, "deviceType"), text(hash, "authType"), decode(text(hash, "bindings")),
                Instant.ofEpochMilli(Long.parseLong(text(hash, "familyExpiresAt"))),
                Instant.ofEpochMilli(Long.parseLong(text(hash, "lastUsedAt"))),
                "1".equals(text(hash, "consumed")));
    }

    @Override
    public boolean consume(String id) {
        Long result = redis.execute(CONSUME, List.of(tokenKey(id)));
        return result != null && result == 1L;
    }

    @Override
    public void revokeFamily(String familyId, Duration ttl) {
        redis.opsForValue().set(familyKey(familyId), "1", ttl.isNegative() || ttl.isZero() ? Duration.ofSeconds(1) : ttl);
    }

    @Override
    public boolean isFamilyRevoked(String familyId) {
        return Boolean.TRUE.equals(redis.hasKey(familyKey(familyId)));
    }

    private String tokenKey(String id) { return prefix + "t:" + id; }
    private String familyKey(String familyId) { return prefix + "f:" + familyId; }

    private static void add(List<String> args, String field, String value) { args.add(field); args.add(value); }

    private static String text(Map<Object, Object> hash, String field) {
        Object value = hash.get(field);
        if (value == null) throw new IllegalStateException("Redis 中的 refresh token 记录缺少字段 " + field);
        return value.toString();
    }

    static String encode(Map<String, String> bindings) {
        StringBuilder text = new StringBuilder();
        bindings.forEach((key, value) -> {
            if (!text.isEmpty()) text.append('&');
            text.append(URLEncoder.encode(key, StandardCharsets.UTF_8)).append('=')
                    .append(URLEncoder.encode(value, StandardCharsets.UTF_8));
        });
        return text.toString();
    }

    static Map<String, String> decode(String text) {
        Map<String, String> bindings = new LinkedHashMap<>();
        if (text.isEmpty()) return bindings;
        for (String pair : text.split("&", -1)) {
            int equals = pair.indexOf('=');
            if (equals < 0) throw new IllegalStateException("Redis 中的 refresh token 绑定格式无效");
            bindings.put(URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
                    URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
        }
        return bindings;
    }
}
