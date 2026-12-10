package com.chenkuan.watchers;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * Guava 23.x+ 特征：存在 FluentFuture（自 23.0 引入）
 *
 * @author chenkuan
 */


@Configuration
public class FeatureGuava23AutoConfiguration {

    @Order(1)
    // 用 name 字符串而非类字面量，避免 Spring 6+ 内省时因缺类打出 TypeNotPresentException WARN
    @ConditionalOnClass(name = {
            "com.google.common.cache.CacheBuilder",
            "com.google.common.util.concurrent.FluentFuture"
    })
    @Bean("featureGuava23")
    public featureGuava23 featureGuava23() {
        return new featureGuava23();
    }

}
