package com.example.nosql.common;

/**
 * 所有 Redis key 集中在这里，避免散落在各个 Service 里写错前缀。
 */
public final class RedisKeys {

    private RedisKeys() {
    }

    /** 场景 1：token -> Hash{userId, phone, loginAt} */
    public static String token(String token) {
        return "auth:token:" + token;
    }

    /** 场景 1：userId -> 当前 token（顶号 / 在线列表） */
    public static String userToken(Long userId) {
        return "auth:user:" + userId;
    }

    /** 场景 3：商品缓存 */
    public static String productCache(Long productId) {
        return "cache:product:" + productId;
    }

    /** 场景 2：库存锁 */
    public static String stockLock(Long productId) {
        return "lock:stock:" + productId;
    }

    public static final String CACHE_HIT = "cache:hit";
    public static final String CACHE_MISS = "cache:miss";

    /** 秒杀锁开关：true / false，默认 true；用于现场对比有锁 / 无锁 */
    public static final String LOCK_SWITCH = "config:seckill:lock:enabled";

    /** 空值缓存哨兵，防止缓存穿透 */
    public static final String NULL_VALUE = "__NULL__";
}
