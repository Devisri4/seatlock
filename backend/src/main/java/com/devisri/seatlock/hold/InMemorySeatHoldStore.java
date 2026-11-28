package com.devisri.seatlock.hold;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Seat holds in this server's memory, for local runs and tests where no Redis is configured. Same rules as
 * {@link RedisSeatHoldStore}; every method is synchronized, which plays the part of Redis running one command
 * (or one script) at a time. Only works with a single server.
 */
public class InMemorySeatHoldStore implements SeatHoldStore {

    private final Map<Long, Hold> holds = new HashMap<>();
    private final Clock clock;

    public InMemorySeatHoldStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public synchronized Optional<Hold> hold(long seatId, String guestId, Duration ttl) {
        LockResult result = holdAll(List.of(seatId), guestId, ttl);
        return result.locked() ? Optional.of(new Hold(guestId, result.expiresAt())) : Optional.empty();
    }

    @Override
    public synchronized LockResult holdAll(List<Long> seatIds, String guestId, Duration ttl) {
        Instant now = clock.instant();
        holds.values().removeIf(h -> h.isExpiredAt(now)); // Redis drops expired keys by itself; here we tidy up
        for (Long seatId : seatIds) {
            Hold current = holds.get(seatId);
            if (current != null && !current.guestId().equals(guestId)) {
                return new LockResult(null, seatId);
            }
        }
        Instant expiresAt = now.plus(ttl);
        seatIds.forEach(seatId -> holds.put(seatId, new Hold(guestId, expiresAt)));
        return new LockResult(expiresAt, null);
    }

    @Override
    public synchronized boolean release(long seatId, String guestId) {
        Hold current = holds.get(seatId);
        if (current == null || !current.guestId().equals(guestId)) {
            return false;
        }
        holds.remove(seatId);
        return !current.isExpiredAt(clock.instant());
    }

    @Override
    public synchronized Map<Long, Hold> holds(Collection<Long> seatIds) {
        Instant now = clock.instant();
        Map<Long, Hold> result = new HashMap<>();
        for (Long seatId : seatIds) {
            Hold hold = holds.get(seatId);
            if (hold != null && !hold.isExpiredAt(now)) {
                result.put(seatId, hold);
            }
        }
        return result;
    }
}
