-- ZSET 分布式锁：释放锁（一段 Lua 保证原子性）
-- KEYS[1] = lock:stock:{productId}
-- ARGV[1] = 本次请求持有的 lockId
--
-- 只允许删除自己的 member：
--   ZSET 中保存的是 lockId，ZREM 只会删掉属于本次请求的那一个。
--   若锁已过期被别人拿到，自己早已不在 ZSET 里，ZREM 返回 0，不会误删别人的锁。
--
-- 返回 1 = 确实删掉了自己的排队记录，0 = 已经不在队列里（过期或已释放）

local removed = redis.call('ZREM', KEYS[1], ARGV[1])

if redis.call('ZCARD', KEYS[1]) == 0 then
    redis.call('DEL', KEYS[1])
end

return removed
