package com.qilinfish.website.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * site-security B1, B2, B5: how many contact-form messages are accepted in any rolling hour,
 * per source key (ContactSource) and for all visitors together.
 * Held in memory only: the source key and the accepted times, no message content; nothing is logged or written.
 * An entry goes away when it is one hour old: at the next send, or at the latest SWEEP_SECONDS later by the timer.
 * Memory is bounded: at most MAX_TOTAL accepted times, so at most MAX_TOTAL keys.
 */
@Service
public class ContactRateLimiter {

    public static final int MAX_PER_SOURCE = 5;    // D1
    public static final int MAX_TOTAL = 20;        // D2
    public static final Duration WINDOW = Duration.ofHours(1);
    static final long SWEEP_SECONDS = 10;          // worst case an entry outlives the hour

    public enum Result { ACCEPTED, LIMIT_PER_SOURCE, LIMIT_TOTAL }

    private final Clock clock;
    private final Deque<Instant> all = new ArrayDeque<>();
    private final Map<String, Deque<Instant>> bySource = new HashMap<>();

    /** The system clock, unless the context has a Clock bean (only tests define one). */
    @Autowired
    public ContactRateLimiter(ObjectProvider<Clock> __clock) {
        this(__clock.getIfAvailable(Clock::systemUTC));
    }

    public ContactRateLimiter(Clock __clock) {
        this.clock = __clock;
    }

    /** Takes one slot for this source if both limits allow it. A taken slot is not given back (D3). */
    public synchronized Result tryAcquire(String __source) {
        Instant now = clock.instant();
        removeExpiredAt(now);
        Deque<Instant> mine = bySource.get(__source);
        if (mine != null && mine.size() >= MAX_PER_SOURCE) {
            return Result.LIMIT_PER_SOURCE;
        }
        if (all.size() >= MAX_TOTAL) {
            return Result.LIMIT_TOTAL;
        }
        all.addLast(now);
        bySource.computeIfAbsent(__source, k -> new ArrayDeque<>()).addLast(now);
        return Result.ACCEPTED;
    }

    /** B5: removes entries one hour old even when nobody sends the form. */
    @Scheduled(fixedDelay = SWEEP_SECONDS, timeUnit = TimeUnit.SECONDS)
    public synchronized void removeExpired() {
        removeExpiredAt(clock.instant());
    }

    /** Accepted times and source keys held now, without removing anything (for tests). */
    public synchronized int[] held() {
        return new int[] { all.size(), bySource.size() };
    }

    private void removeExpiredAt(Instant __now) {
        Instant cutoff = __now.minus(WINDOW);
        while (!all.isEmpty() && !all.peekFirst().isAfter(cutoff)) {
            all.pollFirst();
        }
        bySource.values().removeIf(d -> {
            while (!d.isEmpty() && !d.peekFirst().isAfter(cutoff)) {
                d.pollFirst();
            }
            return d.isEmpty();
        });
    }
}
