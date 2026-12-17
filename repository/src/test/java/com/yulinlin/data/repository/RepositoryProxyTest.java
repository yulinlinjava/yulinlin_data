package com.yulinlin.data.repository;

import com.yulinlin.data.core.anno.JoinCache;
import com.yulinlin.data.core.anno.JoinMeta;
import com.yulinlin.data.core.anno.JoinTable;
import com.yulinlin.data.core.filter.IFilterManager;
import com.yulinlin.data.core.loadbalan.RandomLoadBalance;
import com.yulinlin.data.core.proxy.EntityProxyService;
import com.yulinlin.data.core.session.RouteSession;
import com.yulinlin.data.core.session.SessionUtil;
import com.yulinlin.data.core.wrapper.factory.WrapperFactoryImpl;
import com.yulinlin.data.core.wrapper.impl.*;
import com.yulinlin.data.jdbc.h2.H2Session;
import com.yulinlin.data.jdbc.h2.coder.H2CoderManager;
import com.yulinlin.data.repository.dao.BaseRepository;
import com.yulinlin.data.repository.proxy.MethodParseManager;
import com.yulinlin.data.repository.session.RepositorySession;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.sql.Connection;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Repository 接口代理：方法名解析成条件，在真实 H2 上执行增删改查。 */
@ResourceLock("SessionUtil.route")
class RepositoryProxyTest {

    @JoinTable("repo_users")
    public static class User {
        @JoinMeta(primaryKey = true)
        private Integer id;
        private String name;
        private Integer age;

        public User() { }
        User(Integer id, String name, Integer age) { this.id = id; this.name = name; this.age = age; }

        public Integer getId() { return id; }
        public void setId(Integer id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Integer getAge() { return age; }
        public void setAge(Integer age) { this.age = age; }
    }

    public interface UserRepository extends BaseRepository<User> {
        List<User> findByNameEq(String name);
        User selectByNameEqAndAgeGt(String name, Integer age);
        List<User> searchByAgeGte(Integer age);
        List<User> findByAgeLtOrNameEq(Integer age, String name);
        List<User> findByNameLikeRight(String prefix);
        List<User> findByAgeIsNull();
        int removeByAgeLte(Integer age);
        int updateByNameEq(User patch, String name);
        List<User> findByNameLikeRightAndAgeGtOrAgeIsNull(String prefix, Integer age);
        List<User> findByNotNameEqAndAgeGte(String name, Integer age);
        List<User> findByNameEqAge(String name);
        List<User> findByAgeGt();
        default long countAdults() { return searchByAgeGte(18).size(); }
    }

    public interface BadCacheOnWrite extends BaseRepository<User> {
        @JoinCache
        int deleteByNameEq(String name);
    }

    @JoinCache(ttl = 0)
    public interface BadTtl extends BaseRepository<User> { }

    public static class NotAnInterface { }

    RouteSession previous;
    RouteSession route;
    H2Session session;
    Connection anchor;
    UserRepository users;

    @BeforeEach void open() throws Exception {
        previous = SessionUtil.route();
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:repo_" + UUID.randomUUID());
        anchor = source.getConnection();
        try (var s = anchor.createStatement()) {
            s.execute("CREATE TABLE \"repo_users\" (\"id\" INTEGER PRIMARY KEY, \"name\" VARCHAR(50), \"age\" INTEGER)");
            s.execute("INSERT INTO \"repo_users\" VALUES (1, 'amy', 30), (2, 'bob', 12), (3, 'anna', 18), (4, 'carl', NULL)");
        }
        session = new H2Session(source);
        session.setGroup("h2");
        session.setCoderManager(new H2CoderManager());
        session.setProxyService(EntityProxyService.newInstance());
        route = RouteSession.builder().proxyService(EntityProxyService.newInstance())
                .filterManager(new IFilterManager() { }).build();
        route.setLoadBalance(new RandomLoadBalance());
        route.registerSession(session);
        route.setWrapperFactory(WrapperFactoryImpl.newInstance(InsertWrapper.class, UpdateWrapper.class,
                DeleteWrapper.class, SelectWrapper.class, GroupWrapper.class));
        new SessionUtil(route);
        users = new RepositorySession(new MethodParseManager()).create(UserRepository.class);
    }

    @AfterEach void close() throws Exception {
        new SessionUtil(previous);
        session.getThreadPoolExecutor().shutdownNow();
        anchor.close();
    }

    static List<Integer> ids(List<User> list) {
        return list.stream().map(User::getId).sorted().toList();
    }

    @Test void baseRepositoryCrudRoundTrip() {
        assertEquals(4, users.findAll().size());
        assertEquals("amy", users.findByIdEq(1).getName());
        assertEquals(List.of(1, 3), ids(users.findByIdIn(List.of(1, 3, 99))));

        assertEquals(1, users.insert(new User(5, "dan", 40)));
        assertEquals(2, users.insertBatch(List.of(new User(6, "eve", 21), new User(7, "fay", 22))));
        assertEquals(7, users.findAll().size());

        User amy = users.findByIdEq(1);
        amy.setAge(31);
        assertEquals(1, users.update(amy));
        assertEquals(31, users.findByIdEq(1).getAge());

        assertEquals(1, users.deleteByIdEq(5));
        assertEquals(2, users.deleteByIdIn(List.of(6, 7)));
        assertNull(users.findByIdEq(5));
        assertEquals(4, users.findAll().size());
    }

    @Test void methodNamesBecomeConditions() {
        assertEquals(List.of(1), ids(users.findByNameEq("amy")));
        assertEquals(1, users.selectByNameEqAndAgeGt("amy", 20).getId());
        assertNull(users.selectByNameEqAndAgeGt("amy", 30));
        assertEquals(List.of(1, 3), ids(users.searchByAgeGte(18)));
        assertEquals(List.of(2, 4), ids(users.findByAgeLtOrNameEq(18, "carl")));
        assertEquals(List.of(1, 3), ids(users.findByNameLikeRight("a")));
        assertEquals(List.of(4), ids(users.findByAgeIsNull()));
        assertEquals(2L, users.countAdults());
    }

    @Test void andBindsTighterThanOrAndNotNegatesTheNextCondition() {
        // (name like 'a%' and age > 20) or age is null
        assertEquals(List.of(1, 4), ids(users.findByNameLikeRightAndAgeGtOrAgeIsNull("a", 20)));
        // not(name = 'amy') and age >= 18
        assertEquals(List.of(3), ids(users.findByNotNameEqAndAgeGte("amy", 18)));
    }

    @Test void malformedMethodNamesFailInsteadOfDroppingConditions() {
        RuntimeException trailing = assertThrows(RuntimeException.class, () -> users.findByNameEqAge("amy"));
        assertTrue(trailing.getMessage().contains("Age"), trailing.getMessage());
        RuntimeException missingArg = assertThrows(RuntimeException.class, () -> users.findByAgeGt());
        assertTrue(missingArg.getMessage().contains("参数"), missingArg.getMessage());
    }

    @Test void deleteAndUpdateByCondition() {
        assertEquals(2, users.removeByAgeLte(18));
        assertEquals(List.of(1, 4), ids(users.findAll()));

        User patch = new User();
        patch.setAge(50);
        assertEquals(1, users.updateByNameEq(patch, "carl"));
        assertEquals(50, users.findByIdEq(4).getAge());
        assertEquals("carl", users.findByIdEq(4).getName());
        assertEquals(30, users.findByIdEq(1).getAge());
    }

    @Test void proxyHandlesObjectMethodsAndIsCachedPerType() {
        RepositorySession repositories = new RepositorySession(new MethodParseManager());
        UserRepository a = repositories.create(UserRepository.class);
        assertSame(a, repositories.create(UserRepository.class));
        assertEquals(a, a);
        assertNotEquals(a, users);
        assertEquals(System.identityHashCode(a), a.hashCode());
        assertTrue(a.toString().contains("UserRepository"));
    }

    @Test void invalidRepositoriesAreRejectedWhenCreated() {
        RepositorySession repositories = new RepositorySession(new MethodParseManager());
        assertThrows(IllegalArgumentException.class, () -> repositories.create(NotAnInterface.class));
        IllegalArgumentException onWrite = assertThrows(IllegalArgumentException.class,
                () -> repositories.create(BadCacheOnWrite.class));
        assertTrue(onWrite.getMessage().contains("write method"), onWrite.getMessage());
        IllegalArgumentException ttl = assertThrows(IllegalArgumentException.class,
                () -> repositories.create(BadTtl.class));
        assertTrue(ttl.getMessage().contains("ttl"), ttl.getMessage());
    }

    @Test void unsupportedOrConditionlessNamesFail() {
        MethodParseManager parser = new MethodParseManager();
        assertThrows(IllegalArgumentException.class, () -> parser.apply("countByName", new Object[0], null, null));
    }

    @Test void factoryResolvesTypeByNameAndCreatesThroughTheSession() {
        RepositoryFactory byName = new RepositoryFactory(UserRepository.class.getName());
        byName.setBeanClassLoader(getClass().getClassLoader());
        byName.setRepositorySession(new RepositorySession(new MethodParseManager()));
        assertEquals(UserRepository.class, byName.getObjectType());
        assertTrue(byName.isSingleton());
        assertInstanceOf(UserRepository.class, byName.getObject());
        assertThrows(IllegalArgumentException.class, () -> new RepositoryFactory(" "));
    }
}
