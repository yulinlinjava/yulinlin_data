package com.yulinlin.mcp.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.common.model.ModelSelectWrapper;
import com.yulinlin.data.core.anno.JoinCluster;
import com.yulinlin.data.core.model.BaseModelSelectWrapper;
import com.yulinlin.data.core.session.SessionUtil;
import java.util.List;
import java.util.Objects;

/** 各 ORM 存储共用：数据源组解析、建表、按 applicationId 隔离的主库查询、JSON 列编解码。 */
abstract class OrmSupport {
    protected final ObjectMapper json;
    protected final String applicationId;
    private final String configuredGroup;
    protected String group;

    OrmSupport(ObjectMapper json, String applicationId, String group) {
        this.json = Objects.requireNonNull(json, "json");
        if (applicationId == null || applicationId.isBlank()) throw new IllegalArgumentException("applicationId 不能为空");
        this.applicationId = applicationId;
        this.configuredGroup = group == null || group.isBlank() ? null : group;
    }

    protected void initialize(Class<?> entity) {
        if (configuredGroup == null && SessionUtil.route().sessionSize() != 1)
            throw new IllegalStateException("多个数据源时必须指定 yulinlin.mcp.store.group");
        var session = SessionUtil.route().session(configuredGroup);
        group = session.group();
        session.initializeSchema(List.of(entity));
    }

    /** 主库、不走实体缓存、按 applicationId 过滤。 */
    protected <E> BaseModelSelectWrapper<E> select(Class<E> type) {
        var q = ModelSelectWrapper.newInstance(group(), type).cache(false).autoUpdate(false);
        q.getRequest().setCluster(JoinCluster.master);
        return q.eq("applicationId", applicationId);
    }

    protected String group() {
        if (group == null) throw new IllegalStateException(getClass().getSimpleName() + " 尚未 initialize()");
        return group;
    }

    protected String write(Object value) {
        try { return json.writeValueAsString(value); }
        catch (Exception e) { throw new IllegalStateException("MCP 数据编码失败", e); }
    }

    protected <T> T read(String value, TypeReference<T> type, T empty) {
        if (value == null || value.isBlank()) return empty;
        try { return json.readValue(value, type); }
        catch (Exception e) { throw new IllegalStateException("MCP 数据损坏", e); }
    }

    protected static long n(Long value) { return value == null ? 0 : value; }
}
