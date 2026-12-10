package com.chenkuan.watchers;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * @author chenkuan
 */


@Configuration
public class FeatureCaffeine2AutoConfiguration {

    @Order(1)
    // 用 name 字符串而非类字面量：Spring 6+ 内省 @ConditionalOnClass 的类字面量时，
    // 若该类不在类路径上会抛 TypeNotPresentException 并打出 WARN 日志（功能无影响但噪音大）。
    @ConditionalOnClass(name = {
            "com.github.benmanes.caffeine.cache.Caffeine",
            "com.github.benmanes.caffeine.base.UnsafeAccess"
    })
    @Bean("FeatureCaffeine2")
    public FeatureCaffeine2 featureCaffeine2() {
        return new FeatureCaffeine2();
    }

}
