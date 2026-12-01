package com.example.nosql.service;

import com.example.nosql.common.RedisKeys;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.UUID;

/**
 * 场景 2：手搓的 ZSET 分布式锁（不引 Redisson）。
 *
 * key 为一个 ZSET，member 是每次请求唯一的 lockId，score 是「入队时间 + TTL」。
 * 抢锁 = 先清过期成员，再把自己 ZADD 进队列，只有 score 最小（排第一）的 member 算拿到锁。
 * 释放 = Lua 里只 ZREM 自己的 member，天然防误删别人的锁。
 */
@Service
public class StockLockService {

    private final StringRedisTemplate redis;
    private final DefaultRedisScript<Long> acquireScript;
    private final DefaultRedisScript<Long> releaseScript;
    private final long ttlMs;
    private final int retryTimes;
    private final long retryIntervalMs;

    public StockLockService(StringRedisTemplate redis,
                            @Qualifier("zsetLockAcquireScript") DefaultRedisScript<Long> acquireScript,
                            @Qualifier("zsetLockReleaseScript") DefaultRedisScript<Long> releaseScript,
                            @Value("${seckill.lock.ttl-ms:30000}") long ttlMs,
                            @Value("${seckill.lock.retry-times:1000}") int retryTimes,
                            @Value("${seckill.lock.retry-interval-ms:5}") long retryIntervalMs) {
        this.redis = redis;
        this.acquireScript = acquireScript;
        this.releaseScript = releaseScript;
        this.ttlMs = ttlMs;
        this.retryTimes = retryTimes;
        this.retryIntervalMs = retryIntervalMs;
    }

    /**
     * 尝试获取锁，失败按配置短轮询重试。
     *
     * @return 成功返回本次 lockId（释放时要用），失败返回 null
     */
    public String lock(Long productId) {
        String lockId = UUID.randomUUID().toString();
        for (int i = 0; i < retryTimes; i++) {
            if (tryAcquire(productId, lockId)) {
                return lockId;
            }
            if (i < retryTimes - 1 && !sleep()) {
                break;
            }
        }
        // 彻底失败：把自己从排队队列里清掉，避免留下幽灵成员
        unlock(productId, lockId);
        return null;
    }

    /** 释放锁：Lua 保证「只删自己的 member」 */
    public void unlock(Long productId, String lockId) {
        redis.execute(releaseScript,
                Collections.singletonList(RedisKeys.stockLock(productId)),
                lockId);
    }

    private boolean tryAcquire(Long productId, String lockId) {
        Long result = redis.execute(acquireScript,
                Collections.singletonList(RedisKeys.stockLock(productId)),
                String.valueOf(System.currentTimeMillis()),
                lockId,
                String.valueOf(ttlMs));
        return result != null && result == 1L;
    }

    private boolean sleep() {
        try {
            Thread.sleep(retryIntervalMs);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
