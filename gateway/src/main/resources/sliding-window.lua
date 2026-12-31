-- Sliding window rate limit. Redis runs the whole script as one step, so two requests can never take the same last place.
-- KEYS[1]  the request times of one caller, a sorted set
-- ARGV     window in ms, limit, request id
-- Returns 0 when the request is allowed, otherwise how many ms to wait.

local window = tonumber(ARGV[1])
local limit = tonumber(ARGV[2])

local time = redis.call('TIME')  -- seconds and microseconds, from the clock of Redis
local now = time[1] * 1000 + math.floor(time[2] / 1000)

redis.call('ZREMRANGEBYSCORE', KEYS[1], 0, now - window)  -- forget requests that left the window

if redis.call('ZCARD', KEYS[1]) >= limit then
    local oldest = redis.call('ZRANGE', KEYS[1], 0, 0, 'WITHSCORES')
    return oldest[2] + window - now
end

redis.call('ZADD', KEYS[1], now, ARGV[3])
redis.call('PEXPIRE', KEYS[1], window)  -- Redis deletes the set when the key is not used any more
return 0
