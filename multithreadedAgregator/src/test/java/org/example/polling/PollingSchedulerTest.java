package org.example.polling;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class PollingSchedulerTest {
    private final PollingScheduler scheduler = new PollingScheduler(() -> new ScheduledThreadPoolExecutor(1));

    @Test
    void limitsConcurrencyAndCancelsTasksWaitingInTheQueue() throws Exception {
        CountDownLatch twoRunning = new CountDownLatch(2);
        CountDownLatch finish = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        var run = scheduler.start(2, Duration.ofMinutes(1),
                List.of(task("1"), task("2"), task("3")), task -> {
                    calls.incrementAndGet();
                    twoRunning.countDown();
                    await(finish);
                });
        try {
            assertThat(twoRunning.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(calls.get()).isEqualTo(2);
        } finally {
            run.stop();
            finish.countDown();
            run.awaitStop();
        }
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void waitsTheWholeIntervalAfterThePreviousExecutionEnds() throws Exception {
        Duration delay = Duration.ofMillis(100);
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        AtomicLong firstEndedAt = new AtomicLong();
        AtomicLong secondStartedAt = new AtomicLong();
        var run = scheduler.start(2, delay, List.of(task("1")), task -> {
            if (calls.incrementAndGet() == 1) {
                firstStarted.countDown();
                await(releaseFirst);
                firstEndedAt.set(System.nanoTime());
            } else if (secondStartedAt.compareAndSet(0, System.nanoTime())) {
                secondStarted.countDown();
            }
        });
        try {
            assertThat(firstStarted.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(secondStarted.await(delay.multipliedBy(2).toNanos(), TimeUnit.NANOSECONDS)).isFalse();
            releaseFirst.countDown();
            assertThat(secondStarted.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(secondStartedAt.get() - firstEndedAt.get()).isGreaterThanOrEqualTo(delay.toNanos());
        } finally {
            run.stop();
            releaseFirst.countDown();
            run.awaitStop();
        }
    }

    private static PollingTask task(String search) {
        return new PollingTask("spaceflight", Map.of("search", search));
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(8, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Test latch was not released");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
