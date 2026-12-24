# Watchers

[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

Watchers 是一站式缓存调控管理中心，旨在更轻便地监控、调控本地缓存，与 Spring 高度集成，兼容多种类型的本地缓存。可以快速集成对本地缓存的监控，并支持热替换缓存实例。
引入依赖时，若未显式声明，不会产生任何副作用

在配置类中的缓存 bean 上加 `@Watch` 注解，在启动类上添加注解 `@EnableCacheWatchers` ，可完成对缓存的监控。
若要关闭，配置文件中添加 watchers.enable = false

`WatchersClient` 是 API 入口，依赖注入该接口就可以访问相应的功能。
接口定义在 `watchers-api` 模块，该模块由 starter 传递引入，使用方无需单独声明；
业务代码面向接口编程即可（实现类 `WatchersManager` 属于内部实现，不应直接依赖）：

```java
@Autowired
private WatchersClient watchersClient;
```

注入的是接口而非实现类（`WatchersManager`），这样开关关闭时容器能自动换成降级实现。

### 模块结构

| 模块 | 作用 |
| --- | --- |
| `watchers-spring-boot-starter` | **使用方唯一入口**：空壳聚合模块，聚合 `watchers-core`、`spring-boot-starter-aop`、`spring-boot-autoconfigure`，引入即可开箱即用 |
| `watchers-api` | 对外契约：`WatchersClient` 接口与 `CacheConfig` / `CacheSnapshot` / `CacheStatsSnapshot` / `SyncTaskInfo` 等 DTO，不依赖任何框架 |
| `watchers-core` | 实现：`WatchersManager`（启用态）、`DisabledWatchersClient`（降级态）、自动配置与缓存代理。**内部实现模块，不面向使用方，不要直接依赖** |
| `watchers-cache-abstract` | 缓存抽象与 builder 工厂 |
| `watchers-caffeine2/3`、`watchers-guava21/23` | 各缓存版本适配 |

### 使用方式

业务项目只引 starter 一个坐标（框架聚合依赖由 starter 以 compile 带入，**不要直接依赖 `watchers-core`**）：

```xml
<dependency>
    <groupId>io.github.chenkuan2000</groupId>
    <artifactId>watchers-spring-boot-starter</artifactId>
    <version>0.0.9-SNAPSHOT</version>
</dependency>
```

`caffeine`、`guava` 在 `watchers-core` 中声明为 `provided`，不会传递进入使用方，
需由使用方按自身项目情况自行提供（这也保证组件不替使用方决定缓存版本）。

starter 已聚合 `spring-boot-starter-aop` 与 `spring-boot-autoconfigure`，使用方无需额外声明 Spring 依赖。

### 开关关闭时的行为

`WatchersClient` 的 Bean **始终存在**。未添加 `@EnableCacheWatchers` 或配置 `watchers.enable=false` 时，
容器注册的是降级实现 `DisabledWatchersClient`：

- 查询方法返回空数据（`null`、空集合、`0`、`false`）
- 调控方法为空操作，不抛异常

因此业务代码可以无条件注入，不需要自己判断开关状态，也不会因为开关关闭而启动失败。

## 环境支持

当前项目的构建环境：jdk11（实测 jdk17 亦可构建编译）

支持的缓存与版本：

- Caffeine 2.x
- Caffeine 3.x
- Guava 21
- Guava 23

支持的 JDK 版本（运行时）：

- jdk8
- jdk11
- jdk17

支持的 Spring Boot 版本：

- Spring Boot 2.x（通过 `spring.factories`）
- Spring Boot 3.x / 4.x（通过 `AutoConfiguration.imports`）

## License

本项目基于 [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) 开源，完整协议内容见 [LICENSE](LICENSE) 文件。

> 许可简介：允许自由使用、复制、修改、合并、发布、分发、再许可和销售，也可用于商业用途；分发时须保留版权、许可及归属声明，修改过的文件需作出显著标注；软件按原样提供，不附带任何明示或默示担保，作者不对使用软件产生的任何索赔或损害承担责任。

```
Copyright 2024 chenkuan

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
