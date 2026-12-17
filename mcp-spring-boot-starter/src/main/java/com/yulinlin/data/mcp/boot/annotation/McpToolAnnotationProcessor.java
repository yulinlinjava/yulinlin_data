package com.yulinlin.data.mcp.boot.annotation;

import com.yulinlin.data.mcp.api.McpInternal;

import com.yulinlin.data.mcp.api.annotation.McpPrompt;
import com.yulinlin.data.mcp.api.annotation.McpTool;
import com.yulinlin.data.mcp.server.prompt.PromptRegistry;
import com.yulinlin.data.mcp.server.tool.ToolRegistry;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 收集带 {@link McpTool} / {@link McpPrompt} 方法的 Bean（不实现 Ordered，因此在 AOP 代理创建之后执行，拿到的是代理对象），
 * 所有单例就绪后统一注册到 {@link ToolRegistry} / {@link PromptRegistry}；签名不合法或重名时启动失败。
 */
@McpInternal
public class McpToolAnnotationProcessor implements BeanPostProcessor, SmartInitializingSingleton {
    private record Found(Object bean, Class<?> target, Map<Method, McpTool> methods, Map<Method, McpPrompt> prompts) { }

    private final ObjectProvider<ToolRegistry> registry;
    private final ObjectProvider<AnnotatedToolFactory> factory;
    private final ObjectProvider<PromptRegistry> promptRegistry;
    private final List<Found> found = new ArrayList<>();

    public McpToolAnnotationProcessor(ObjectProvider<ToolRegistry> registry, ObjectProvider<AnnotatedToolFactory> factory,
                                      ObjectProvider<PromptRegistry> promptRegistry) {
        this.registry = registry;
        this.factory = factory;
        this.promptRegistry = promptRegistry;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        Class<?> target = AopProxyUtils.ultimateTargetClass(bean);
        if (target.getName().startsWith("org.springframework.")) return bean;
        Map<Method, McpTool> methods = MethodIntrospector.selectMethods(target,
                (MethodIntrospector.MetadataLookup<McpTool>) method -> AnnotatedElementUtils.findMergedAnnotation(method, McpTool.class));
        Map<Method, McpPrompt> prompts = MethodIntrospector.selectMethods(target,
                (MethodIntrospector.MetadataLookup<McpPrompt>) method -> AnnotatedElementUtils.findMergedAnnotation(method, McpPrompt.class));
        if (!methods.isEmpty() || !prompts.isEmpty()) synchronized (found) { found.add(new Found(bean, target, methods, prompts)); }
        return bean;
    }

    @Override
    public void afterSingletonsInstantiated() {
        var tools = registry.getObject();
        var builder = factory.getObject();
        var annotatedPrompts = new AnnotatedPrompts();
        synchronized (found) {
            for (var item : found) {
                item.methods().forEach((method, annotation) -> tools.register(builder.create(item.bean(), item.target(), method, annotation)));
                item.prompts().forEach((method, annotation) -> annotatedPrompts.add(item.bean(), item.target(), method, annotation));
            }
            found.clear();
        }
        if (!annotatedPrompts.isEmpty()) {
            var prompts = promptRegistry.getIfAvailable();
            if (prompts == null) throw new IllegalStateException("存在 @McpPrompt 方法，但容器中没有 PromptRegistry");
            prompts.register(annotatedPrompts);
        }
    }
}
