package org.example.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.config.PollingProperties.Format;
import org.example.config.PollingProperties.Mode;
import org.example.model.CommonModel;
import org.example.storage.CsvStorage;
import org.example.storage.JsonStorage;
import org.example.storage.Storage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class ResultsServiceTest {
    @TempDir
    private Path directory;

    private final ObjectMapper mapper = new ObjectMapper();
    private final ResultsService results = new ResultsService(Map.of(
            Format.JSON, new JsonStorage(mapper), Format.CSV, new CsvStorage(mapper)));

    @ParameterizedTest
    @EnumSource(Format.class)
    void createReplacesOnlyTheFirstBatchAndSupportsEmptyResults(Format format) throws IOException {
        Path file = directory.resolve("output/results");
        results.openWriter(format, file, Mode.APPEND).save(List.of(record("old")));
        ResultsService.Writer writer = results.openWriter(format, file, Mode.CREATE);
        writer.save(List.of());
        assertThat(file).exists();
        assertThat(results.read(format, file, null)).isEmpty();

        writer.save(List.of(record("earthquake")));
        writer.save(List.of(record("spaceflight")));
        assertThat(results.read(format, file, null)).extracting(CommonModel::getSource)
                .containsExactly("earthquake", "spaceflight");
        assertThat(results.read(format, file, "SPACEFLIGHT")).extracting(CommonModel::getSource)
                .containsExactly("spaceflight");
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    void appendKeepsExistingRowsAndIgnoresEmptyBatches(Format format) throws IOException {
        Path file = directory.resolve("results");
        ResultsService.Writer writer = results.openWriter(format, file, Mode.APPEND);
        writer.save(List.of());
        assertThat(file).doesNotExist();
        assertThat(results.read(format, file, null)).isEmpty();

        writer.save(List.of(record("old")));
        results.openWriter(format, file, Mode.APPEND).save(List.of(record("new")));
        assertThat(results.read(format, file, null)).extracting(CommonModel::getSource).containsExactly("old", "new");
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    void keepsBothBatchesWhenTwoThreadsWriteToTheSameFile(Format format) throws Exception {
        Path file = directory.resolve("results");
        ResultsService.Writer writer = results.openWriter(format, file, Mode.CREATE);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> saveAfterSignal(writer, "earthquake", ready, start));
            var second = pool.submit(() -> saveAfterSignal(writer, "spaceflight", ready, start));
            try {
                assertThat(ready.await(3, TimeUnit.SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            first.get(3, TimeUnit.SECONDS);
            second.get(3, TimeUnit.SECONDS);
        }
        assertThat(results.read(format, file, null)).extracting(CommonModel::getSource)
                .containsExactlyInAnyOrder("earthquake", "spaceflight");
    }

    @Test
    void preservesPublishedFileIfWritingTheNextBatchFails() throws IOException {
        Path file = directory.resolve("results.json");
        Files.writeString(file, "old");
        Storage failing = mock(Storage.class);
        doAnswer(invocation -> {
            Files.writeString(Path.of(invocation.getArgument(1, String.class)), "partial");
            throw new IOException("failed to write batch");
        }).when(failing).save(anyList(), anyString(), eq(false));

        var writer = new ResultsService(Map.of(Format.JSON, failing)).openWriter(Format.JSON, file, Mode.CREATE);
        assertThatThrownBy(() -> writer.save(List.of(record("new")))).hasMessage("failed to write batch");
        assertThat(file).hasContent("old");
    }

    private Void saveAfterSignal(ResultsService.Writer writer, String source, CountDownLatch ready,
                                 CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(3, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Start signal was not released");
        }
        writer.save(List.of(record(source)));
        return null;
    }

    private CommonModel record(String source) {
        return new CommonModel(source, "example", 1L, Map.of("value", List.of("test")));
    }
}
