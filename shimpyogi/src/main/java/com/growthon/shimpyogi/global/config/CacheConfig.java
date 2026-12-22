package com.growthon.shimpyogi.global.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    public CacheManager cacheManager() {
        CaffeineCache routeCache = new CaffeineCache(
            "routeCache",
            Caffeine.newBuilder().maximumSize(500).expireAfterWrite(30, TimeUnit.MINUTES).build()
        );
        CaffeineCache busStationCache = new CaffeineCache(
            "busStationCache",
            Caffeine.newBuilder().maximumSize(1000).expireAfterWrite(24, TimeUnit.HOURS).build()
        );
        CaffeineCache busArrivalCache = new CaffeineCache(
            "busArrivalCache",
            Caffeine.newBuilder().maximumSize(500).expireAfterWrite(30, TimeUnit.SECONDS).build()
        );
        CaffeineCache subwayArrivalCache = new CaffeineCache(
            "subwayArrivalCache",
            Caffeine.newBuilder().maximumSize(500).expireAfterWrite(30, TimeUnit.SECONDS).build()
        );

        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(routeCache, busStationCache, busArrivalCache, subwayArrivalCache));
        return manager;
    }
}
