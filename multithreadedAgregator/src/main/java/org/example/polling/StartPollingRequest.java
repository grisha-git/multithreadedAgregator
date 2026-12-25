package org.example.polling;

import org.example.config.PollingProperties.Format;
import org.example.config.PollingProperties.Mode;

import java.util.List;
import java.util.Map;

public record StartPollingRequest(Integer n, Integer t, Format format, Mode mode, List<String> sources,
                                  Map<String, List<Map<String, String>>> params) {
}
