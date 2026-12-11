package com.chenkuan.watchers.cache.starter;

import com.chenkuan.watchers.cache.config.WatchersProperties;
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
