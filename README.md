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
| `watchers-spring-boot-starter` | **使用方唯一入口**：自动配置（`ComponentAutoConfiguration` / `WatchersFacadeAutoConfiguration` / `WatchersProperties` / `@EnableCacheWatchers`）与 `META-INF` 注册，聚合 `watchers-core` 与四个版本模块 |
| `watchers-api` | 对外契约：`WatchersClient` 接口与 `CacheConfig` / `CacheSnapshot` / `CacheStatsSnapshot` / `SyncTaskInfo` 等 DTO，不依赖任何框架 |
| `watchers-core` | 核心实现：`WatchersRegistrar`、`TaskManager`、`SyncTask`、6 个同步模板、`SyncTemplateFactory`、`ProbeMirror`、`WatchAspect`；**只依赖 `watchers-api` 与 `watchers-cache-abstract`**，不直接依赖任何版本实现 |
| `watchers-cache-abstract` | 缓存抽象契约：`AbstractCacheProxy`、`CacheMirror`、`AbstractCacheMirror`（含 `MirrorContext`）、`AbstractSyncTemplate`、`CacheMirrorFactory` / `CacheProxyFactory` 等工厂 |
| `watchers-caffeine-abstract` / `watchers-guava-abstract` | Caffeine / Guava 公共抽象：抽象代理、抽象 builder、`AbstractCaffeineCacheMirror` / `AbstractGuavaCacheMirror` |
| `watchers-caffeine2/3`、`watchers-guava21/23` | 各缓存版本适配：版本代理、builder、`Caffeine2/3CacheMirror`、`Guava21/23CacheMirror` 及对应的代理/镜像注册器（通过工厂自注册解耦） |

### 使用方式

业务项目只引 starter 一个坐标

```xml
<dependency>
    <groupId>io.github.chenkuan2000</groupId>
    <artifactId>watchers-spring-boot-starter</artifactId>
    <version>0.0.9-SNAPSHOT</version>
</dependency>
```

`caffeine`、`guava` 在各版本模块中声明为 `provided`，不会传递进入使用方，
需由使用方按自身项目情况自行提供（这也保证组件不替使用方决定缓存版本）。
starter 聚合了四个版本模块，运行时按使用方 classpath 上实际存在的缓存版本自动装配对应代理与镜像。

starter 已聚合 `spring-boot-starter-aop` 与 `spring-boot-autoconfigure`，使用方无需额外声明 Spring 依赖。

### 开关关闭时的行为

`WatchersClient` 的 Bean（`WatchersManager`）**始终存在**。未添加 `@EnableCacheWatchers`
或配置 `watchers.enable=false` 时，依赖不装配，`WatchersManager` 内部判定为未启用：

- 查询方法返回空数据（`null`、空集合、`0`、`false`）
- 调控方法为空操作，不抛异常

因此业务代码可以无条件注入，不需要自己判断开关状态，也不会因为开关关闭而启动失败。

### 热替换的同步模式

`cacheReplace(cacheName, newConfig, mode, syncWindow)` 提交热替换任务，返回 `SyncTaskInfo`，
可用 `getTask(taskId)` / `listTasks()` 查询进度。

**执行模型**：

- **所有替换任务统一进入单线程池异步串行执行**（提交即返回，执行在后台线程），
  包括 `NONE`、零窗口 `INCREMENTAL` 等轻量切换——提交顺序 = 执行顺序 = 切换顺序，
  不存在轻量任务插队覆盖在途长任务结果的问题；
- 线程池固定 1 个线程、队列容量 20，最多允许 20 个在途（执行中 + 排队中）任务，
  **超出直接抛 `RejectedExecutionException` 拒绝**，该任务标记为 `FAILED` 并记录原因，不静默排队、不丢弃；
- 容器关闭时（`DisposableBean#destroy`）执行器关闭，排队中的任务逐个标记 `FAILED` 并记录日志，不静默消失；
- 失败清理带**镜像 owner 校验**：只摘自己挂上的双写，不影响其他任务。

`SyncTaskInfo` 是活视图，每次读取都基于内部任务的**不可变状态快照**（状态、开始/结束时间、失败原因
一次性发布），因此任意时刻查询都不会看到「RUNNING + startTime==0」或「SUCCESS + finishTime==0」这样的撕裂状态。

**同步模式**（`CacheSyncMode`）：

| 模式 | 双写 | 拷贝存量 | 等窗口 | 保留 TTL | 说明 |
| --- | --- | --- | --- | --- | --- |
| `NONE` | 否 | 否 | 否 | 否 | 只替换实例，新缓存从空开始 |
| `SNAPSHOT` | 否 | 是 | 否 | 是 | 拷贝当前时刻存量；Caffeine 3.x 保留剩余 TTL，2.x/Guava 按新缓存 TTL 计时 |
| `INCREMENTAL` | 是 | 否 | 是 | 否 | 只收窗口期内新写入的数据；零窗口不退化，按同一流程立即收尾 |
| `FULL` | 是 | 是 | 是 | 否 | 存量 + 增量；**唯一保留零窗口退化的模式**（窗口 0 → `SNAPSHOT`） |
| `REALTIME` | 是 | 是 | 是 | 是 | 临时缓冲 + 两次回放，全程不加锁；拷贝期业务写只进缓冲，回放按停留时长算剩余 TTL，过期即失效；不做额外驱逐 |
| `REALTIME_CONSISTENT` | 是 | 是 | 是 | 是 | 在 `REALTIME` 基础上，仅「拷贝 + 首次回放 + 三重写交接」持有切换写锁，与业务写互斥；**关键交接阶段一致，非端到端强一致**：窗口等待与收尾回放不持锁，最终一致；靠 TTL 对齐自然过期，不做额外驱逐 |

> `FULL` 的拷贝采用 `putIfAbsent`（不覆盖语义，双写先于拷贝开启）；`REALTIME` 系列拷贝期业务写只进临时缓冲，
> 拷贝完成后回放，因此不会出现旧值覆盖新值。回放中已过期的条目对新实例执行失效（而不是跳过），避免拷贝的旧值残留。
> `CacheSyncMode` 只作为对外契约枚举保留模式常量；行为参数（`isNeedDualWrite` / `isNeedCopySnapshot` /
> `isNeedAwaitWindow` / `isPreserveTtl` / `isExclusiveCopy`）与零窗口退化规则由实现层的
> `com.chenkuan.watchers.copy.SyncModeSpec` 维护，是同步行为的单一事实来源；
> `SyncTemplateFactory` 在静态初始化时用探针镜像校验模板实际行为与 `SyncModeSpec` 参数一致，不一致直接 fail-fast。

> **设计如此的并发限制（`REALTIME`，不加锁）**：回放与清空缓冲、回放与三重写之间不是原子的，存在丢写/旧值覆盖新值的窗口；
> 同一 key 的并发写入镜像回调顺序不保证。需要消除该阶段乱序、且能接受拷贝期短暂阻塞业务写时，使用 `REALTIME_CONSISTENT`。
> 临时缓冲中停留超过 TTL 的条目只做一次判断（过期即失效），短 TTL 场景不适合使用 `REALTIME` 系列；
> TTL 基线取自旧缓存配置策略（3.x 按 `Policy.FixedExpiration` 精确计算；2.x 不计算 TTL，回放按新配置 TTL 计时）。

> **`REALTIME_CONSISTENT` 的契约边界**（命名沿袭，**不是端到端强一致**）：
> - 保证：拷贝 + 首次回放 + 三重写交接阶段与业务写互斥；最终一致；失败时旧缓存继续服务（摘双写、丢弃新实例与缓冲），不存在半切换状态；
> - 不保证：预热窗口内同 key 写入顺序、收尾第二次回放与业务直写之间的顺序、短 TTL 条目在缓冲内的存活精度。
>
> **带 loader 的读取路径**（Caffeine 的 `get(key, loader)` / `getAll(keys, loader)`、Guava 的 `get(key, Callable)`）：
> 整个「查缓存 + 执行 loader + 镜像回填」持切换屏障读锁，与切换临界区互斥，防止旧 loader 在切换后回填镜像。
> 读锁之间完全并行；loader 执行期间切换请求排队等待。**loader 回调内不得再调用本代理的写方法**（嵌套读锁 + 排队写者有死锁风险）。

同步流程用**模板方法 + 工厂**实现：`AbstractSyncTemplate` 定义固定骨架
（开双写/捕获 → 拷贝存量 → 等预热窗口 → 收尾回放），四个钩子默认空实现；
6 个模式各有一个子类。`SyncTemplateFactory` 以模式为 key 持有模板实例，
`sync()` 第一步取出模板再执行，没有任何模式分支判断。

每个实现类都**显式重写全部四个钩子**：有自身逻辑的直接实现，没有的调用 `super`。
这样单看一个类就能确定该模式每一步的行为，不必回溯继承链。下表中 `super` 表示交回父类：

| 模板实现 | 开双写/捕获 | 拷贝存量 | 等窗口 | 收尾回放 |
| --- | --- | --- | --- | --- |
| `NoneSyncTemplate` | super | super | super | super |
| `SnapshotSyncTemplate` | super | 拷贝 | super | super |
| `IncrementalSyncTemplate` | 开双写 | super | 等待 | super |
| `FullSyncTemplate` | 开双写 | 拷贝 | 等待 | super |
| `RealtimeSyncTemplate` | 开捕获 | 拷贝 + 首刷 + 交接三重写 | 等待 | 二刷 |
| `RealtimeConsistentSyncTemplate` | 开捕获 | 持切换写锁执行拷贝/首刷/交接三重写 | 等待 | 二刷 |

`RealtimeConsistentSyncTemplate` 直接继承 `AbstractSyncTemplate`，四个钩子全部显式重写：
捕获、等待、收尾与 `RealtimeSyncTemplate` 相同，仅把拷贝（含首次回放与三重写交接）包进代理的切换写锁临界区。
两个模板均只回放两次（首刷 + 收尾二刷）；`enableTripleWrite()` 仅为显式语义标记，不执行回放，与探针校验口径一致。

摘除双写与替换实例是所有模式共有的收尾动作，写在骨架里而非钩子：
摘双写、切实例、重建监控在代理的同一个切换临界区内原子完成（成功路径），
失败路径在 catch 里摘双写、老缓存继续服务；临时缓冲无论成败都在 finally 中丢弃。
骨架方法为 `final`，保证这个语义不被子类破坏。

`syncWindow` 是新旧缓存的并行（双写）时长。**未传即为 0**（底层不设默认窗口），**为 0 时不存在并行期**：

- `FULL` + 窗口 0 → `SNAPSHOT`（唯一的零窗口退化）
- `INCREMENTAL` + 窗口 0 → 不退化，开双写后立即收尾（无拷贝、无等待，仍在同步线程池中异步执行）
- `REALTIME` / `REALTIME_CONSISTENT` + 窗口 0 → 不退化，仍走完整流程（捕获 → 拷贝 → 首刷 → 交接 → 二刷）

退化在任务执行的**数据预处理阶段**一次性定稿（`CacheCampUtils.init`）并回写 `CacheCamp`，
之后按生效模式取模板，不再重复判断窗口。退化后的模板不含双写与等待步骤，直接完成实例替换。

`CacheConfig` 新增 `cacheType`（`caffeine` / `guava`）与 `cacheVersion`（如 Caffeine `2`/`3`、Guava `21`/`23`）：
由后端从原缓存代理（编译期绑定版本）填充并**强制覆盖**，前端传入无效；`getConfig` / `listConfigs` 返回的配置同样带这两个真实值。
`CacheConfig` 是可变 POJO，所有出入口（`cacheReplace` 入参、`createCacheInstance`、`getConfig` / `listConfigs` / `getSnapshot` 返回值）
均做防御拷贝：不修改调用方传入对象，返回值是快照、修改不影响运行中的缓存。

职责划分：

- `CacheCamp`：只存数据
- `CacheCampUtils`：初始化实例、预处理模式、创建镜像
- `AbstractSyncTemplate` 及 6 个子类：流程编排，决定每一步做不做
- `SyncTemplateFactory`：模式 → 模板实现的映射，并校验枚举与模板一致
- `AbstractCacheMirror`：提供原子操作（拷贝、双写、等待、替换），不判断模式
- `SyncTask`：任务生命周期与不可变状态快照

新增一个模式：加枚举值（含行为参数）→ 写一个模板子类 → 在工厂 map 里登记一行，同步流程无需改动。

### 实现边界与已知限制

- **可重建配置 vs 不可还原配置**：新缓存由 `CacheConfig` 重建，`maxSize` / `expireAfterAccess` /
  `expireAfterWrite` / `expireVariably` / `recordStats` 可还原；原缓存未显式指定 `recordStats` 时，
  替换会探测原缓存真实统计开关并跟随。**不可还原**：自定义 `Expiry`、`writer`、`removalListener`、
  `executor` 等 Caffeine/Guava 内部策略（构建器不保留这些对象，已有日志说明）。
- **TTL 保留**：仅 Caffeine 3.x 支持按 key 搬运剩余 TTL（通过 `Policy.FixedExpiration` 计算剩余时长，
  写入/更新/读取事件均参与）；Caffeine 2.x 设计决策为**完全不计算 TTL**，拷贝与缓冲回放均不读旧缓存策略、
  直接按新配置 TTL 计时（TTL 精确失效仅在 3.x 生效）；Guava 无此公开 API，拷贝会重置写入时间（TTL 续期），
  仅告警一次并依赖新实例自身 TTL 策略淘汰。
- **Map 视图写操作**：`keySet` / `values` / `entrySet` 的 remove / iterator.remove / `setValue` /
  `clear` 等写操作都会在双写窗口期内镜像到新实例。
- **缓存不存在**：写操作（add/addAll/invalidate/invalidateAll/clearCache/cleanUp）为空操作，不抛异常；
  查询返回空数据；`cacheReplace` 对不存在的缓存会生成 FAILED 任务并记录原因。
- **开关关闭**：Bean（`WatchersManager`）始终存在，所有方法返回空数据/空操作。
- **条目读取上限**：`listEntries` / `listKeys` 单次最多返回 `10_000` 条（硬上限），
  `limit` 为 `null`、非正数或超限均按硬上限收敛（不再表示「不限制」）。
  返回真实 key/value 快照，**面向进程内可信调用方**；暴露给管理平台必须经 center 鉴权、分页与审计。
- **版本识别**：依赖缓存库的特征类判定（Caffeine 2.x `UnsafeAccess` / 3.x `Policy$FixedRefresh`、
  Guava 23 `FluentFuture`）；Guava 21 以 `FluentFuture` 为缺席特征类，版本判定不再依赖注册顺序。
  升级缓存库大版本前请先跑版本矩阵测试，marker 失效时 `@Watch` 按 fail-open 回退原缓存并告警。
- **工厂注册表**：`CacheProxyFactory` / `CacheMirrorFactory` / `WatchersBuilderFactory` / `CacheExampleBuilderFactory`
  为 JVM 级静态状态；注册幂等（同类覆盖不追加），各版本 Bean 在容器关闭时带 owner 校验注销。
  同一 JVM 同时运行多个**不同缓存版本**的应用不受支持（类路径本身互斥）。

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
