-- KEYS[1]: 唯一批次 Hash
-- KEYS[2]: pending ZSet
-- ARGV[1]: batchId
local deleted = redis.call('DEL', KEYS[1])
local removed = redis.call('ZREM', KEYS[2], ARGV[1])
return {deleted, removed}
