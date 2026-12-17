package com.yulinlin.data.security.jwt;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

/** 单机内存存储，重启后全部 refresh token 失效；只适合单实例或开发环境。 */
public final class InMemoryRefreshTokenStore implements RefreshTokenStore {
    private record Expiring<T>(T value, Instant expiresAt) { }

    private final Cache<String, Expiring<RefreshTokenRecord>> records = Caffeine.newBuilder()
            .expireAfter(new UntilDeadline<RefreshTokenRecord>()).build();
    private final Cache<String, Expiring<Boolean>> revoked = Caffeine.newBuilder()
            .expireAfter(new UntilDeadline<Boolean>()).build();

    @Override
    public void save(RefreshTokenRecord record, Duration ttl) {
        records.put(record.id(), new Expiring<>(record, Instant.now().plus(ttl)));
    }

    @Override
    public RefreshTokenRecord find(String id) {
        Expiring<RefreshTokenRecord> entry = records.getIfPresent(id);
        return entry == null || !entry.expiresAt().isAfter(Instant.now()) ? null : entry.value();
    }

    @Override
    public boolean consume(String id) {
        AtomicBoolean consumed = new AtomicBoolean();
        records.asMap().computeIfPresent(id, (key, entry) -> {
            if (entry.value().consumed()) return entry;
            consumed.set(true);
            return new Expiring<>(entry.value().markConsumed(), entry.expiresAt());
        });
        return consumed.get();
    }

    @Override
    public void revokeFamily(String familyId, Duration ttl) {
        revoked.put(familyId, new Expiring<>(Boolean.TRUE, Instant.now().plus(ttl)));
    }

    @Override
    public boolean isFamilyRevoked(String familyId) {
        Expiring<Boolean> entry = revoked.getIfPresent(familyId);
        return entry != null && entry.expiresAt().isAfter(Instant.now());
    }

    private static final class UntilDeadline<T> implements Expiry<String, Expiring<T>> {
        private static long remaining(Expiring<?> entry) {
            return Math.max(0, Duration.between(Instant.now(), entry.expiresAt()).toNanos());
        }
        @Override public long expireAfterCreate(String key, Expiring<T> value, long currentTime) { return remaining(value); }
        @Override public long expireAfterUpdate(String key, Expiring<T> value, long currentTime, long currentDuration) {
            return remaining(value);
        }
        @Override public long expireAfterRead(String key, Expiring<T> value, long currentTime, long currentDuration) {
            return currentDuration;
        }
    }
}
