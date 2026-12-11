# Watchers

[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

Watchers 是一站式缓存调控管理中心，旨在更轻便地监控、调控本地缓存，与 Spring 高度集成，兼容多种类型的本地缓存。可以快速集成对本地缓存的监控，并支持热替换缓存实例。
引入依赖时，若未显式声明，不会产生任何副作用

在配置类中的缓存 bean 上加 `@Watch` 注解，在启动类上添加注解 `@EnableCacheWatchers` ，可完成对缓存的监控。
若要关闭，配置文件中添加 watchers.enable = false

`WatchersManager` 是 API 入口，依赖注入该类就可以访问相应的功能。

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
