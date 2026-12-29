package com.chenkuan.watchers.cache.config;

import com.chenkuan.watchers.api.WatchersClient;
import com.chenkuan.watchers.cache.aspect.WatchersCacheClientAspect;
import com.chenkuan.watchers.cache.aspect.WatchersDashboardClientAspect;
import com.chenkuan.watchers.cache.aspect.WatchersItselfClientAspect;
import com.chenkuan.watchers.cache.watchers.WatchersConfig;
import com.chenkuan.watchers.cache.watchers.WatchersContext;
import com.chenkuan.watchers.cache.watchers.WatchersManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 注册 {@link WatchersClient} 门面、运行期配置 {@link WatchersContext} 与客户端分项开关切面。
 * <p>
 * 该 Bean <b>无条件注册</b>，不再按开关区分实现：开关状态由
 * {@link WatchersManager#afterPropertiesSet()} 内部判定，
 * 未启用时各方法直接返回空值/空操作。
 * <p>
 * 这样做的代价与收益：
 * <ul>
 *     <li>收益：只有一份实现，降级逻辑集中在一处判断，不会出现两份实现行为不一致；</li>
 *     <li>代价：{@link WatchersManager} 的依赖必须用 {@code required = false} 注入，
 *         因为开关关闭时它们不会被注册。</li>
 * </ul>
 * <p>
 * 配置优先级：{@code watchers.enable=false}（全局兜底）&gt; 用户 {@link WatchersConfig} Bean
 * &gt; {@code @EnableCacheWatchers} 注解缺省值。与 Spring Boot
 * 「自动配置可被用户 Bean 覆盖（ConditionalOnMissingBean）」的惯例一致。
 *
 * @author chenkuan
 */
@Configuration
public class WatchersFacadeAutoConfiguration {

    /**
     * 方法返回类型故意声明为 {@link WatchersClient} 而不是 {@link WatchersManager}，
     * 引导使用方按接口注入，避免耦合具体实现。
     */
    @Bean("watchersManager")
    public WatchersClient watchersManager() {
        return new WatchersManager();
    }

    /**
     * 运行期配置唯一维护点：注解缺省值 + 用户 {@link WatchersConfig} 覆盖。
     * 用户 Bean 缺席时按注解生效；提供多个时取第一个（与 ObjectProvider 语义一致）。
     */
    @Bean("watchersContext")
    public WatchersContext watchersContext(Environment environment,
                                           ObjectProvider<WatchersConfig> configProvider) {
        boolean cacheEnable = environment.getProperty(WatchersProperties.CACHE_ENABLE_KEY, Boolean.class, Boolean.TRUE);
        boolean dashboardEnable = environment.getProperty(WatchersProperties.DASHBOARD_ENABLE_KEY, Boolean.class, Boolean.TRUE);
        boolean itselfEnable = environment.getProperty(WatchersProperties.ITSELF_ENABLE_KEY, Boolean.class, Boolean.TRUE);
        return WatchersContext.merge(cacheEnable, dashboardEnable, itselfEnable, configProvider.getIfAvailable());
    }

    /**
     * 三个客户端子接口各自独立的分项开关切面，均直接读取 {@link WatchersContext}。
     */
    @Bean("watchersCacheClientAspect")
    public WatchersCacheClientAspect watchersCacheClientAspect(WatchersContext watchersContext) {
        return new WatchersCacheClientAspect(watchersContext);
    }

    @Bean("watchersDashboardClientAspect")
    public WatchersDashboardClientAspect watchersDashboardClientAspect(WatchersContext watchersContext) {
        return new WatchersDashboardClientAspect(watchersContext);
    }

    @Bean("watchersItselfClientAspect")
    public WatchersItselfClientAspect watchersItselfClientAspect(WatchersContext watchersContext) {
        return new WatchersItselfClientAspect(watchersContext);
    }
}
