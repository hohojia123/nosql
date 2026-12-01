package com.example.nosql.controller;

import com.example.nosql.common.Result;
import com.example.nosql.pojo.vo.CacheStatsVO;
import com.example.nosql.service.CacheService;
import com.example.nosql.service.StockService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 演示辅助接口：缓存命中率、手动删缓存、锁开关、重置库存。
 * 全部受登录拦截器保护。
 */
@RestController
public class CacheAdminController {

    private final CacheService cacheService;
    private final StockService stockService;

    public CacheAdminController(CacheService cacheService, StockService stockService) {
        this.cacheService = cacheService;
        this.stockService = stockService;
    }

    /** 场景 3：缓存命中率 */
    @GetMapping("/cache/stats")
    public Result<CacheStatsVO> stats() {
        return Result.success(cacheService.stats());
    }

    @PostMapping("/cache/stats/reset")
    public Result<Void> resetStats() {
        cacheService.resetStats();
        return Result.success();
    }

    /** 场景 3：手动删某个商品缓存，演示「绕过后端改库 → DEL 后回源」 */
    @DeleteMapping("/cache/product/{productId}")
    public Result<Void> evict(@PathVariable Long productId) {
        cacheService.evictProduct(productId);
        return Result.success();
    }

    /** 场景 2：查看锁开关 */
    @GetMapping("/admin/lock-switch")
    public Result<Map<String, Object>> getLockSwitch() {
        return Result.success(lockState(stockService.isLockEnabled()));
    }

    /** 场景 2：切换锁开关，false 时走无锁对照逻辑 */
    @PostMapping("/admin/lock-switch")
    public Result<Map<String, Object>> setLockSwitch(@RequestParam Boolean enabled) {
        stockService.setLockEnabled(enabled);
        return Result.success(lockState(stockService.isLockEnabled()));
    }

    /** 演示前重置库存 */
    @PostMapping("/admin/reset-stock/{productId}")
    public Result<Map<String, Object>> resetStock(@PathVariable Long productId,
                                                  @RequestParam(defaultValue = "100") Integer stock) {
        stockService.resetStock(productId, stock);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("productId", productId);
        data.put("stockQty", stock);
        return Result.success(data);
    }

    private Map<String, Object> lockState(boolean enabled) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("lockEnabled", enabled);
        data.put("mode", enabled ? "locked" : "unlocked");
        return data;
    }
}
