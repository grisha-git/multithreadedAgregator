package org.example.polling;

import org.example.config.PollingProperties.Format;
import org.example.config.PollingProperties.Mode;

import java.nio.file.Path;
import java.util.List;

public record PollingSettings(int n, int t, Format format, Mode mode, Path file, List<PollingTask> tasks) {
    public PollingSettings {
        tasks = List.copyOf(tasks);
    }
}
