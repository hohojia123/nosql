package com.example.nosql.service;

import com.example.nosql.common.BusinessException;
import com.example.nosql.common.RedisKeys;
import com.example.nosql.mapper.ProductMapper;
import com.example.nosql.pojo.entity.ProductDetail;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * 场景 3：Cache-Aside。
 * 读：先 Redis → 未命中查 MySQL 双表 → 回填。
 * 写：
 *   - 后台低频增删改：先更新 MySQL，成功后删缓存；
 *   - 秒杀高频扣减：在锁内直接更新缓存库存，避免 DEL 后查询全部回源。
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
     * 查商品详情：命中缓存直接返回；未命中回源 MySQL 并回填。
     */
    public ProductDetail getProductDetail(Long productId) {
        if (productId == null) {
            throw new BusinessException(400, "商品ID不能为空");
        }
        String cacheKey = RedisKeys.productCache(productId);
        String cachedJson = redis.opsForValue().get(cacheKey);

        if (cachedJson != null) {
            if (RedisKeys.NULL_VALUE.equals(cachedJson)) {
                throw new BusinessException(404, "商品不存在");
            }
            return fromJson(cachedJson);
        }

        // 缓存未命中：回源 MySQL
        ProductDetail detail = productMapper.selectDetailById(productId);
        if (detail == null) {
            // 空值缓存：防止同一个不存在的商品反复打到 MySQL
            redis.opsForValue().set(cacheKey, RedisKeys.NULL_VALUE, nullTtlSeconds, TimeUnit.SECONDS);
            throw new BusinessException(404, "商品不存在");
        }

        int ttl = productTtlSeconds + ThreadLocalRandom.current().nextInt(productTtlRandomSeconds + 1);
        redis.opsForValue().set(cacheKey, toJson(detail), ttl, TimeUnit.SECONDS);
        return detail;
    }

    /** 写操作成功后删除缓存（不是更新缓存） */
    public void evictProduct(Long productId) {
        if (productId != null) {
            redis.delete(RedisKeys.productCache(productId));
        }
    }

    /**
     * 秒杀扣减成功后，直接把新库存写回缓存，而不是删缓存。
     *
     * 秒杀是高频写：如果每次扣减都 DEL，热点商品缓存会反复失效，
     * 后续查询全部回源 MySQL（缓存击穿），缓存等于没用。
     * 本方法在分布式锁内调用，同一商品的扣减是串行的，读-改-写不会互相覆盖。
     * 缓存不存在时跳过，等下一次查询自然回填。
     */
    public void updateStockCache(Long productId, Integer stockQty) {
        if (productId == null || stockQty == null) {
            return;
        }
        String cacheKey = RedisKeys.productCache(productId);
        try {
            String cachedJson = redis.opsForValue().get(cacheKey);
            if (cachedJson == null || RedisKeys.NULL_VALUE.equals(cachedJson)) {
                return;
            }
            ProductDetail detail = fromJson(cachedJson);
            detail.setStockQty(stockQty);
            int ttl = productTtlSeconds + ThreadLocalRandom.current().nextInt(productTtlRandomSeconds + 1);
            redis.opsForValue().set(cacheKey, toJson(detail), ttl, TimeUnit.SECONDS);
        } catch (RuntimeException e) {
            // 缓存更新失败不影响已完成的扣减，删掉缓存让下次查询重建
            redis.delete(cacheKey);
        }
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
}
