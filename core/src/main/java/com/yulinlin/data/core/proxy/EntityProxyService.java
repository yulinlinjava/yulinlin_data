package com.yulinlin.data.core.proxy;

import com.yulinlin.data.core.request.QueryRequest;
import com.yulinlin.data.core.session.DataProperties;
import com.yulinlin.data.core.session.SessionUtil;

import com.yulinlin.data.lang.context.ThreadContexts;
import com.yulinlin.data.lang.context.ThreadCounter;

import java.util.List;

public class EntityProxyService {

    private final EntityProxyFactory factory;
    private final DataProperties properties;
    /** 注解方法的作用域开关，不保存事务上下文或代理修改记录。 */
    private final ThreadCounter autoUpdateDepth = ThreadContexts.counter("EntityProxyService.autoUpdateDepth");

    private EntityProxyService(EntityProxyFactory factory, DataProperties properties) {
        this.factory = factory;
        this.properties = properties;
    }

    public static EntityProxyService newInstance(){
        return newInstance(new DataProperties());
    }

    public static EntityProxyService newInstance(DataProperties properties) {
        return new EntityProxyService(new EntityProxyFactory(),
                properties == null ? new DataProperties() : properties);
    }

    public void enterAutoUpdate() {
        autoUpdateDepth.increment();
    }

    public void exitAutoUpdate() {
        autoUpdateDepth.decrement();
    }

    public boolean isAutoUpdate(QueryRequest<?> request) {
        Boolean override = request.getAutoUpdate();
        return override != null ? override : autoUpdateDepth.get() > 0 || properties.isAutoUpdate();
    }

    public boolean requiresTransaction(QueryRequest<?> request) {
        return isAutoUpdate(request) && factory.supportsAutoUpdate(request.getEntityClass());
    }

    public <E> List<E> enhance(String source, QueryRequest<E> request, List<E> data) {
        EntityProxyFactory.CacheContext cache = new EntityProxyFactory.CacheContext(
                request.getCacheMode(), request.getCacheTtl());
        return factory.enhance(source, data, isAutoUpdate(request), cache);
    }

    /**
     * 得到一个代理
     * @param data
     * @return
     */
   public   Object getLazyProxy(Object data){
       return factory.getLazyProxy(SessionUtil.nowSession(), data);
   }


   public <E> List<E> getLazyProxyList(List<E> data){
       return factory.getLazyProxyList(SessionUtil.nowSession(), data,
               EntityProxyFactory.CacheContext.DISABLED);
   }

    public   Object getSyncProxy(Object data){
        return factory.getManagedProxy(SessionUtil.nowSession(), data);
    }


    public List<Object> getSyncProxyList(List<?> data){
        return (List<Object>) (List<?>) factory.getManagedProxyList(SessionUtil.nowSession(), data,
                EntityProxyFactory.CacheContext.DISABLED);
    }

    /** @deprecated 生命周期由 RouteSession 统一控制。 */
    @Deprecated
    public void startTransaction() {
        factory.startTransaction();

    }

    @Deprecated
    public void commitTransaction() {
        factory.commitTransaction();
    }

    @Deprecated
    public void rollbackTransaction() {
        factory.rollbackTransaction();
    }

    @Deprecated public void afterCompletion() { factory.afterCompletion(); }
}

