package com.yulinlin.data.starter;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.lang.json.YulinlinSimpModule;
import com.yulinlin.data.lang.json.JsonUtil;
import com.yulinlin.data.starter.web.StarterExceptionHandler;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;


@AutoConfiguration(before = JacksonAutoConfiguration.class)
public class YulinlinStarterConfig implements WebMvcConfigurer {


    /**
     * 框架的日期、金额、计数类型编解码模块。Boot 4 会把容器里的 JacksonModule Bean
     * 自动注册进它管理的 JsonMapper，业务无需再自建 @Primary ObjectMapper。
     */
    @Bean
    @ConditionalOnMissingBean(YulinlinSimpModule.class)
    public YulinlinSimpModule yulinlinSimpModule() {
        return new YulinlinSimpModule();
    }

    /** 让 JsonUtil 与 HTTP 使用同一个 mapper；业务提供多个 mapper 时保持 JsonUtil 的默认实现。 */
    @Bean
    public InitializingBean yulinlinJsonUtilBinder(ObjectProvider<ObjectMapper> mappers) {
        return () -> mappers.ifUnique(JsonUtil::setMapper);
    }

    @Bean
    @ConditionalOnMissingBean(StarterExceptionHandler.class)
    public StarterExceptionHandler starterExceptionHandler() {
        return new StarterExceptionHandler();
    }


}
