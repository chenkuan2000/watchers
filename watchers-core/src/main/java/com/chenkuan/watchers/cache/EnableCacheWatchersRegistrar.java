package com.chenkuan.watchers.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.ImportSelector;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.type.AnnotationMetadata;

import java.util.Collections;

/**
 * {@link EnableCacheWatchers} 的开关实现：两道条件都满足时，向 Environment 写入一个内部标记属性，
 * 自动配置再以该属性为前提装配。
 * <p>
 * 为什么用「写内部属性 + {@code @ConditionalOnProperty}」而不是
 * 「注册标记 Bean + {@code @ConditionalOnBean}」：
 * 自动配置的条件求值发生在 Spring 处理配置类注册的早期，标记 Bean 是否可见受自动配置排序影响，
 * 实测会出现「注解已生效但标记 Bean 尚不可见」导致整块逻辑被静默跳过。
 * 而 Environment 属性在条件求值前就已就绪，判定时机确定，不受 Bean 注册顺序影响。
 * <p>
 * 两道条件（都必须满足）：
 * <ol>
 *     <li>引入方配置类上存在 {@code @EnableCacheWatchers} —— 显式开启，避免依赖传递副作用；</li>
 *     <li>{@code watchers.enable} 未被显式置为 {@code false}（缺省开启）—— 全局兜底。</li>
 * </ol>
 *
 * @author chenkuan
 */
public class EnableCacheWatchersRegistrar implements ImportSelector, EnvironmentAware {

    /**
     * 内部标记属性名，仅用于和自动配置联动，使用方无需感知、也不应配置它。
     */
    public static final String ENABLED_PROPERTY = "watchers.internal.enabled";

    private static final Logger log = LoggerFactory.getLogger(EnableCacheWatchersRegistrar.class);

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public String[] selectImports(AnnotationMetadata importingClassMetadata) {

        if (!isEnabledByProperty()) {
            log.info("watchers is disabled by property {}=false, all watchers features are skipped",
                    WatchersProperties.ENABLE_KEY);
            return new String[0];
        }

        if (environment instanceof ConfigurableEnvironment) {
            ConfigurableEnvironment configurable = (ConfigurableEnvironment) environment;
            // 置于最高优先级，保证自动配置阶段读取到的一定是本组件写入的值
            configurable.getPropertySources().addFirst(new MapPropertySource(
                    "watchers-internal",
                    Collections.<String, Object>singletonMap(ENABLED_PROPERTY, "true")));
        } else {
            log.warn("@EnableCacheWatchers found but environment is not configurable ({}), "
                            + "watchers features may not be activated", environment.getClass().getName());
        }

        log.debug("watchers enabled by @EnableCacheWatchers");
        // 不需要额外导入任何类，开关通过 Environment 标记传给自动配置
        return new String[0];
    }

    /**
     * 仅显式配置 {@code watchers.enable=false}（忽略大小写与首尾空白）时视为关闭，缺省开启。
     */
    private boolean isEnabledByProperty() {
        String value = environment.getProperty(WatchersProperties.ENABLE_KEY);
        if (value == null) {
            return true;
        }
        return !"false".equalsIgnoreCase(value.trim());
    }
}