package com.qilinfish.website.service;

import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.qilinfish.website.service.ContactRateLimiter.Result.ACCEPTED;
import static com.qilinfish.website.service.ContactRateLimiter.Result.LIMIT_PER_SOURCE;
import static com.qilinfish.website.service.ContactRateLimiter.Result.LIMIT_TOTAL;
import static org.assertj.core.api.Assertions.assertThat;

/** site-security B1, B2, B5 on the limiter alone, with a clock the test moves. */
class ContactRateLimiterTest {

    final MutableClock clock = new MutableClock();
    final ContactRateLimiter limiter = new ContactRateLimiter(clock);

    @Test
    void theLimitsAreFivePerSourceAndTwentyInTotalPerHour() {
        assertThat(ContactRateLimiter.MAX_PER_SOURCE).isEqualTo(5);
        assertThat(ContactRateLimiter.MAX_TOTAL).isEqualTo(20);
        assertThat(ContactRateLimiter.WINDOW).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void fivePerSourceThenRefused() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("1.1.1.1")).isEqualTo(ACCEPTED);
        }
        assertThat(limiter.tryAcquire("1.1.1.1")).isEqualTo(LIMIT_PER_SOURCE);
        assertThat(limiter.tryAcquire("2.2.2.2")).isEqualTo(ACCEPTED);
    }

    @Test
    void totalLimitAcrossSources() {
        for (int i = 0; i < 20; i++) {
            assertThat(limiter.tryAcquire("10.0.0." + i)).isEqualTo(ACCEPTED);
        }
        assertThat(limiter.tryAcquire("10.0.1.1")).isEqualTo(LIMIT_TOTAL);
    }

    @Test
    void rollingWindowFreesOldestSlotOnly() {
        limiter.tryAcquire("1.1.1.1");                                // t = 0
        clock.advance(Duration.ofMinutes(30));
        for (int i = 0; i < 4; i++) limiter.tryAcquire("1.1.1.1");    // t = 30 min
        assertThat(limiter.tryAcquire("1.1.1.1")).isEqualTo(LIMIT_PER_SOURCE);
        clock.advance(Duration.ofMinutes(30).minusSeconds(1));        // 59:59 — the first is not yet an hour old
        assertThat(limiter.tryAcquire("1.1.1.1")).isEqualTo(LIMIT_PER_SOURCE);
        clock.advance(Duration.ofSeconds(1));                         // 60:00
        assertThat(limiter.tryAcquire("1.1.1.1")).isEqualTo(ACCEPTED);
        assertThat(limiter.tryAcquire("1.1.1.1")).isEqualTo(LIMIT_PER_SOURCE);
    }

    @Test
    void theTimerRemovesHourOldEntriesWithoutANewRequest() {
        for (int i = 0; i < 3; i++) limiter.tryAcquire("1.1.1.1");
        limiter.tryAcquire("2001:db8::/64");
        clock.advance(Duration.ofHours(1).minusSeconds(1));
        limiter.removeExpired();
        assertThat(limiter.held()).containsExactly(4, 2);
        clock.advance(Duration.ofSeconds(1));
        limiter.removeExpired();
        assertThat(limiter.held()).containsExactly(0, 0);
    }

    @Test
    void theTimerRunsEveryTenSeconds() throws Exception {
        Scheduled s = ContactRateLimiter.class.getMethod("removeExpired").getAnnotation(Scheduled.class);
        assertThat(s.fixedDelay()).isEqualTo(10);
        assertThat(s.timeUnit()).isEqualTo(TimeUnit.SECONDS);
    }

    @Test
    void refusedSourcesLeaveNothingBehind() {
        for (int i = 0; i < 10_000; i++) limiter.tryAcquire("s" + i);
        assertThat(limiter.held()).containsExactly(20, 20);
    }

    @Test
    void simultaneousRequestsNeverExceedTheLimits() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger sameSource = new AtomicInteger();
        AtomicInteger total = new AtomicInteger();
        for (int i = 0; i < 400; i++) {
            final String src = (i % 2 == 0) ? "same" : "other" + i;
            pool.submit(() -> {
                start.await();
                if (limiter.tryAcquire(src) == ACCEPTED) {
                    total.incrementAndGet();
                    if (src.equals("same")) sameSource.incrementAndGet();
                }
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        assertThat(sameSource.get()).isEqualTo(5);
        assertThat(total.get()).isEqualTo(20);
    }

    @Test
    void ipv6CountsTheSlash64AndIpv4TheAddress() {
        assertThat(ContactSource.normalize("2001:db8:1:2:aaaa::1")).isEqualTo("2001:db8:1:2::/64");
        assertThat(ContactSource.normalize("2001:DB8:1:2:bbbb::9")).isEqualTo("2001:db8:1:2::/64");
        assertThat(ContactSource.normalize("2001:db8:1:3::1")).isEqualTo("2001:db8:1:3::/64");
        assertThat(ContactSource.normalize("203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(ContactSource.normalize("::ffff:203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(ContactSource.normalize("999.1.1.1")).isNull();
        assertThat(ContactSource.normalize("01.2.3.4")).isEqualTo("1.2.3.4");   // the same address, written with a zero
        assertThat(ContactSource.normalize("example.com")).isNull();
        assertThat(ContactSource.normalize("1.2.3.4, 5.6.7.8")).isNull();
        assertThat(ContactSource.normalize("fe80::1%eth0")).isNull();
        assertThat(ContactSource.normalize("")).isNull();
    }
}
