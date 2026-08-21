package com.chenkuan.watchers;

import com.google.common.cache.CacheBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * Guava 21.x 特征：无 FluentFuture（该类自 23.0 引入）
 *
 * @author chenkuan
 */


@Configuration
public class FeatureGuava21AutoConfiguration {

    @Order(1)
    @ConditionalOnClass(CacheBuilder.class)
    @ConditionalOnMissingClass("com.google.common.util.concurrent.FluentFuture")
    @Bean("featureGuava21")
    public featureGuava21 featureGuava21() {
        return new featureGuava21();
    }

}
