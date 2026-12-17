package com.yulinlin.data.mcp.boot.annotation;

import com.yulinlin.data.mcp.api.McpCallContext;
import com.yulinlin.data.mcp.api.McpInternal;
import com.yulinlin.data.mcp.api.annotation.McpPrompt;
import com.yulinlin.data.mcp.api.annotation.McpPromptArgument;
import com.yulinlin.data.mcp.api.prompt.*;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.api.security.Subject;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.ResolvableType;
import org.springframework.util.ReflectionUtils;
import java.lang.reflect.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * {@link McpPrompt} 方法组成的 PromptProvider。参数：String 参数、或一个只含 String 组件的 record，另可有一个 McpCallContext；
 * 返回 String / PromptMessage / List&lt;PromptMessage&gt; / PromptResult。签名不合法或重名时启动失败。
 */
@McpInternal
public final class AnnotatedPrompts implements PromptProvider {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{1,128}");

    private enum Kind { STRINGS, RECORD }
    private enum Output { TEXT, MESSAGE, MESSAGES, RESULT }

    private record Entry(PromptDescriptor descriptor, List<String> tools, Object bean, Method callable, Kind kind,
                         Constructor<?> record, int contextIndex, int count, Output output) { }

    private final Map<String, Entry> prompts = new LinkedHashMap<>();

    public synchronized void add(Object bean, Class<?> target, Method method, McpPrompt annotation) {
        String name = annotation.name();
        if (!NAME.matcher(name).matches()) throw new IllegalArgumentException("@McpPrompt name 必须为 1–128 位字母、数字或 _.-: " + method);
        Permission.prompt(name);
        if (annotation.description().isBlank()) throw new IllegalArgumentException("@McpPrompt description is required: " + method);
        if (prompts.containsKey(name)) throw new IllegalArgumentException("Duplicate MCP prompt: " + name);
        if (!Modifier.isPublic(method.getModifiers()) || Modifier.isStatic(method.getModifiers()))
            throw new IllegalArgumentException("@McpPrompt requires a public instance method: " + method);

        var arguments = new ArrayList<PromptArgument>();
        int contextIndex = -1;
        Constructor<?> record = null;
        boolean strings = false;
        var parameters = method.getParameters();
        for (int i = 0; i < parameters.length; i++) {
            var type = parameters[i].getType();
            if (type == McpCallContext.class) {
                if (contextIndex >= 0) throw invalid(method, "至多一个 McpCallContext");
                contextIndex = i;
            } else if (type == String.class) {
                if (record != null) throw invalid(method, "String 参数和 record 参数不能混用");
                strings = true;
                arguments.add(argument(parameters[i].getAnnotation(McpPromptArgument.class), parameters[i].getName(), method));
            } else if (type.isRecord()) {
                if (record != null || strings) throw invalid(method, "至多一个 record 参数，且不能和 String 参数混用");
                for (var component : type.getRecordComponents()) {
                    if (component.getType() != String.class) throw invalid(method, "record 组件必须是 String: " + component.getName());
                    arguments.add(argument(component.getAnnotation(McpPromptArgument.class), component.getName(), method));
                }
                record = canonical(type);
            } else {
                throw invalid(method, "不支持的参数类型 " + type.getName() + "（只支持 String、record、McpCallContext）");
            }
        }
        var names = new HashSet<String>();
        for (var argument : arguments) if (!names.add(argument.name())) throw invalid(method, "参数名重复: " + argument.name());

        Output output = output(ResolvableType.forMethodReturnType(method, target), method);
        Method callable = AopUtils.selectInvocableMethod(method, bean.getClass());
        ReflectionUtils.makeAccessible(callable);
        var descriptor = new PromptDescriptor(name, annotation.title().isBlank() ? null : annotation.title(), annotation.description(), arguments);
        prompts.put(name, new Entry(descriptor, List.of(annotation.tools()), bean, callable, record == null ? Kind.STRINGS : Kind.RECORD,
                record, contextIndex, parameters.length, output));
    }

    public synchronized boolean isEmpty() { return prompts.isEmpty(); }

    @Override public synchronized List<PromptDescriptor> list(Subject subject) {
        return prompts.values().stream().map(Entry::descriptor).toList();
    }

    @Override public synchronized boolean handles(String name) { return prompts.containsKey(name); }

    @Override public synchronized List<String> requiredTools(String name) {
        var entry = prompts.get(name);
        return entry == null ? List.of() : entry.tools();
    }

    @Override
    public PromptResult get(Subject subject, String name, Map<String, String> arguments) throws Exception {
        Entry entry;
        synchronized (this) { entry = prompts.get(name); }
        if (entry == null) throw new IllegalArgumentException("未知提示词: " + name);
        var declared = entry.descriptor().arguments();
        var known = new HashSet<String>();
        var values = new ArrayList<String>();
        for (var argument : declared) {
            known.add(argument.name());
            String value = arguments.get(argument.name());
            if (value != null && value.isBlank()) value = null;
            if (value == null && argument.required()) throw new IllegalArgumentException("缺少必填参数: " + argument.name());
            values.add(value);
        }
        for (var key : arguments.keySet()) if (!known.contains(key)) throw new IllegalArgumentException("未知参数: " + key);

        Object[] call = new Object[entry.count()];
        if (entry.kind() == Kind.RECORD) {
            int recordIndex = entry.contextIndex() == 0 && entry.count() == 2 ? 1 : 0;
            call[recordIndex] = entry.record().newInstance(values.toArray());
        } else {
            int next = 0;
            for (int i = 0; i < entry.count(); i++) if (i != entry.contextIndex()) call[i] = values.get(next++);
        }
        if (entry.contextIndex() >= 0) call[entry.contextIndex()] = McpCallContext.current();
        Object value;
        try { value = entry.callable().invoke(entry.bean(), call); }
        catch (InvocationTargetException error) {
            if (error.getCause() instanceof Exception e) throw e;
            if (error.getCause() instanceof Error e) throw e;
            throw error;
        }
        return result(entry, value);
    }

    private static PromptResult result(Entry entry, Object value) {
        if (value == null) throw new IllegalStateException("@McpPrompt 方法返回了 null: " + entry.descriptor().name());
        String description = entry.descriptor().description();
        return switch (entry.output()) {
            case TEXT -> new PromptResult(description, List.of(PromptMessage.user((String) value)));
            case MESSAGE -> new PromptResult(description, List.of((PromptMessage) value));
            case MESSAGES -> new PromptResult(description, ((List<?>) value).stream().map(PromptMessage.class::cast).toList());
            case RESULT -> (PromptResult) value;
        };
    }

    private static Output output(ResolvableType type, Method method) {
        var raw = type.resolve();
        if (raw == String.class) return Output.TEXT;
        if (raw == PromptMessage.class) return Output.MESSAGE;
        if (raw == PromptResult.class) return Output.RESULT;
        if (raw != null && List.class.isAssignableFrom(raw) && type.getGeneric(0).resolve() == PromptMessage.class) return Output.MESSAGES;
        throw invalid(method, "返回值只能是 String、PromptMessage、List<PromptMessage> 或 PromptResult");
    }

    private static PromptArgument argument(McpPromptArgument annotation, String javaName, Method method) {
        String name = annotation == null || annotation.name().isBlank() ? javaName : annotation.name();
        if (name == null || name.isBlank() || name.matches("arg\\d+"))
            throw invalid(method, "无法确定参数名，请用 @McpPromptArgument(name=...) 声明，或用 -parameters 编译");
        return new PromptArgument(name, annotation == null || annotation.description().isBlank() ? null : annotation.description(),
                annotation == null || annotation.required());
    }

    private static Constructor<?> canonical(Class<?> type) {
        try {
            var c = type.getDeclaredConstructor(Arrays.stream(type.getRecordComponents()).map(RecordComponent::getType).toArray(Class[]::new));
            ReflectionUtils.makeAccessible(c);
            return c;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    private static IllegalArgumentException invalid(Method method, String reason) {
        return new IllegalArgumentException("@McpPrompt 方法签名不合法（" + reason + "）: " + method);
    }
}
