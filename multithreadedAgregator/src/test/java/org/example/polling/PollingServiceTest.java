package org.example.polling;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.config.PollingProperties;
import org.example.config.PollingProperties.Format;
import org.example.config.PollingProperties.Mode;
import org.example.model.CommonModel;
import org.example.service.AggregatorService;
import org.example.service.ResultsService;
import org.example.storage.JsonStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class PollingServiceTest {
    @TempDir
    private Path directory;

    @Test
    void stopWaitsForWritingAndRejectsNewStartWhileStopping() throws Exception {
        CountDownLatch polling = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch stopping = new CountDownLatch(1);
        AggregatorService aggregator = mock(AggregatorService.class);
        when(aggregator.pollOnce(eq("spaceflight"), anyMap())).thenAnswer(call -> {
            polling.countDown();
            if (!release.await(8, TimeUnit.SECONDS)) {
                throw new IllegalStateException("The poll was not released");
            }
            return List.of(record());
        });
        PollingScheduler scheduler = new PollingScheduler(() -> new ScheduledThreadPoolExecutor(1) {
            @Override
            public void shutdown() {
                super.shutdown();
                stopping.countDown();
            }
        });
        PollingService service = service(aggregator, scheduler);
        try (var caller = Executors.newSingleThreadExecutor()) {
            service.start(null);
            assertThat(polling.await(5, TimeUnit.SECONDS)).isTrue();
            var stopped = caller.submit(service::stop);
            try {
                assertThat(stopping.await(5, TimeUnit.SECONDS)).isTrue();
                assertThat(service.status().state()).isEqualTo(PollingStatus.State.STOPPING);
                assertThat(stopped.isDone()).isFalse();
                assertThatThrownBy(() -> service.start(null)).isInstanceOf(PollingService.PollingConflictException.class);
            } finally {
                release.countDown();
            }
            assertThat(stopped.get(5, TimeUnit.SECONDS).state()).isEqualTo(PollingStatus.State.STOPPED);
            assertThat(service.readData(null)).extracting(CommonModel::getSource).containsExactly("spaceflight");
            verify(aggregator).pollOnce("spaceflight", Map.of("search", "nasa"));
            verifyNoMoreInteractions(aggregator);
        } finally {
            release.countDown();
            service.close();
        }
    }

    @Test
    void retriesAfterAnErrorAndKeepsOldResultsUntilTheFirstSuccessfulPoll() throws Exception {
        AggregatorService aggregator = mock(AggregatorService.class);
        CountDownLatch failed = new CountDownLatch(1);
        CountDownLatch retry = new CountDownLatch(1);
        CountDownLatch permitRetry = new CountDownLatch(1);
        when(aggregator.pollOnce(eq("spaceflight"), anyMap()))
                .thenAnswer(call -> {
                    failed.countDown();
                    throw new IOException("temporary failure");
                })
                .thenAnswer(call -> {
                    retry.countDown();
                    if (!permitRetry.await(8, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("The retry was not released");
                    }
                    return List.of(record());
                });
        Path file = directory.resolve("results.json");
        new JsonStorage(new ObjectMapper()).save(List.of(new CommonModel("old", "example", 1, Map.of())),
                file.toString(), false);
        PollingService service = service(aggregator, new PollingScheduler(() -> new ScheduledThreadPoolExecutor(1)));
        try {
            service.start(new StartPollingRequest(1, 1, null, Mode.CREATE, List.of("spaceflight"),
                    Map.of("spaceflight", List.of(Map.of("search", "new")))));
            assertThat(failed.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(service.readData(null)).extracting(CommonModel::getSource).containsExactly("old");
            assertThat(retry.await(5, TimeUnit.SECONDS)).isTrue();
            permitRetry.countDown();
            service.stop();
            assertThat(service.readData(null)).extracting(CommonModel::getSource).containsExactly("spaceflight");
        } finally {
            permitRetry.countDown();
            service.close();
        }
    }

    private PollingService service(AggregatorService aggregator, PollingScheduler scheduler) {
        var props = new PollingProperties(new PollingProperties.Polling(1, 120, Mode.APPEND),
                new PollingProperties.Storage(Format.JSON, directory.resolve("results.json").toString()),
                Map.of("spaceflight", new PollingProperties.Source(URI.create("https://example.invalid"),
                        List.of(Map.of("search", "nasa"), Map.of("search", "spacex")))));
        var results = new ResultsService(Map.of(Format.JSON, new JsonStorage(new ObjectMapper())));
        return new PollingService(props, aggregator, results, scheduler);
    }

    private static CommonModel record() {
        return new CommonModel("spaceflight", "news", 1, Map.of("title", "Example"));
    }
}
