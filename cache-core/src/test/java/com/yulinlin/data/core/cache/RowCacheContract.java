package com.yulinlin.data.core.cache;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLongArray;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 按主键行失效的契约测试，各缓存实现继承后运行同一组场景。
 *
 * <p>用一张内存表模拟数据库：表 users(id 主键, username, status)。查询走与 AbstractSession 相同的流程：
 * scopeRows → get → 未命中回源 → registerRows → 返回 true 才 put。写入先改内存表，再按
 * CachePartitionResolver 会生成的 CacheRowChange 调用 invalidateRows，与“提交后失效”一致。</p>
 */
public abstract class RowCacheContract {

    public static final CacheNamespace USERS = new CacheNamespace("jdbc", "main", "users");
    public static final CacheValueType TYPE = CacheValueType.listOf(User.class);
    public static final String PK = "id";

    public record User(int id, String username, int status) {
    }

    protected QueryCache cache;
    protected final Map<Integer, User> table = new TreeMap<>();
    protected final AtomicInteger loads = new AtomicInteger();
    private int nextId = 1000;

    /** 每个测试一个全新的缓存实例（Redis 用独立前缀）。 */
    protected abstract QueryCache newCache();

    /** 多实例场景：与 newCache() 共享后端的另一个实例；不支持时返回 null。 */
    protected QueryCache peer() {
        return null;
    }

    @BeforeEach void openCache() {
        cache = newCache();
        table.clear();
        put(new User(1, "123456", 1));
        put(new User(2, "other", 1));
        put(new User(3, "third", 2));
    }

    @AfterEach void closeCache() throws Exception {
        if (cache != null) cache.close();
    }

    // ---------------------------------------------------------------- 模拟查询与写入

    protected synchronized void put(User user) {
        table.put(user.id(), user);
    }

    protected synchronized List<User> snapshot(String field, Object value) {
        List<User> result = new ArrayList<>();
        for (User user : table.values()) if (matches(user, field, value)) result.add(user);
        return result;
    }

    private static boolean matches(User user, String field, Object value) {
        return switch (field) {
            case "id" -> value.equals(user.id());
            case "username" -> value.equals(user.username());
            case "status" -> value.equals(user.status());
            default -> throw new IllegalArgumentException(field);
        };
    }

    public static CachePartition bucket(String field, Object value) {
        return CachePartition.of(USERS, field, value).orElseThrow();
    }

    public static Set<String> rows(Collection<User> users, int limit) {
        if (users.isEmpty()) return Set.of();
        if (users.size() > limit) return null;
        Set<String> rows = new LinkedHashSet<>();
        for (User user : users) rows.add(bucket(PK, user.id()).valueKey());
        return rows;
    }

    /** 查询结果；hit 表示命中缓存。 */
    public record Read(List<User> users, boolean hit) {
    }

    protected Read query(String field, Object value) {
        return query(cache, field, value, null);
    }

    /** beforeRegister 在回源之后、登记之前执行，用于模拟回源期间的并发写入。 */
    protected Read query(QueryCache target, String field, Object value, Runnable beforeRegister) {
        CachePartition partition = bucket(field, value);
        RowScope scope = target.scopeRows(CacheKey.fromMaterials("select users where", field, value), partition, PK, null);
        assertNotNull(scope, "实现必须支持 scopeRows");
        CacheLookup lookup = target.get(scope.key(), TYPE);
        if (lookup.hit()) {
            @SuppressWarnings("unchecked") List<User> users = (List<User>) lookup.value();
            return new Read(List.copyOf(users), true);
        }
        loads.incrementAndGet();
        List<User> loaded = snapshot(field, value);
        if (beforeRegister != null) beforeRegister.run();
        if (target.registerRows(scope, rows(loaded, 64))) target.put(scope.key(), TYPE, List.copyOf(loaded), null);
        return new Read(loaded, false);
    }

    protected boolean hit(String field, Object value) {
        Read read = query(field, value);
        assertEquals(snapshot(field, value), read.users(), "缓存结果必须与数据库一致: " + field + "=" + value);
        return read.hit();
    }

    protected void warm(Object... pairs) {
        for (int i = 0; i < pairs.length; i += 2) {
            query((String) pairs[i], pairs[i + 1]);
            assertTrue(hit((String) pairs[i], pairs[i + 1]), "预热后应命中: " + pairs[i] + "=" + pairs[i + 1]);
        }
    }

    /** update users set ... where id = ? */
    protected void updateById(QueryCache target, int id, Map<String, Object> set) {
        updateWhere(target, "id", id, set);
    }

    protected void updateWhere(QueryCache target, String field, Object value, Map<String, Object> set) {
        synchronized (this) {
            for (User user : snapshot(field, value)) {
                String username = (String) set.getOrDefault("username", user.username());
                int status = (Integer) set.getOrDefault("status", user.status());
                table.put(user.id(), new User(user.id(), username, status));
            }
        }
        target.invalidateRows(Set.of(CacheRowChange.write(bucket(field, value), set.keySet())));
    }

    protected void deleteWhere(QueryCache target, String field, Object value) {
        synchronized (this) {
            for (User user : snapshot(field, value)) table.remove(user.id());
        }
        target.invalidateRows(Set.of(CacheRowChange.write(bucket(field, value), Set.of())));
    }

    /** insert：withId=false 模拟自增主键，withStatus=false 模拟使用数据库默认值。 */
    protected int insert(QueryCache target, String username, int status, boolean withId, boolean withStatus) {
        int id;
        synchronized (this) {
            id = ++nextId;
            table.put(id, new User(id, username, withStatus ? status : 0));
        }
        Set<CachePartition> buckets = new LinkedHashSet<>();
        Set<String> fields = new LinkedHashSet<>();
        if (withId) { buckets.add(bucket("id", id)); fields.add("id"); }
        buckets.add(bucket("username", username));
        fields.add("username");
        if (withStatus) { buckets.add(bucket("status", status)); fields.add("status"); }
        target.invalidateRows(Set.of(CacheRowChange.insert(USERS, buckets, fields)));
        return id;
    }

    protected void insertWithId(QueryCache target, int id, String username, int status) {
        synchronized (this) {
            table.put(id, new User(id, username, status));
        }
        target.invalidateRows(Set.of(CacheRowChange.insert(USERS,
                Set.of(bucket("id", id), bucket("username", username), bucket("status", status)),
                Set.of("id", "username", "status"))));
    }

    // ---------------------------------------------------------------- 场景表

    @Test void updateByIdWithoutChangingUsernameOnlyDropsEntriesContainingThatRow() {
        warm("username", "123456", "username", "other", "id", 1, "id", 2, "status", 2);
        updateById(cache, 1, Map.of("status", 5));
        assertFalse(hit("username", "123456"), "username='123456' 包含 id=1，必须失效");
        assertFalse(hit("id", 1));
        assertTrue(hit("username", "other"), "不包含 id=1 的条目保留");
        assertTrue(hit("id", 2));
        assertFalse(hit("status", 2), "SET 的字段整体失效：status 的所有条件值");
    }

    @Test void updateThatChangesUsernameDropsAllUsernameEntries() {
        warm("username", "123456", "username", "other", "username", "nobody", "id", 1, "id", 3);
        updateById(cache, 2, Map.of("username", "renamed"));
        assertFalse(hit("username", "other"));
        assertFalse(hit("username", "123456"), "username 被修改：所有 username 条件值都可能变化");
        assertFalse(hit("username", "nobody"), "原来为空的 username 也可能因为改名而有结果");
        assertTrue(hit("id", 1), "id=1 与这次写入无关");
        assertTrue(hit("id", 3));
        assertEquals(1, query("username", "renamed").users().size());
    }

    @Test void insertWithIdOnlyDropsTheInsertedValues() {
        warm("id", 1, "id", 5, "username", "123456", "username", "abc", "status", 1, "status", 2);
        insertWithId(cache, 5, "abc", 1);
        assertFalse(hit("id", 5), "原本为空的 id=5 必须看到新行");
        assertEquals(1, query("id", 5).users().size());
        assertFalse(hit("username", "abc"));
        assertFalse(hit("status", 1));
        assertTrue(hit("id", 1));
        assertTrue(hit("username", "123456"));
        assertTrue(hit("status", 2));
    }

    @Test void insertWithGeneratedIdDropsEmptyPrimaryKeyResults() {
        warm("id", 1, "id", 1001, "username", "123456");
        int id = insert(cache, "generated", 1, false, true);
        assertEquals(1001, id);
        assertFalse(hit("id", 1001), "自增主键事先未知：空结果必须失效");
        assertEquals(1, query("id", 1001).users().size());
        assertTrue(hit("id", 1));
        assertTrue(hit("username", "123456"));
    }

    @Test void insertWithoutAFieldDropsThatWholeField() {
        warm("status", 0, "status", 2, "username", "123456");
        insert(cache, "defaulted", 0, true, false);
        assertFalse(hit("status", 0), "未提供的字段由数据库默认值决定：整个字段失效");
        assertFalse(hit("status", 2));
        assertTrue(hit("username", "123456"));
    }

    @Test void deleteByIdOnlyDropsEntriesContainingThatRow() {
        warm("username", "123456", "username", "other", "id", 1, "id", 2, "status", 1, "status", 2);
        deleteWhere(cache, "id", 1);
        assertFalse(hit("username", "123456"));
        assertFalse(hit("id", 1));
        assertFalse(hit("status", 1), "status=1 包含 id=1");
        assertTrue(hit("username", "other"));
        assertTrue(hit("id", 2));
        assertTrue(hit("status", 2));
    }

    @Test void writeByNonKeyConditionDropsEverythingButExactConditionValues() {
        warm("status", 1, "status", 2, "id", 1, "username", "third");
        updateWhere(cache, "status", 2, Map.of("username", "x"));
        assertFalse(hit("status", 2));
        assertTrue(hit("status", 1), "同一字段的其他值不受影响");
        assertFalse(hit("id", 1), "不知道改了哪些行：其他字段整体失效");
        assertFalse(hit("username", "third"));
    }

    @Test void tableFallbackDropsEverything() {
        warm("status", 1, "id", 1, "username", "123456");
        cache.invalidatePartitionTables(Set.of(USERS));
        assertFalse(hit("status", 1));
        assertFalse(hit("id", 1));
        assertFalse(hit("username", "123456"));
    }

    @Test void legacyPartitionInvalidationStaysSafe() {
        warm("status", 1, "status", 2, "id", 1);
        cache.invalidatePartitions(Set.of(bucket("status", 2)));
        assertFalse(hit("status", 2));
        assertTrue(hit("status", 1));
        assertFalse(hit("id", 1), "只知道条件值时按非主键写入保守处理");
    }

    @Test void invalidateAllDropsEverything() {
        warm("status", 1, "id", 1);
        cache.invalidateAll();
        assertFalse(hit("status", 1));
        assertFalse(hit("id", 1));
    }

    @Test void largeResultsDependOnEveryWrite() {
        for (int i = 10; i < 110; i++) put(new User(i, "bulk" + i, 7));
        warm("status", 7, "id", 1);
        updateById(cache, 2, Map.of("username", "elsewhere"));
        assertFalse(hit("status", 7), "超过行数上限的结果不登记具体行，任何写入都失效");
        assertTrue(hit("id", 1));
    }

    @Test void unwrittenEntriesStayCachedIndefinitely() {
        warm("username", "123456", "id", 1);
        for (int i = 0; i < 50; i++) {
            assertTrue(hit("username", "123456"));
            assertTrue(hit("id", 1));
        }
        updateById(cache, 3, Map.of("status", 9));
        assertTrue(hit("username", "123456"), "其他行的写入不影响");
        assertTrue(hit("id", 1));
    }

    // ---------------------------------------------------------------- 回源期间的并发写入

    @Test void writeToAReturnedRowDuringLoadPreventsCaching() {
        Read read = query(cache, "username", "123456", () -> updateById(cache, 1, Map.of("status", 8)));
        assertFalse(read.hit());
        assertFalse(hit("username", "123456"), "回源结果已过期，不能被缓存");
        assertEquals(8, query("username", "123456").users().getFirst().status());
    }

    @Test void writeToAnotherRowDuringLoadStillCaches() {
        query(cache, "username", "123456", () -> updateById(cache, 3, Map.of("status", 8)));
        assertTrue(hit("username", "123456"), "无关行的写入不影响登记");
    }

    @Test void writeThatMovesARowIntoTheResultDuringLoadPreventsCaching() {
        query(cache, "username", "123456", () -> updateById(cache, 2, Map.of("username", "123456")));
        assertFalse(hit("username", "123456"));
        assertEquals(2, query("username", "123456").users().size());
    }

    @Test void insertDuringEmptyLoadPreventsCaching() {
        query(cache, "id", 1001, () -> insert(cache, "late", 1, false, true));
        assertFalse(hit("id", 1001), "空结果回源期间插入了自增主键的行");
        assertEquals(1, query("id", 1001).users().size());
    }

    @Test void anyWriteDuringLargeLoadPreventsCaching() {
        for (int i = 10; i < 110; i++) put(new User(i, "bulk" + i, 7));
        query(cache, "status", 7, () -> updateById(cache, 3, Map.of("username", "z")));
        assertFalse(hit("status", 7));
    }

    // ---------------------------------------------------------------- 随机操作：每次查询都必须与数据库一致

    @Test void randomOperationsNeverReturnStaleResults() {
        Random random = new Random(42);
        String[] names = {"123456", "other", "third", "a", "b"};
        int hits = 0;
        for (int step = 0; step < 3000; step++) {
            int op = random.nextInt(10);
            if (op < 6) {
                String field = new String[]{"id", "username", "status"}[random.nextInt(3)];
                Object value = switch (field) {
                    case "id" -> random.nextInt(8);
                    case "username" -> names[random.nextInt(names.length)];
                    default -> random.nextInt(4);
                };
                Read read = query(field, value);
                assertEquals(snapshot(field, value), read.users(), "第 " + step + " 步 " + field + "=" + value);
                if (read.hit()) hits++;
            } else if (op == 6) {
                Map<String, Object> set = new HashMap<>();
                if (random.nextBoolean()) set.put("status", random.nextInt(4));
                if (random.nextInt(3) == 0) set.put("username", names[random.nextInt(names.length)]);
                if (set.isEmpty()) set.put("status", 0);
                updateById(cache, random.nextInt(8), set);
            } else if (op == 7) {
                updateWhere(cache, "status", random.nextInt(4), Map.of("status", random.nextInt(4)));
            } else if (op == 8) {
                int id = random.nextInt(8);
                if (random.nextBoolean()) deleteWhere(cache, "id", id);
                else if (!snapshotContains(id)) insertWithId(cache, id, names[random.nextInt(names.length)], random.nextInt(4));
            } else {
                deleteWhere(cache, "username", names[random.nextInt(names.length)]);
            }
        }
        assertTrue(hits > 200, "随机读写下仍应有可观的命中，实际 " + hits);
    }

    private synchronized boolean snapshotContains(int id) {
        return table.containsKey(id);
    }

    /**
     * 多线程：写线程不断把某行的 status 加一并在“提交”后失效；读线程记下读之前已提交的值，
     * 读到的值不能比它小（否则就是读到了提交前的旧缓存）。
     */
    @Test void concurrentReadersNeverSeeValuesOlderThanTheLastCommit() throws Exception {
        int rowsCount = 4;
        synchronized (this) {
            table.clear();
            for (int i = 1; i <= rowsCount; i++) table.put(i, new User(i, "user" + i, 0));
        }
        AtomicLongArray committed = new AtomicLongArray(rowsCount + 1);
        List<String> failures = new CopyOnWriteArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1500);
        CountDownLatch done = new CountDownLatch(8);
        QueryCache other = peer() == null ? cache : peer();
        for (int t = 0; t < 8; t++) {
            int worker = t;
            pool.execute(() -> {
                Random random = new Random(worker);
                try {
                    while (System.nanoTime() < deadline && failures.isEmpty()) {
                        int id = 1 + random.nextInt(rowsCount);
                        if (worker < 2) {
                            int next;
                            synchronized (this) {
                                User user = table.get(id);
                                next = user.status() + 1;
                                table.put(id, new User(id, user.username(), next));
                            }
                            QueryCache writer = worker == 0 ? cache : other;
                            writer.invalidateRows(Set.of(CacheRowChange.write(bucket("id", id), Set.of("status"))));
                            committed.accumulateAndGet(id, next, Math::max);
                        } else {
                            long before = committed.get(id);
                            boolean byName = random.nextBoolean();
                            QueryCache reader = worker % 2 == 0 ? cache : other;
                            Read read = query(reader, byName ? "username" : "id", byName ? "user" + id : id, null);
                            if (read.users().size() != 1 || read.users().getFirst().status() < before) {
                                failures.add("读到旧值 id=" + id + " 已提交=" + before + " 读到=" + read.users());
                            }
                        }
                    }
                } catch (Throwable error) {
                    failures.add(error.toString());
                } finally {
                    done.countDown();
                }
            });
        }
        assertTrue(done.await(30, TimeUnit.SECONDS));
        pool.shutdownNow();
        assertTrue(failures.isEmpty(), () -> failures.subList(0, Math.min(5, failures.size())).toString());
    }
}
