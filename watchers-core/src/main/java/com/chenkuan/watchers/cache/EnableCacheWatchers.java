package com.chenkuan.watchers.cache;

import org.springframework.context.annotation.Import;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 显式开启 watchers 全功能。
 * <p>
 * watchers 是纯「增强型」组件：被其他工程作为依赖引入时，若不做任何显式声明，
 * 不应产生任何副作用（不建代理、不装配切面、不注册监控）。
 * 因此所有核心逻辑都挂在自动配置的条件上，必须同时满足下面两个条件才生效：
 * <ol>
 *     <li>启动类（或任一 {@code @Configuration}）标注了本注解；</li>
 *     <li>配置项 {@code watchers.enable} 不为 {@code false}（缺省即视为开启）。</li>
 * </ol>
 * 前者用于「显式开启」，避免依赖传递带来的隐式副作用；
 * 后者用于「全局兜底」，出问题时可只改配置一键关闭，无需改代码重新发版。
 * <p>
 * 用法：
 * <pre>{@code
 * @SpringBootApplication
 * @EnableCacheWatchers
 * public class Application {
 *     public static void main(String[] args) {
 *         SpringApplication.run(Application.class, args);
 *     }
 * }
 * }</pre>
 * 关闭：
 * <pre>
 * watchers.enable=false
 * </pre>
 *
 * @author chenkuan
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(EnableCacheWatchersRegistrar.class)
public @interface EnableCacheWatchers {
}