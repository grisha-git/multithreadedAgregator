package org.example.polling;

import jakarta.annotation.PreDestroy;
import org.example.config.PollingProperties;
import org.example.config.PollingProperties.Format;
import org.example.config.PollingProperties.Mode;
import org.example.model.CommonModel;
import org.example.service.AggregatorService;
import org.example.service.ResultsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PollingService {
    private static final Logger LOGGER = LoggerFactory.getLogger(PollingService.class);
    private static final StartPollingRequest DEFAULT_REQUEST = new StartPollingRequest(null, null, null, null, null, null);

    private final PollingProperties properties;
    private final AggregatorService aggregator;
    private final ResultsService results;
    private final PollingScheduler scheduler;
    private PollingSettings lastSettings;
    private PollingScheduler.Run active;
    private boolean closing;

    public PollingService(PollingProperties properties, AggregatorService aggregator, ResultsService results,
                          PollingScheduler scheduler) {
        this.properties = properties;
        this.aggregator = aggregator;
        this.results = results;
        this.scheduler = scheduler;
        lastSettings = resolveSettings(DEFAULT_REQUEST);
    }

    public synchronized PollingStatus start(StartPollingRequest request) {
        if (closing || active != null) {
            throw new PollingConflictException("Polling is already running or stopping");
        }
        PollingSettings settings = resolveSettings(request == null ? DEFAULT_REQUEST : request);
        ResultsService.Writer writer = results.openWriter(settings.format(), settings.file(), settings.mode());
        active = scheduler.start(settings.n(), Duration.ofSeconds(settings.t()),
                settings.tasks(), task -> pollAndSave(task, writer));
        lastSettings = settings;
        return status();
    }

    public PollingStatus stop() {
        PollingScheduler.Run stopping;
        PollingSettings stoppingSettings;
        synchronized (this) {
            if (active == null) {
                return status();
            }
            stopping = active;
            stoppingSettings = lastSettings;
            stopping.stop();
        }

        // Workers may still hold the file lock while saving their final results.
        stopping.awaitStop();
        synchronized (this) {
            if (active == stopping) {
                active = null;
            }
        }
        return toStatus(PollingStatus.State.STOPPED, stoppingSettings);
    }

    public synchronized PollingStatus status() {
        PollingStatus.State state;
        if (active == null) {
            state = PollingStatus.State.STOPPED;
        } else if (active.isStopping()) {
            state = PollingStatus.State.STOPPING;
        } else {
            state = PollingStatus.State.RUNNING;
        }
        return toStatus(state, lastSettings);
    }

    public List<CommonModel> readData(String source) throws IOException {
        if (source != null && !properties.sources().containsKey(source.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Unknown API: " + source);
        }
        PollingSettings snapshot;
        synchronized (this) {
            snapshot = lastSettings;
        }
        return results.read(snapshot.format(), snapshot.file(), source);
    }

    @PreDestroy
    public void close() {
        synchronized (this) {
            closing = true;
        }
        stop();
    }

    private void pollAndSave(PollingTask task, ResultsService.Writer writer) {
        try {
            writer.save(aggregator.pollOnce(task.source(), task.params()));
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Polling task for {} ended with an error: {}", task.source(), e.toString());
        }
    }

    private PollingSettings resolveSettings(StartPollingRequest request) {
        int n = request.n() == null ? properties.polling().maxConcurrentTasks() : request.n();
        int t = request.t() == null ? properties.polling().intervalSeconds() : request.t();
        if (n < 1 || t < 1) {
            throw new IllegalArgumentException("n and t must be positive integers");
        }
        Format format = request.format() == null ? properties.storage().defaultFormat() : request.format();
        Mode mode = request.mode() == null ? properties.polling().defaultMode() : request.mode();
        List<String> selected = request.sources() == null ? properties.sources().keySet().stream().sorted().toList()
                : request.sources();
        if (selected.isEmpty() || selected.stream().anyMatch(name -> name == null || !properties.sources().containsKey(name))
                || new HashSet<>(selected).size() != selected.size()) {
            throw new IllegalArgumentException("sources must contain distinct registered APIs");
        }
        Map<String, List<Map<String, String>>> overrides = request.params() == null ? Map.of() : request.params();
        if (overrides.keySet().stream().anyMatch(name -> name == null || !selected.contains(name))) {
            throw new IllegalArgumentException("params may only name selected APIs");
        }

        List<PollingTask> tasks = new ArrayList<>();
        for (String name : selected) {
            List<Map<String, String>> sets = overrides.getOrDefault(name, properties.source(name).paramSets());
            if (sets == null || sets.isEmpty() || new HashSet<>(sets).size() != sets.size()) {
                throw new IllegalArgumentException("params for " + name + " must contain distinct parameter sets");
            }
            for (Map<String, String> params : sets) {
                if (params == null || params.entrySet().stream().anyMatch(entry ->
                        entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null)) {
                    throw new IllegalArgumentException("Invalid query parameters for " + name);
                }
                tasks.add(new PollingTask(name, params));
            }
        }
        return new PollingSettings(n, t, format, mode, outputPath(format), tasks);
    }

    private Path outputPath(Format format) {
        Path configured = Path.of(properties.storage().filePath());
        if (format == properties.storage().defaultFormat()) {
            return configured;
        }
        String name = configured.getFileName().toString();
        String basename = name.replaceFirst("(?i)\\.(json|csv)$", "");
        return configured.resolveSibling(basename + "." + format.name().toLowerCase(Locale.ROOT));
    }

    private PollingStatus toStatus(PollingStatus.State state, PollingSettings settings) {
        List<String> sources = state == PollingStatus.State.STOPPED ? List.of()
                : settings.tasks().stream().map(PollingTask::source).distinct().toList();
        return new PollingStatus(state, state == PollingStatus.State.RUNNING, sources, settings.n(), settings.t(),
                settings.format(), settings.mode());
    }

    public static final class PollingConflictException extends IllegalStateException {
        private PollingConflictException(String message) {
            super(message);
        }
    }
}
