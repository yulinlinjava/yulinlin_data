package com.yulinlin.data.common;

import com.yulinlin.data.common.domain.ITreeNode;
import com.yulinlin.data.common.domain.enums.EnumItem;
import com.yulinlin.data.common.domain.enums.EnumUtil;
import com.yulinlin.data.common.domain.enums.SuperEnum;
import com.yulinlin.data.common.domain.po.PagePo;
import com.yulinlin.data.common.util.AntPathUtil;
import com.yulinlin.data.common.util.TreeUtil;
import com.yulinlin.data.core.anno.ConditionEnum;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CommonUtilTest {

    @Test
    void antPathMatchesWildcardsAndExtractsVariables() {
        assertTrue(AntPathUtil.match("/api/**", "/api/user/1"));
        assertTrue(AntPathUtil.match("/api/*/info", "/api/user/info"));
        assertFalse(AntPathUtil.match("/api/*/info", "/api/user/1/info"));
        assertFalse(AntPathUtil.match("/admin/**", "/api/admin"));

        Map<String, String> vars = AntPathUtil.extractUriTemplateVariables("/user/{id}/order/{no}", "/user/42/order/A-7");
        assertEquals(Map.of("id", "42", "no", "A-7"), vars);
    }

    @Test
    void buildTreeAttachesChildrenAndKeepsOrphansAsRoots() {
        Node root = new Node("1", "0", 2);
        Node a = new Node("2", "1", 3);
        Node b = new Node("3", "1", 1);
        Node grandChild = new Node("4", "2", 0);
        Node orphan = new Node("9", "missing", 5);

        List<Node> roots = TreeUtil.buildTree(new ArrayList<>(List.of(grandChild, a, root, b, orphan)));

        assertEquals(List.of(root, orphan), roots);
        assertEquals(List.of(a, b), root.children);
        assertEquals(List.of(grandChild), a.children);
        assertTrue(b.children.isEmpty());
    }

    @Test
    void sortOrdersEveryLevelOfTheTree() {
        Node root = new Node("1", "0", 2);
        Node a = new Node("2", "1", 3);
        Node b = new Node("3", "1", 1);
        Node other = new Node("5", "0", 1);
        List<Node> roots = TreeUtil.buildTree(new ArrayList<>(List.of(root, a, b, other)));

        TreeUtil.sort(roots, Comparator.comparingInt(n -> n.order));

        assertEquals(List.of(other, root), roots);
        assertEquals(List.of(b, a), root.children);
    }

    @Test
    void enumUtilExposesLabelValueAndData() {
        List<EnumItem> fromVarargs = EnumUtil.getEnumList(Color.RED, Color.BLUE);
        List<EnumItem> fromClass = EnumUtil.getEnumList(Color.class);
        List<EnumItem> fromCollection = EnumUtil.getEnumList(List.of(Color.BLUE));

        assertEquals(2, fromVarargs.size());
        assertEquals("红", fromVarargs.get(0).getLabel());
        assertEquals(1, fromVarargs.get(0).getValue());
        assertEquals("#f00", fromVarargs.get(0).getData());
        assertEquals(List.of("红", "蓝"), fromClass.stream().map(EnumItem::getLabel).toList());
        assertEquals(2, fromCollection.get(0).getValue());
    }

    @Test
    void pagePoDefaultsAndConditionBuilders() {
        PagePo po = new PagePo();
        assertEquals(1, po.getPageNumber());
        assertEquals(15, po.getPageSize());

        po.and("name", ConditionEnum.eq, "x").and("age", ConditionEnum.gt, 3).or("code", ConditionEnum.in, List.of(1, 2));

        assertEquals(2, po.getAnd().size());
        assertEquals("age", po.getAnd().get(1).getName());
        assertEquals(ConditionEnum.gt, po.getAnd().get(1).getCondition());
        assertEquals(3, po.getAnd().get(1).getValue());
        assertEquals(1, po.getOr().size());
        assertEquals(ConditionEnum.in, po.getOr().get(0).getCondition());
    }

    enum Color implements SuperEnum<Integer> {
        RED("红", 1, "#f00"), BLUE("蓝", 2, "#00f");

        final String label;
        final Integer value;
        final String data;

        Color(String label, Integer value, String data) {
            this.label = label;
            this.value = value;
            this.data = data;
        }

        public String getLabel() { return label; }
        public Integer getValue() { return value; }
        public Object getData() { return data; }
    }

    static class Node implements ITreeNode<Node> {
        final String id;
        final String parentId;
        final int order;
        final List<Node> children = new ArrayList<>();

        Node(String id, String parentId, int order) {
            this.id = id;
            this.parentId = parentId;
            this.order = order;
        }

        public String getId() { return id; }
        public String getParentId() { return parentId; }
        public void addChildren(Node node) { children.add(node); }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public void sort(Comparator<ITreeNode> comparator) {
            children.sort((Comparator) comparator);
            children.forEach(c -> c.sort(comparator));
        }

        @Override
        public String toString() { return id; }
    }
}
