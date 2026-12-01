package com.example.nosql.service;

import com.example.nosql.common.BusinessException;
import com.example.nosql.common.RedisKeys;
import com.example.nosql.mapper.InventoryMapper;
import com.example.nosql.pojo.entity.Inventory;
import com.example.nosql.pojo.vo.SeckillResultVO;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 场景 2：秒杀扣库存。
 *
 * 有锁：Redis ZSET 分布式锁 → 查库存 → 条件 UPDATE 扣减 → 删缓存 → 释放锁。
 * 无锁：先读后写，用来现场对比并发下的丢失更新 / 超卖（通过 /admin/lock-switch 切换）。
 */
@Service
public class StockService {

    private final InventoryMapper inventoryMapper;
    private final StockLockService stockLockService;
    private final CacheService cacheService;
    private final StringRedisTemplate redis;

    public StockService(InventoryMapper inventoryMapper,
                        StockLockService stockLockService,
                        CacheService cacheService,
                        StringRedisTemplate redis) {
        this.inventoryMapper = inventoryMapper;
        this.stockLockService = stockLockService;
        this.cacheService = cacheService;
        this.redis = redis;
    }

    public SeckillResultVO seckill(Long productId, Integer qty) {
        if (productId == null) {
            throw new BusinessException(400, "商品ID不能为空");
        }
        if (qty == null || qty <= 0) {
            throw new BusinessException(400, "购买数量必须大于 0");
        }

        if (!isLockEnabled()) {
            return seckillWithoutLock(productId, qty);
        }
        return seckillWithLock(productId, qty);
    }

    private SeckillResultVO seckillWithLock(Long productId, Integer qty) {
        String lockId = stockLockService.lock(productId);
        if (lockId == null) {
            throw new BusinessException(409, "手慢了，请稍后重试");
        }
        try {
            Inventory inventory = inventoryMapper.selectByProductId(productId);
            if (inventory == null) {
                throw new BusinessException(404, "库存记录不存在");
            }
            if (inventory.getStockQty() < qty) {
                throw new BusinessException(409, "库存不足");
            }

            // 条件更新：即使锁出问题，stock_qty >= qty 也能兜住不扣成负数
            int rows = inventoryMapper.decreaseStock(productId, qty);
            if (rows == 0) {
                throw new BusinessException(409, "库存不足");
            }

            // 库存变了，热点缓存必须失效，否则会读到旧库存
            cacheService.evictProduct(productId);
            Integer remaining = inventoryMapper.selectStock(productId);
            return new SeckillResultVO(productId, qty, remaining, "locked");
        } finally {
            // 只释放自己持有的锁
            stockLockService.unlock(productId, lockId);
        }
    }

    /**
     * 无锁对照：先读库存，再用读到的旧值覆盖写。
     * 两个请求同时读到 5，都写 4，就会出现「卖了两件、只扣一件」的丢失更新。
     */
    private SeckillResultVO seckillWithoutLock(Long productId, Integer qty) {
        Inventory inventory = inventoryMapper.selectByProductId(productId);
        if (inventory == null) {
            throw new BusinessException(404, "库存记录不存在");
        }
        if (inventory.getStockQty() < qty) {
            throw new BusinessException(409, "库存不足");
        }
        try {
            inventoryMapper.updateStock(productId, inventory.getStockQty() - qty);
        } catch (DataIntegrityViolationException e) {
            // CHECK (stock_qty >= 0) 兜底，扣成负数时转成业务冲突
            throw new BusinessException(409, "库存不足");
        }
        cacheService.evictProduct(productId);
        Integer remaining = inventoryMapper.selectStock(productId);
        return new SeckillResultVO(productId, qty, remaining, "unlocked");
    }

    /** 锁开关：Redis 里没有配置时默认开启 */
    public boolean isLockEnabled() {
        String value = redis.opsForValue().get(RedisKeys.LOCK_SWITCH);
        return value == null || Boolean.parseBoolean(value);
    }

    public void setLockEnabled(boolean enabled) {
        redis.opsForValue().set(RedisKeys.LOCK_SWITCH, String.valueOf(enabled));
    }

    /** 演示前把库存重置到指定值，并删缓存 */
    public void resetStock(Long productId, Integer stockQty) {
        if (productId == null || stockQty == null || stockQty < 0) {
            throw new BusinessException(400, "商品ID和库存必须合法");
        }
        Inventory inventory = inventoryMapper.selectByProductId(productId);
        if (inventory == null) {
            throw new BusinessException(404, "库存记录不存在");
        }
        inventoryMapper.updateStock(productId, stockQty);
        cacheService.evictProduct(productId);
    }
}
