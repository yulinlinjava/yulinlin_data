package com.yulinlin.data.core.session;

import com.yulinlin.data.core.anno.JoinCluster;
import com.yulinlin.data.core.loadbalan.LoadBalance;
import com.yulinlin.data.core.wrapper.IWrapperFactory;

import com.yulinlin.data.lang.context.ThreadContexts;
import com.yulinlin.data.lang.context.ThreadStack;
import java.util.List;
import java.util.Set;

public class RegisterSession {


    private LoadBalance loadBalance;

    private IWrapperFactory wrapperFactory;

    public IWrapperFactory getWrapperFactory() {
        return wrapperFactory;
    }

    // 无事务时也可使用的选库作用域，不是事务上下文。
    private final ThreadStack<EntitySession> threadLocal = ThreadContexts.stack("RegisterSession.sessionScope");

    public  void registerSession(List<EntitySession> list){
        for (EntitySession session : list) {
            registerSession(session);
        }
    }

    public  void registerSession(EntitySession session){
        loadBalance.register(session);
    }

    protected EntitySession enlist(EntitySession session) {
        return session;
    }

    /** 基础注册器只选库；RouteSession 覆盖此入口维护事务内的节点亲和性。 */
    protected EntitySession resolveSession(String group, JoinCluster cluster) {
        return loadBalance.loadBalance(group, cluster);
    }

    public  void remove(EntitySession session){
        loadBalance.remove(session);
    }


    public  void pushSession(String code) {
        pushSession(code,JoinCluster.master);
    }
    public  void pushSession(EntitySession session) {
        threadLocal.push(session);
    }
    public  void pushSession(String code, JoinCluster tag){
        EntitySession session  =  session(code,tag);
        threadLocal.push(session);
    }

    public  void popSession(){
        threadLocal.pop();
    }

    public  void clear(){
    }


    public  EntitySession session(){
        return session(null,JoinCluster.master);
    }

    public  EntitySession session(String code){

        return session(code,JoinCluster.master);
    }

    public  EntitySession session(String code,JoinCluster tag){
        return enlist(selectSession(code, tag));
    }

    /** 只选择候选节点；RouteSession 在 before 过滤器确定最终路由后才绑定资源。 */
    protected EntitySession selectSession(String code, JoinCluster tag) {
        if(code == null || code.isBlank()){
            if(!threadLocal.isEmpty()){
               return threadLocal.peek();
            }else {
                code = defaultSessionGroup();
            }
        }
        if(tag == null){
            tag = JoinCluster.master;
        }

        EntitySession session = resolveSession(code, tag);

        return session;

    }



    private String defaultSessionGroup() {
        return loadBalance.defaultGroup();
    }

    public  int sessionSize(){
        return loadBalance.loadBalanceList().size();
    }

    public Set<String> loadBalanceList(){
        return loadBalance.loadBalanceList();
    }

    public void setLoadBalance(LoadBalance loadBalance) {
        this.loadBalance = loadBalance;
    }

    public void setWrapperFactory(IWrapperFactory wrapperFactory) {
        this.wrapperFactory = wrapperFactory;
    }
}
