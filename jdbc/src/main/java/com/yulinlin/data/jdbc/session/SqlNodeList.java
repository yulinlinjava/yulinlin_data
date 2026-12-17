package com.yulinlin.data.jdbc.session;

import java.util.*;

public class SqlNodeList {


    private boolean update;

    private SqlNodeList(boolean update) {
        this.update = update;
    }

    public boolean isUpdate() {
        return update;
    }

    private Map<String,List<SqlNode>> map = new HashMap<>();

    public SqlNodeList addAll(List<SqlNode> nodes){

        for (SqlNode node : nodes) {
            add(node);
        }
        return this;
    }
    public SqlNodeList add(SqlNode node){
        List<SqlNode> nodes =   map.get(node.getSql());
        if(nodes == null){
            nodes = new ArrayList<>();
            map.put(node.getSql(),nodes);
        }
        nodes.add(node);
        return this;
    }


    public Map<String, List<SqlNode>> getBatch() {
        return map;
    }

    //是否批量
    public boolean isBatch(){

        return map.size() == 1;
    }

    public SqlNode getOne(){
        for (Map.Entry<String, List<SqlNode>> entry : map.entrySet()) {
            return entry.getValue().get(0);
        }

        return null;
    }

    public void close(){
        map.clear();
    }

    /** 每次返回新实例：原先按线程复用同一实例，同线程重入写入时内层 close 会清掉外层尚未执行的语句。 */
    public static SqlNodeList newUpdate(){
        return new SqlNodeList(true);
    }

    public static SqlNodeList newQuery(){
        return new SqlNodeList(false);
    }

}
