package com.chenkuan.watchers;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * @author chenkuan
 */
public class CacheConfig {

    private String cacheName;

    private Integer initializeSize;

    private Long maxSize;

    private Duration expireAfterAccess;

    private Duration expireAfterWrite;

    /**
     * 过期时长的表达单位。{@link #expireAfterAccess}/{@link #expireAfterWrite}
     * 是 {@link Duration}，自带单位，构建缓存时以 Duration 为准；
     * 本字段仅用于对外展示配置时的单位口径，不参与构建
     */
    private TimeUnit timeUnit;

    private Boolean expireVariably;

    /**
     * 是否开启统计。{@code null} 表示未指定，构建时默认开启（监控需要）；
     * 热替换还原配置时跟随原缓存的真实状态（原缓存未开统计则新缓存也不开）
     */
    private Boolean recordStats;

    /**
     * 缓存实现类型（如 {@code caffeine} / {@code guava}）。
     * 由实现层从原缓存代理探测并强制覆盖，调用方传入的值不生效；
     * 仅用于展示与下游判断
     */
    private String cacheType;

    /**
     * 缓存实现的大版本号（如 Caffeine 的 {@code 2} / {@code 3}，Guava 的 {@code 21} / {@code 23}）。
     * 由实现层从原缓存代理探测并强制覆盖，调用方传入的值不生效
     */
    private Integer cacheVersion;

    public CacheConfig() {
    }

    private CacheConfig(String cacheName, Integer initializeSize, Long maxSize, Duration expireAfterAccess, Duration expireAfterWrite, TimeUnit timeUnit, Boolean expireVariably, Boolean recordStats, String cacheType, Integer cacheVersion) {
        this.cacheName = cacheName;
        this.initializeSize = initializeSize;
        this.maxSize = maxSize;
        this.expireAfterAccess = expireAfterAccess;
        this.expireAfterWrite = expireAfterWrite;
        this.timeUnit = timeUnit;
        this.expireVariably = expireVariably;
        this.recordStats = recordStats;
        this.cacheType = cacheType;
        this.cacheVersion = cacheVersion;
    }

    public String getCacheName() {
        return cacheName;
    }

    public void setCacheName(String cacheName) {
        this.cacheName = cacheName;
    }

    public Integer getInitializeSize() {
        return initializeSize;
    }

    public void setInitializeSize(Integer initializeSize) {
        this.initializeSize = initializeSize;
    }

    public Long getMaxSize() {
        return maxSize;
    }

    public void setMaxSize(Long maxSize) {
        this.maxSize = maxSize;
    }

    public Duration getExpireAfterAccess() {
        return expireAfterAccess;
    }

    public void setExpireAfterAccess(Duration expireAfterAccess) {
        this.expireAfterAccess = expireAfterAccess;
    }

    public Duration getExpireAfterWrite() {
        return expireAfterWrite;
    }

    public void setExpireAfterWrite(Duration expireAfterWrite) {
        this.expireAfterWrite = expireAfterWrite;
    }

    public TimeUnit getTimeUnit() {
        return timeUnit;
    }

    public void setTimeUnit(TimeUnit timeUnit) {
        this.timeUnit = timeUnit;
    }

    public Boolean getExpireVariably() {
        return expireVariably;
    }

    public void setExpireVariably(Boolean expireVariably) {
        this.expireVariably = expireVariably;
    }

    public Boolean getRecordStats() {
        return recordStats;
    }

    public void setRecordStats(Boolean recordStats) {
        this.recordStats = recordStats;
    }

    public String getCacheType() {
        return cacheType;
    }

    public void setCacheType(String cacheType) {
        this.cacheType = cacheType;
    }

    public Integer getCacheVersion() {
        return cacheVersion;
    }

    public void setCacheVersion(Integer cacheVersion) {
        this.cacheVersion = cacheVersion;
    }

    /**
     * 防御性拷贝：返回字段完全一致的新实例。
     * <p>
     * 所有字段均为不可变类型（String / Number / Boolean / Duration / TimeUnit），浅拷贝即安全。
     * 对外出入口统一使用拷贝：入口拷贝保证不修改调用方传入对象，
     * 出口拷贝保证调用方修改返回值不会污染内部配置。
     */
    public CacheConfig copy() {
        return new CacheConfig(cacheName, initializeSize, maxSize, expireAfterAccess, expireAfterWrite,
                timeUnit, expireVariably, recordStats, cacheType, cacheVersion);
    }

    public static CacheConfigBuilder builder() {
        return new CacheConfigBuilder();
    }

    public static class CacheConfigBuilder {
        private String cacheName;
        private Integer initializeSize;
        private Long maxSize;
        private Duration expireAfterAccess;
        private Duration expireAfterWrite;
        private TimeUnit timeUnit;
        private Boolean expireVariably;
        private Boolean recordStats;
        private String cacheType;
        private Integer cacheVersion;

        CacheConfigBuilder() {
        }

        public CacheConfigBuilder cacheName(String cacheName) {
            this.cacheName = cacheName;
            return this;
        }

        public CacheConfigBuilder initializeSize(Integer initializeSize) {
            this.initializeSize = initializeSize;
            return this;
        }

        public CacheConfigBuilder maxSize(Long maxSize) {
            this.maxSize = maxSize;
            return this;
        }

        public CacheConfigBuilder expireAfterAccess(Duration expireAfterAccess) {
            this.expireAfterAccess = expireAfterAccess;
            return this;
        }

        public CacheConfigBuilder expireAfterWrite(Duration expireAfterWrite) {
            this.expireAfterWrite = expireAfterWrite;
            return this;
        }

        public CacheConfigBuilder timeUnit(TimeUnit timeUnit) {
            this.timeUnit = timeUnit;
            return this;
        }

        public CacheConfigBuilder expireVariably(Boolean expireVariably) {
            this.expireVariably = expireVariably;
            return this;
        }

        public CacheConfigBuilder recordStats(Boolean recordStats) {
            this.recordStats = recordStats;
            return this;
        }

        public CacheConfigBuilder cacheType(String cacheType) {
            this.cacheType = cacheType;
            return this;
        }

        public CacheConfigBuilder cacheVersion(Integer cacheVersion) {
            this.cacheVersion = cacheVersion;
            return this;
        }

        public CacheConfig build() {
            return new CacheConfig(cacheName, initializeSize, maxSize, expireAfterAccess, expireAfterWrite, timeUnit, expireVariably, recordStats, cacheType, cacheVersion);
        }
    }
}
