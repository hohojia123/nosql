-- ZSET 分布式锁：尝试获取锁（一段 Lua 保证原子性）
-- KEYS[1] = lock:stock:{productId}
-- ARGV[1] = 当前时间戳（毫秒）
-- ARGV[2] = 本次请求唯一的 lockId（UUID）
-- ARGV[3] = 锁存活时间（毫秒）
--
-- 思路：
--   1. 先清掉 score 已经过期的排队者（score = 入队时间 + TTL）；
--   2. 把自己按顺序加入 ZSET（NX：已存在则不重复加分，保证重试时排队位置不变）；
--   3. 只有 ZSET 中 score 最小（即排在最前）的那一个才算拿到锁；
--   4. 给 key 续 PEXPIRE，防止排队者还在、key 却先过期。
--
-- 返回 1 = 拿到锁，0 = 没抢到（继续排队 / 重试）

redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])

local score = tonumber(ARGV[1]) + tonumber(ARGV[3])
redis.call('ZADD', KEYS[1], 'NX', score, ARGV[2])

local first = redis.call('ZRANGE', KEYS[1], 0, 0)[1]
redis.call('PEXPIRE', KEYS[1], ARGV[3])

if first == ARGV[2] then
    return 1
end
return 0
