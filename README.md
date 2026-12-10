Watchers 是一站式缓存调控管理中心，旨在更轻便的监控、调控本地缓存，与 Spring 高度集成，开箱即用、代码0侵入，兼容多种类型本地缓存。可以快速集成对本地缓存的监控，并且热替换缓存实例。  
在配置类中的缓存bean上加 @Watch 注解，即可完成对缓存的监控。  
WatchersManager 是 api 入口，依赖注入该类就可以访问相应的功能。  

支持的版本：
Caffeine 2.x
Caffeine 3.x
Guava 21
Guava 23

支持的jdk版本
jdk8
jdk11
jdk17

支持的springboot版本
Springboot 2.x
Springboot 3.x
Springboot 4.x
