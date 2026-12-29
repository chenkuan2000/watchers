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

import java.util.HashMap;
import java.util.Map;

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

        Map<String, Object> attributes = importingClassMetadata.getAnnotationAttributes(
                EnableCacheWatchers.class.getName());
        boolean cacheEnable = booleanAttribute(attributes, "watchersCacheEnable");
        boolean dashboardEnable = booleanAttribute(attributes, "watchersDashboardEnable");
        boolean itselfEnable = booleanAttribute(attributes, "watchersItselfEnable");

        if (environment instanceof ConfigurableEnvironment) {
            ConfigurableEnvironment configurable = (ConfigurableEnvironment) environment;
            Map<String, Object> internalProperties = new HashMap<String, Object>(4);
            internalProperties.put(ENABLED_PROPERTY, "true");
            internalProperties.put(WatchersProperties.CACHE_ENABLE_KEY, String.valueOf(cacheEnable));
            internalProperties.put(WatchersProperties.DASHBOARD_ENABLE_KEY, String.valueOf(dashboardEnable));
            internalProperties.put(WatchersProperties.ITSELF_ENABLE_KEY, String.valueOf(itselfEnable));
            // 置于最高优先级，保证自动配置阶段读取到的一定是本组件写入的值
            configurable.getPropertySources().addFirst(new MapPropertySource(
                    "watchers-internal", internalProperties));
        } else {
            log.warn("@EnableCacheWatchers found but environment is not configurable ({}), "
                            + "watchers features may not be activated", environment.getClass().getName());
        }

        log.debug("watchers enabled by @EnableCacheWatchers, cache={}, dashboard={}, itself={}",
                cacheEnable, dashboardEnable, itselfEnable);
        // 不需要额外导入任何类，开关通过 Environment 标记传给自动配置
        return new String[0];
    }

    private static boolean booleanAttribute(Map<String, Object> attributes, String name) {
        if (attributes == null) {
            return true;
        }
        Object value = attributes.get(name);
        return value instanceof Boolean ? (Boolean) value : true;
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
