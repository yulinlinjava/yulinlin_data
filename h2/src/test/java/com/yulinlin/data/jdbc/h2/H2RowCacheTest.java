package com.yulinlin.data.jdbc.h2;

import com.yulinlin.data.common.model.ModelDeleteWrapper;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelSelectWrapper;
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.cache.caffeine.CaffeineCacheProperties;
import com.yulinlin.data.cache.caffeine.CaffeineQueryCache;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.cache.QueryCacheProperties;
import com.yulinlin.data.core.coder.IDataBuffer;
import com.yulinlin.data.core.loadbalan.RandomLoadBalance;
import com.yulinlin.data.core.parse.ParseResult;
import com.yulinlin.data.core.proxy.EntityProxyService;
import com.yulinlin.data.core.session.RouteSession;
import com.yulinlin.data.core.session.SessionUtil;
import com.yulinlin.data.core.wrapper.factory.WrapperFactoryImpl;
import com.yulinlin.data.core.wrapper.impl.*;
import com.yulinlin.data.jdbc.h2.coder.H2CoderManager;
import lombok.Data;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 端到端：真实 ORM 写入（update/insert/delete 包装器）经过 CachePartitionResolver 和提交后失效，
 * 只清理包含被修改行的查询缓存。用回源次数判断是否命中。
 */
@ResourceLock("SessionUtil.route")
class H2RowCacheTest {
    RouteSession previous;
    CountingSession session;
    Connection anchor;

    @Data @JoinTable("cache_users")
    public static class CacheUser {
        @JoinMeta(primaryKey = true)
        private Integer id;
        private String username;
        private Integer status;
        public CacheUser() { }
        CacheUser(Integer id, String username, Integer status) { this.id = id; this.username = username; this.status = status; }
    }

    static final class CountingSession extends H2Session {
        final AtomicInteger selects = new AtomicInteger();
        CountingSession(JdbcDataSource source) { super(source); }
        @Override protected List<IDataBuffer> executeSelect(ParseResult request) {
            selects.incrementAndGet();
            return super.executeSelect(request);
        }
    }

    @BeforeEach void open() throws Exception {
        previous = SessionUtil.route();
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:row_cache_" + UUID.randomUUID());
        anchor = source.getConnection();
        try (var s = anchor.createStatement()) {
            s.execute("CREATE TABLE \"cache_users\" (\"id\" INTEGER AUTO_INCREMENT PRIMARY KEY, \"username\" VARCHAR(50), \"status\" INTEGER DEFAULT 0)");
            s.execute("INSERT INTO \"cache_users\" VALUES (1, '123456', 1), (2, 'other', 1), (3, 'third', 2)");
            s.execute("ALTER TABLE \"cache_users\" ALTER COLUMN \"id\" RESTART WITH 100");
        }
        session = new CountingSession(source);
        session.setGroup("h2");
        session.setCoderManager(new H2CoderManager());
        session.setProxyService(EntityProxyService.newInstance());
        var route = RouteSession.builder().proxyService(EntityProxyService.newInstance()).build();
        route.setLoadBalance(new RandomLoadBalance());
        route.registerSession(session);
        route.setWrapperFactory(WrapperFactoryImpl.newInstance(InsertWrapper.class, UpdateWrapper.class,
                DeleteWrapper.class, SelectWrapper.class, GroupWrapper.class));
        var cache = new CaffeineQueryCache(new QueryCacheProperties(), new CaffeineCacheProperties());
        session.setQueryCache(cache);
        route.setQueryCache(cache);
        route.setClearOnWrite(true);
        new SessionUtil(route);
    }

    @AfterEach void close() throws Exception {
        new SessionUtil(previous);
        session.getThreadPoolExecutor().shutdownNow();
        anchor.close();
    }

    List<CacheUser> select(String field, Object value) {
        return ModelSelectWrapper.newInstance(CacheUser.class).eq(field, value).cache().selectList();
    }

    /** 查询并返回是否命中缓存（没有访问数据库）。 */
    boolean hit(String field, Object value) {
        int before = session.selects.get();
        select(field, value);
        return session.selects.get() == before;
    }

    void warm(Object... pairs) {
        for (int i = 0; i < pairs.length; i += 2) {
            select((String) pairs[i], pairs[i + 1]);
            assertTrue(hit((String) pairs[i], pairs[i + 1]), "预热后应命中 " + pairs[i] + "=" + pairs[i + 1]);
        }
    }

    @Test void updateByIdOnlyDropsEntriesContainingThatRow() {
        warm("username", "123456", "username", "other", "id", 1, "id", 2);
        ModelUpdateWrapper.newInstance(CacheUser.class).field("status", 5).eq("id", 1).execute();
        assertFalse(hit("username", "123456"), "username='123456' 的结果包含 id=1");
        assertEquals(5, select("username", "123456").getFirst().getStatus());
        assertFalse(hit("id", 1));
        assertTrue(hit("username", "other"));
        assertTrue(hit("id", 2));
    }

    @Test void updateChangingUsernameDropsUsernameEntries() {
        warm("username", "other", "username", "renamed", "id", 1);
        ModelUpdateWrapper.newInstance(CacheUser.class).field("username", "renamed").eq("id", 2).execute();
        assertFalse(hit("username", "other"));
        assertFalse(hit("username", "renamed"));
        assertEquals(1, select("username", "renamed").size());
        assertTrue(hit("id", 1));
    }

    @Test void insertOnlyDropsInsertedValuesAndEmptyKeyResults() {
        warm("username", "abc", "username", "123456", "id", 1, "id", 100, "status", 2);
        ModelInsertWrapper.newInstance(new CacheUser(null, "abc", 2)).execute();
        assertFalse(hit("username", "abc"));
        assertEquals(1, select("username", "abc").size());
        assertFalse(hit("id", 100), "自增主键：原本为空的主键查询必须看到新行");
        assertEquals(1, select("id", 100).size());
        assertFalse(hit("status", 2));
        assertTrue(hit("username", "123456"));
        assertTrue(hit("id", 1));
    }

    @Test void deleteByIdOnlyDropsEntriesContainingThatRow() {
        warm("username", "123456", "username", "other", "id", 1, "status", 2);
        ModelDeleteWrapper.newInstance(CacheUser.class).eq("id", 1).execute();
        assertFalse(hit("username", "123456"));
        assertTrue(select("username", "123456").isEmpty());
        assertFalse(hit("id", 1));
        assertTrue(hit("username", "other"));
        assertTrue(hit("status", 2));
    }

    @Test void writeByOtherConditionFallsBackConservatively() {
        warm("status", 1, "status", 2, "id", 1, "username", "third");
        ModelUpdateWrapper.newInstance(CacheUser.class).field("username", "x").eq("status", 2).execute();
        assertFalse(hit("status", 2));
        assertTrue(hit("status", 1));
        assertFalse(hit("id", 1));
        assertFalse(hit("username", "third"));
    }

    @Test void entityUpdateWithUnchangedUsernameStillDropsUsernameField() {
        // 用实体整体更新时 SET 包含所有非空字段，即使值没变也按“修改了 username”保守处理
        warm("username", "other", "id", 2, "id", 1);
        ModelUpdateWrapper.newInstance(new CacheUser(1, "123456", 9)).execute();
        assertFalse(hit("username", "other"));
        assertFalse(hit("id", 1));
        assertTrue(hit("id", 2));
    }
}
