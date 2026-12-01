package com.example.nosql.service;

import com.example.nosql.common.BusinessException;
import com.example.nosql.common.RedisKeys;
import com.example.nosql.mapper.ProductMapper;
import com.example.nosql.pojo.entity.ProductDetail;
import com.example.nosql.pojo.vo.CacheStatsVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * 场景 3：Cache-Aside。
 * 读：先 Redis → 未命中查 MySQL 双表 → 回填。
 * 写：业务方先更新 MySQL，成功后调用 evictProduct 删缓存。
 * 一致性策略：不做延迟双删，旧值最多存活到 TTL 到期（最终一致）。
 */
@Service
public class CacheService {

    private final StringRedisTemplate redis;
    private final ProductMapper productMapper;
    private final JsonMapper jsonMapper;

    @Value("${cache.product-ttl-seconds:600}")
    private int productTtlSeconds;

    @Value("${cache.product-ttl-random-seconds:60}")
    private int productTtlRandomSeconds;

    @Value("${cache.null-ttl-seconds:60}")
    private int nullTtlSeconds;

    public CacheService(StringRedisTemplate redis, ProductMapper productMapper, JsonMapper jsonMapper) {
        this.redis = redis;
        this.productMapper = productMapper;
        this.jsonMapper = jsonMapper;
    }

    /**
     * 查商品详情：命中缓存返回 source=redis；未命中回源 MySQL 返回 source=mysql 并回填。
     */
    public ProductDetail getProductDetail(Long productId) {
        if (productId == null) {
            throw new BusinessException(400, "商品ID不能为空");
        }
        String cacheKey = RedisKeys.productCache(productId);
        String cachedJson = redis.opsForValue().get(cacheKey);

        if (cachedJson != null) {
            redis.opsForValue().increment(RedisKeys.CACHE_HIT);
            if (RedisKeys.NULL_VALUE.equals(cachedJson)) {
                throw new BusinessException(404, "商品不存在");
            }
            ProductDetail cached = fromJson(cachedJson);
            cached.setSource("redis");
            return cached;
        }

        // 缓存未命中：计 miss，回源 MySQL
        redis.opsForValue().increment(RedisKeys.CACHE_MISS);
        ProductDetail detail = productMapper.selectDetailById(productId);
        if (detail == null) {
            // 空值缓存：防止同一个不存在的商品反复打到 MySQL
            redis.opsForValue().set(cacheKey, RedisKeys.NULL_VALUE, nullTtlSeconds, TimeUnit.SECONDS);
            throw new BusinessException(404, "商品不存在");
        }

        detail.setSource("mysql");
        // 回填时把 source 去掉，避免缓存里固化数据来源
        int ttl = productTtlSeconds + ThreadLocalRandom.current().nextInt(productTtlRandomSeconds + 1);
        redis.opsForValue().set(cacheKey, toJson(detail.copyWithoutSource()), ttl, TimeUnit.SECONDS);
        return detail;
    }

    /** 写操作成功后删除缓存（不是更新缓存） */
    public void evictProduct(Long productId) {
        if (productId != null) {
            redis.delete(RedisKeys.productCache(productId));
        }
    }

    public CacheStatsVO stats() {
        long hit = parseLong(redis.opsForValue().get(RedisKeys.CACHE_HIT));
        long miss = parseLong(redis.opsForValue().get(RedisKeys.CACHE_MISS));
        long total = hit + miss;
        double hitRate = total == 0 ? 0.0 : (double) hit / total;
        return new CacheStatsVO(hit, miss, Math.round(hitRate * 10000) / 10000.0);
    }

    public void resetStats() {
        redis.delete(RedisKeys.CACHE_HIT);
        redis.delete(RedisKeys.CACHE_MISS);
    }

    private String toJson(ProductDetail detail) {
        try {
            return jsonMapper.writeValueAsString(detail);
        } catch (Exception e) {
            throw new BusinessException(500, "商品缓存序列化失败：" + e.getMessage());
        }
    }

    private ProductDetail fromJson(String json) {
        try {
            return jsonMapper.readValue(json, ProductDetail.class);
        } catch (Exception e) {
            throw new BusinessException(500, "商品缓存反序列化失败：" + e.getMessage());
        }
    }

    private long parseLong(String value) {
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
