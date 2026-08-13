-- KEYS[1]: 实时访问量 source Hash
-- KEYS[2]: 唯一批次 Hash
-- KEYS[3]: pending ZSet
-- ARGV[1]: batchId
-- ARGV[2]: 创建时间戳（毫秒）
if redis.call('EXISTS', KEYS[2]) == 1 then
    return -1
end
local itemCount = redis.call('HLEN', KEYS[1])
if itemCount == 0 then
    return 0
end
redis.call('RENAME', KEYS[1], KEYS[2])
redis.call('ZADD', KEYS[3], ARGV[2], ARGV[1])
return itemCount
