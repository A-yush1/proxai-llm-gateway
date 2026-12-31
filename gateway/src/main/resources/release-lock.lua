-- Gives a lock back, but only if it is still ours. Ours may have expired, and then another request has it now.
-- KEYS[1]  the lock
-- ARGV[1]  the owner who wants to release it

if redis.call('GET', KEYS[1]) == ARGV[1] then
    redis.call('DEL', KEYS[1])
end
