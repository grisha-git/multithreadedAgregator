package org.example.polling;

import org.example.config.PollingProperties.Format;
import org.example.config.PollingProperties.Mode;

import java.util.List;

public record PollingStatus(State state, boolean running, List<String> sources, int n, int t, Format format, Mode mode) {
    public enum State {
        STOPPED, RUNNING, STOPPING
    }
}
