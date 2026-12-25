package org.example.config;

import org.example.Main;
import org.example.http.HttpClientWrapper;
import org.example.service.AggregatorService;
import org.example.source.ApiSource;
import org.example.storage.Storage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = Main.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "aggregator.polling.log-file=target/polling-test.log")
class AppConfigurationTest {
    @Autowired
    private PollingProperties properties;

    @Autowired
    private List<ApiSource> sources;

    @Autowired
    private List<Storage> storages;

    @Autowired
    private AggregatorService aggregator;

    @MockBean
    private HttpClientWrapper httpClient;

    @Test
    void loadsDefaultsAndWiresSourcesAndStorages() {
        assertThat(properties.polling()).isEqualTo(new PollingProperties.Polling(3, 120, PollingProperties.Mode.APPEND));
        assertThat(properties.storage()).isEqualTo(new PollingProperties.Storage(
                PollingProperties.Format.JSON, "output/results.json"));
        assertThat(properties.sources()).containsOnlyKeys("earthquake", "spaceflight", "remotive");
        assertThat(properties.sources().values()).allSatisfy(source -> assertThat(source.paramSets()).hasSize(2));
        assertThat(sources).extracting(ApiSource::getSourceName)
                .containsExactlyInAnyOrder("earthquake", "spaceflight", "remotive");
        assertThat(storages).hasSize(2);
    }

    @Test
    void usesConfiguredUrlAndOnlyTheParametersForTheSelectedQuery(@TempDir Path directory) throws Exception {
        PollingProperties.Source source = properties.source("earthquake");
        String baseUrl = source.baseUrl().toString();
        Map<String, String> params = source.paramSets().get(1);
        when(httpClient.get(startsWith(baseUrl + "?"))).thenReturn(Optional.of("{\"features\":[]}"));

        String output = directory.resolve("results.json").toString();
        assertThat(aggregator.aggregateAndSave(List.of("earthquake"), params, "json", output, false)).isEmpty();

        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        verify(httpClient).get(url.capture());
        assertThat(url.getValue()).startsWith(baseUrl + "?");
        assertThat(url.getValue().substring(baseUrl.length() + 1).split("&"))
                .containsExactlyInAnyOrder("format=geojson", "limit=5", "minmagnitude=4.5");
        assertThat(Path.of(output)).hasContent("[]");
    }
}
