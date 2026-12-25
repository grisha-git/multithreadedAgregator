package org.example.polling;

import java.util.Map;

public record PollingTask(String source, Map<String, String> params) {
    public PollingTask {
        params = Map.copyOf(params);
    }
}
