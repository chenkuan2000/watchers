package com.chenkuan.watchers.cache.watchers;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 使用方可选提供的配置 Bean：与 {@code @EnableCacheWatchers} 的参数一一对应，
 * 在 Spring 容器中以编程方式覆盖注解上的缺省值。
 * <p>
 * 未提供该 Bean 时完全按注解配置生效；提供后按字段覆盖，注解仍是缺省基线。
 *
 * @author chenkuan
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WatchersConfig {

    private Boolean watchersCacheClientEnable;

    private Boolean watchersDashboardClientEnable;

    private Boolean watchersItselfClientEnable;

}
