-- Redis time keeps replicas of the application on the same clock. Return seconds until next token.
local clock = redis.call('TIME')
local now = tonumber(clock[1]) * 1000 + math.floor(tonumber(clock[2]) / 1000)
local state = redis.call('HMGET', KEYS[1], 'tokens', 'at')
local cap, period = tonumber(ARGV[1]), tonumber(ARGV[2])
local elapsed = math.max(0, now - (tonumber(state[2]) or now))
local tokens = math.min(cap, (tonumber(state[1]) or cap) + elapsed * cap / period)
local wait = 0
if tokens < 1 then wait = math.ceil((1 - tokens) * period / cap / 1000)
else tokens = tokens - 1 end
redis.call('HSET', KEYS[1], 'tokens', tokens, 'at', now)
redis.call('PEXPIRE', KEYS[1], period * 2)
return wait
