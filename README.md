# Watchers

[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

Watchers 是一站式缓存调控管理中心，旨在更轻便地监控、调控本地缓存，与 Spring 高度集成，兼容多种类型的本地缓存。可以快速集成对本地缓存的监控，并支持热替换缓存实例。
引入依赖时，若未显式声明，不会产生任何副作用

在配置类中的缓存 bean 上加 `@Watch` 注解，在启动类上添加注解 `@EnableCacheWatchers` ，可完成对缓存的监控。
若要关闭，配置文件中添加 watchers.enable = false

`WatchersClient`（包 `com.chenkuan.watchers.api`）是 API 入口，依赖注入该接口就可以访问全部功能。
接口定义在 `watchers-api` 模块，该模块由 starter 传递引入，使用方无需单独声明；
业务代码面向接口编程即可（实现类 `WatchersManager` 属于内部实现，不应直接依赖）：

```java
@Autowired
private WatchersClient watchersClient;
```

`WatchersClient` 按职责拆成三个子接口，只用到部分能力时建议按子接口注入：

| 接口 | 职责 | 方法 |
| --- | --- | --- |
| `WatchersDashboardClient` | 只读查询：状态、配置、统计、内容 | `getSnapshot` / `listSnapshots` / `getConfig` / `listConfigs` / `getSize` / `getSizes` / `getStats` / `getCacheKind` / `listCacheNames` / `count` / `existsWatchers` / `listEntries` |
| `WatchersCacheClient` | 直接操作缓存数据 | `add` / `addAll` / `listKeys` / `invalidate` / `invalidateAll` / `clearCache` / `clearAll` / `cleanUp` / `cleanUpAll` |
| `WatchersItselfClient` | 操作 watchers 自身能力 | `cacheReplace` / `removeWatchers` / `removeAllWatchers` / `getTask` / `listTasks` |

三个子接口由同一个 Bean（`WatchersManager`）实现，按任意一个注入拿到的都是同一实例。
注入的是接口而非实现类，实现细节可随版本调整而不影响业务代码。

### 模块结构

| 模块 | 作用 |
| --- | --- |
| `watchers-spring-boot-starter` | **使用方唯一入口**：空壳聚合模块，聚合 `watchers-core`、`spring-boot-starter-aop`、`spring-boot-autoconfigure`，引入即可开箱即用 |
| `watchers-api` | 对外契约：`WatchersClient` 接口与 `CacheConfig` / `CacheSnapshot` / `CacheStatsSnapshot` / `SyncTaskInfo` 等 DTO，不依赖任何框架 |
| `watchers-core` | 实现：`WatchersManager`、自动配置、缓存代理与同步引擎。**内部实现模块，不面向使用方，不要直接依赖** |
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

`WatchersClient` 的 Bean（`WatchersManager`）**始终存在**。未添加 `@EnableCacheWatchers`
或配置 `watchers.enable=false` 时，依赖不装配，`WatchersManager` 内部判定为未启用：

- 查询方法返回空数据（`null`、空集合、`0`、`false`）
- 调控方法为空操作，不抛异常

因此业务代码可以无条件注入，不需要自己判断开关状态，也不会因为开关关闭而启动失败。

### 热替换的同步模式

`cacheReplace(cacheName, newConfig, mode, syncWindow)` 提交异步任务，返回 `SyncTaskInfo`，
可用 `getTask(taskId)` / `listTasks()` 查询进度。

同步流程用**模板方法 + 工厂**实现：`AbstractSyncTemplate` 定义固定骨架
（开双写 → 拷贝存量 → 等预热窗口 → 驱逐过期），四个钩子默认空实现；
6 个模式各有一个子类。`SyncTemplateFactory` 以模式为 key 持有模板实例，
`sync()` 第一步取出模板再执行，没有任何模式分支判断。

每个实现类都**显式重写全部四个钩子**：有自身逻辑的直接实现，没有的调用 `super`。
这样单看一个类就能确定该模式每一步的行为，不必回溯继承链。下表中 `super` 表示交回父类：

| 模板实现 | 开双写 | 拷贝存量 | 等窗口 | 驱逐过期 |
| --- | --- | --- | --- | --- |
| `NoneSyncTemplate` | super | super | super | super |
| `SnapshotSyncTemplate` | super | 拷贝 | super | super |
| `IncrementalSyncTemplate` | 开双写 | super | 等待 | super |
| `FullSyncTemplate` | 开双写 | 拷贝 | 等待 | super |
| `RealtimeSyncTemplate`（废弃） | super | super | super | 驱逐 |
| `RealtimeConsistentSyncTemplate`（废弃） | super | super | super | super |

`RealtimeSyncTemplate` 继承 `FullSyncTemplate`，前三步交回父类复用全量逻辑；
`RealtimeConsistentSyncTemplate` 继承 `RealtimeSyncTemplate`，四步全部交回父类。

摘除双写与替换实例是所有模式共有的收尾动作，写在骨架里而非钩子：
前者无论成败都执行，后者只在全部步骤成功后执行（失败时老缓存继续服务）。
骨架方法为 `final`，保证这个语义不被子类破坏。

`syncWindow` 是新旧缓存的并行（双写）时长。**为 0 时不存在并行期**，模式按语义自动退化：

- `INCREMENTAL` + 窗口 0 → `NONE`（没有增量可收）
- `FULL` + 窗口 0 → `SNAPSHOT`（只剩快照部分）

退化在任务执行的**数据预处理阶段**一次性定稿（`CacheCampUtils.init`）并回写 `CacheCamp`，
之后按生效模式取模板，不再重复判断窗口。退化后的模板不含双写与等待步骤，直接完成实例替换。

职责划分：

- `CacheCamp`：只存数据
- `CacheCampUtils`：初始化实例、预处理模式、创建镜像
- `AbstractSyncTemplate` 及 6 个子类：流程编排，决定每一步做不做
- `SyncTemplateFactory`：模式 → 模板实现的映射
- `AbstractCacheMirror`：提供原子操作（拷贝、双写、等待、驱逐、替换），不判断模式
- `SyncTask`：任务生命周期与状态

新增一个模式：加枚举值 → 写一个模板子类 → 在工厂 map 里登记一行，同步流程无需改动。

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
