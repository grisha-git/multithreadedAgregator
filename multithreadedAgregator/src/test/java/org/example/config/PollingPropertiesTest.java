package org.example.config;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class PollingPropertiesTest {
    @Test
    void requiresPositivePollLimitAndInterval() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PollingProperties.Polling(0, 15, PollingProperties.Mode.APPEND));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PollingProperties.Polling(3, 0, PollingProperties.Mode.APPEND));
    }

    @Test
    void requiresTwoDistinctQueryParameterSets() {
        URI url = URI.create("https://example.invalid/articles");
        Map<String, String> params = Map.of("search", "nasa");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PollingProperties.Source(url, List.of(params)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PollingProperties.Source(url, List.of(params, params)));
    }
}
