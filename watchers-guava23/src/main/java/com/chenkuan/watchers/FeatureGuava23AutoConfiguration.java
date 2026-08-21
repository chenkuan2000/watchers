package com.chenkuan.watchers;

import com.google.common.cache.CacheBuilder;
import com.google.common.util.concurrent.FluentFuture;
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
    @ConditionalOnClass({CacheBuilder.class, FluentFuture.class})
    @Bean("featureGuava23")
    public featureGuava23 featureGuava23() {
        return new featureGuava23();
    }

}
