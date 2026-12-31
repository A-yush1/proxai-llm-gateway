-- Counts a failure of a provider, and opens its circuit breaker when there are too many.
-- KEYS[1]  the number of failures in a row
-- KEYS[2]  exists while the breaker is open
-- ARGV     seconds until failures are forgotten, failures that open the breaker, seconds it stays open

local failures = redis.call('INCR', KEYS[1])
redis.call('EXPIRE', KEYS[1], ARGV[1])
if failures >= tonumber(ARGV[2]) then
    redis.call('SET', KEYS[2], 1, 'EX', ARGV[3])
end
