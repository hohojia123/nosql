package com.example.nosql.service;

import com.example.nosql.common.BusinessException;
import com.example.nosql.mapper.InventoryMapper;
import com.example.nosql.pojo.entity.Inventory;
import com.example.nosql.pojo.vo.SeckillResultVO;
import org.springframework.stereotype.Service;

/**
 * 场景 2：秒杀扣库存。
 *
 * 流程：Redis ZSET 分布式锁 → 查库存 → 条件 UPDATE 扣减 → 更新缓存库存 → 释放锁。
 */
@Service
public class StockService {

    private final InventoryMapper inventoryMapper;
    private final StockLockService stockLockService;
    private final CacheService cacheService;

    public StockService(InventoryMapper inventoryMapper,
                        StockLockService stockLockService,
                        CacheService cacheService) {
        this.inventoryMapper = inventoryMapper;
        this.stockLockService = stockLockService;
        this.cacheService = cacheService;
    }

    public SeckillResultVO seckill(Long productId, Integer qty) {
        if (productId == null) {
            throw new BusinessException(400, "商品ID不能为空");
        }
        if (qty == null || qty <= 0) {
            throw new BusinessException(400, "购买数量必须大于 0");
        }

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

            // 库存变了：在锁内把新库存写回缓存，而不是删缓存。
            // 秒杀是高频扣减，若每次都 DEL，热点缓存会反复失效、查询全部回源 MySQL。
            Integer remaining = inventoryMapper.selectStock(productId);
            cacheService.updateStockCache(productId, remaining);
            return new SeckillResultVO(productId, qty, remaining);
        } finally {
            // 只释放自己持有的锁
            stockLockService.unlock(productId, lockId);
        }
    }
}
