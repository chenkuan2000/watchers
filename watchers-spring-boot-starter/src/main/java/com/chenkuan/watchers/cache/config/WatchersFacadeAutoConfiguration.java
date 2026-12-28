package com.chenkuan.watchers.cache.config;

import com.chenkuan.watchers.api.WatchersClient;
import com.chenkuan.watchers.cache.watchers.WatchersManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 注册 {@link WatchersClient} 门面。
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
}
