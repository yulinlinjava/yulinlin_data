package com.yulinlin.data.mcp.store;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.core.loadbalan.RandomLoadBalance;
import com.yulinlin.data.core.proxy.EntityProxyService;
import com.yulinlin.data.core.session.RouteSession;
import com.yulinlin.data.core.session.SessionUtil;
import com.yulinlin.data.core.wrapper.factory.WrapperFactoryImpl;
import com.yulinlin.data.core.wrapper.impl.*;
import com.yulinlin.data.jdbc.h2.H2Session;
import com.yulinlin.data.jdbc.h2.coder.H2CoderManager;
import com.yulinlin.data.jdbc.session.JdbcSession;
import org.h2.jdbcx.JdbcDataSource;
import java.util.UUID;

/** 每个测试一个独立的 H2 内存库，挂到全局 SessionUtil 路由上；close 时恢复原路由。 */
final class OrmTestDatabase implements AutoCloseable {
    static final String GROUP = "mcp-test";
    static final ObjectMapper JSON = tools.jackson.databind.json.JsonMapper.builder().findAndAddModules().build();
    private final RouteSession previous = SessionUtil.route();
    private final JdbcSession session;

    OrmTestDatabase() {
        var ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:mcp_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        session = new H2Session(ds);
        session.setCoderManager(new H2CoderManager());
        session.setGroup(GROUP);
        session.setProxyService(EntityProxyService.newInstance());
        var route = RouteSession.builder().proxyService(EntityProxyService.newInstance()).build();
        route.setLoadBalance(new RandomLoadBalance());
        route.registerSession(session);
        route.setWrapperFactory(WrapperFactoryImpl.newInstance(InsertWrapper.class, UpdateWrapper.class,
                DeleteWrapper.class, SelectWrapper.class, GroupWrapper.class));
        new SessionUtil(route);
    }

    @Override
    public void close() {
        session.getThreadPoolExecutor().shutdownNow();
        new SessionUtil(previous);
    }
}
