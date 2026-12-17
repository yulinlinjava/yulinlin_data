package com.yulinlin.data.common.service;

import com.yulinlin.data.common.domain.po.OrderItem;
import com.yulinlin.data.common.domain.po.PagePo;
import com.yulinlin.data.common.model.AbstractModel;
import com.yulinlin.data.common.model.ModelDeleteWrapper;
import com.yulinlin.data.common.model.ModelInsertWrapper;
import com.yulinlin.data.common.model.ModelSelectWrapper;
import com.yulinlin.data.common.model.ModelUpdateWrapper;
import com.yulinlin.data.lang.reflection.GenericUtil;
import com.yulinlin.data.lang.reflection.ReflectionUtil;
import com.yulinlin.data.lang.util.Page;
import org.springframework.aop.support.AopUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Stateless CRUD mixin for common models. Transaction boundaries belong to the concrete service. */
public interface ISuperService<E extends AbstractModel<E>> {

    default E findById(Object id) {
        return ModelSelectWrapper.newInstance(getEntityClass()).eq(id).selectOne();
    }

    default List<E> findByIdIn(List<?> ids) {
        Objects.requireNonNull(ids, "ids");
        if (ids.isEmpty()) return List.of();
        return ModelSelectWrapper.newInstance(getEntityClass()).in(ids).selectList();
    }

    default int insertOne(E obj) {
        return insertList(List.of(Objects.requireNonNull(obj, "obj")));
    }

    default int insertList(List<E> coll) {
        Objects.requireNonNull(coll, "coll");
        if (coll.isEmpty()) return 0;
        return ModelInsertWrapper.newInstance(coll).execute();
    }

    default int deleteById(String id) {
        return deleteByIdIn(List.of(Objects.requireNonNull(id, "id")));
    }

    default int deleteByIdIn(List<String> ids) {
        Objects.requireNonNull(ids, "ids");
        if (ids.isEmpty()) return 0;
        return ModelDeleteWrapper.newInstance(getEntityClass()).in(ids).execute();
    }

    default int updateOne(E obj) {
        return updateList(List.of(Objects.requireNonNull(obj, "obj")));
    }

    default int updateList(List<E> list) {
        Objects.requireNonNull(list, "list");
        if (list.isEmpty()) return 0;
        return ModelUpdateWrapper.newInstance(list).execute();
    }

    default int save(E obj) {
        return saveList(List.of(Objects.requireNonNull(obj, "obj")));
    }

    default int saveList(List<E> coll) {
        Objects.requireNonNull(coll, "coll");
        if (coll.isEmpty()) return 0;
        int total = 0;
        for (Map.Entry<Boolean, List<E>> entry : groupForSave(coll).entrySet()) {
            total += entry.getKey() ? updateList(entry.getValue()) : insertList(entry.getValue());
        }
        return total;
    }

    /**
     * Splits models into existing (true) and new (false) primary keys for {@link #saveList(List)}.
     * Implementations may override this hook when existence is resolved by another strategy.
     */
    default Map<Boolean, List<E>> groupForSave(List<E> coll) {
        List<Object> ids = coll.stream()
                .map(row -> row.primaryKeyValue())
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) return Map.of(false, coll);

        Set<Object> existingIds = new HashSet<>();
        for (E row : findByIdIn(ids)) existingIds.add(row.primaryKeyValue());
        return coll.stream().collect(Collectors.groupingBy(
                row -> existingIds.contains(row.primaryKeyValue())));
    }

    default List<E> all() {
        return ModelSelectWrapper.newInstance(getEntityClass()).selectList();
    }

    default Page<E> page(PagePo po) {
        Objects.requireNonNull(po, "po");
        Class<E> entityClass = getEntityClass();
        validateConditions(entityClass, po.getAnd(), "and");
        validateConditions(entityClass, po.getOr(), "or");
        if (po.getOrderList() != null) {
            for (int i = 0; i < po.getOrderList().size(); i++) {
                OrderItem item = po.getOrderList().get(i);
                if (item == null) throw new IllegalArgumentException("orderList[" + i + "] 不能为空");
                validateFieldName(entityClass, item.getName(), "orderList[" + i + "].name");
            }
        }
        return ModelSelectWrapper.newInstance(entityClass, po)
                .and(wrapper -> {
                    if (po.getAnd() != null) {
                        for (PagePo.Field field : po.getAnd()) {
                            wrapper.condition(field.getName(), field.getCondition(), field.getValue());
                        }
                    }
                })
                .or(wrapper -> {
                    if (po.getOr() != null) {
                        for (PagePo.Field field : po.getOr()) {
                            wrapper.condition(field.getName(), field.getCondition(), field.getValue());
                        }
                    }
                })
                .page(po.getPageNumber(), po.getPageSize())
                .orderBy(order -> {
                    if (po.getOrderList() != null) {
                        for (OrderItem item : po.getOrderList()) {
                            order.orderBy(item.getName(), item.isAsc());
                        }
                    }
                })
                .selectPage();
    }

    private static void validateConditions(Class<?> entityClass, List<PagePo.Field> fields, String source) {
        if (fields == null) return;
        for (int i = 0; i < fields.size(); i++) {
            PagePo.Field field = fields.get(i);
            String location = source + "[" + i + "]";
            if (field == null) throw new IllegalArgumentException(location + " 不能为空");
            validateFieldName(entityClass, field.getName(), location + ".name");
            if (field.getCondition() == null)
                throw new IllegalArgumentException(location + ".condition 不能为空");
        }
    }

    /** 客户端只能选择实体属性；反射工具内部缓存元数据，包含继承字段并排除静态字段。 */
    private static void validateFieldName(Class<?> entityClass, String name, String location) {
        if (!ReflectionUtil.hasField(entityClass, name))
            throw new IllegalArgumentException(location + " 必须是实体 " + entityClass.getSimpleName() + " 的属性名");
    }

    @SuppressWarnings("unchecked")
    default Class<E> getEntityClass() {
        Class<?> serviceType = AopUtils.getTargetClass(this);
        Class<?> type = GenericUtil.getGeneric(serviceType, ISuperService.class, 0);
        if (type == null) {
            throw new IllegalStateException("Cannot resolve service entity type: " + serviceType.getName());
        }
        return (Class<E>) type;
    }

    default E newInstance() {
        return ReflectionUtil.newInstance(getEntityClass());
    }
}
