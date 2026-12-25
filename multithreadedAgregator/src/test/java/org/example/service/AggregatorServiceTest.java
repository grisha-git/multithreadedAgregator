package org.example.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.example.Main;
import org.example.config.PollingProperties;
import org.example.http.HttpClientWrapper;
import org.example.model.CommonModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = Main.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "aggregator.polling.log-file=target/polling-test.log")
class AggregatorServiceTest {
    private static final Map<String, String> PARAMS = Map.of("minmagnitude", "4.5", "limit", "2");
    private static final String LOGGED_PARAMS = "earthquake params={format=geojson, limit=2, minmagnitude=4.5}";

    @Autowired
    private AggregatorService aggregator;

    @Autowired
    private PollingProperties properties;

    @MockBean
    private HttpClientWrapper httpClient;

    private final Logger pollingLogger = (Logger) LoggerFactory.getLogger("POLLING_LOGGER");
    private final ListAppender<ILoggingEvent> capturedLog = new ListAppender<>();

    @BeforeEach
    void capturePollingLog() {
        capturedLog.start();
        pollingLogger.addAppender(capturedLog);
    }

    @AfterEach
    void detachPollingLog() {
        pollingLogger.detachAppender(capturedLog);
        capturedLog.stop();
    }

    @Test
    void fetchesOneSourceWithItsParametersAndLogsBeforeAndAfterRequest() throws IOException {
        when(httpClient.get(requestUrl())).thenAnswer(call -> {
            assertThat(messages()).containsExactly("[START] " + LOGGED_PARAMS);
            return Optional.of("""
                    {"features":[{"id":"event-1","properties":{"title":"Example","mag":4.7}}]}
                    """);
        });

        List<CommonModel> records = aggregator.pollOnce("earthquake", PARAMS);

        assertThat(records).singleElement().satisfies(record -> {
            assertThat(record.getSource()).isEqualTo("earthquake");
            assertThat(record.getData()).containsEntry("id", "event-1").containsEntry("magnitude", 4.7);
        });
        verify(httpClient).get(requestUrl());
        verifyNoMoreInteractions(httpClient);
        assertThat(messages()).containsExactly("[START] " + LOGGED_PARAMS, "[END] " + LOGGED_PARAMS + " OK records=1");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void treatsAnEmptyArrayAndHttp204AsSuccessful(boolean noContent) throws IOException {
        Optional<String> response = noContent ? Optional.empty() : Optional.of("{\"features\":[]}");
        when(httpClient.get(requestUrl())).thenReturn(response);

        assertThat(aggregator.pollOnce("earthquake", PARAMS)).isEmpty();

        assertThat(messages()).containsExactly("[START] " + LOGGED_PARAMS, "[END] " + LOGGED_PARAMS + " OK records=0");
    }

    @Test
    void logsMalformedResponseAndPropagatesError() throws IOException {
        when(httpClient.get(requestUrl())).thenReturn(Optional.of("{\"features\":{}}"));

        assertThatThrownBy(() -> aggregator.pollOnce("earthquake", PARAMS))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("features");

        assertThat(messages()).hasSize(2);
        assertThat(messages().getFirst()).isEqualTo("[START] " + LOGGED_PARAMS);
        assertThat(messages().getLast()).startsWith("[END] " + LOGGED_PARAMS + " ERROR ");
    }

    @Test
    void logsNetworkErrorAsASingleLineAndPropagatesIt() throws IOException {
        IOException failure = new IOException("request failed\nsecond line");
        when(httpClient.get(requestUrl())).thenThrow(failure);

        assertThatThrownBy(() -> aggregator.pollOnce("earthquake", PARAMS)).isSameAs(failure);

        assertThat(messages()).containsExactly(
                "[START] " + LOGGED_PARAMS,
                "[END] " + LOGGED_PARAMS + " ERROR java.io.IOException: request failed\\nsecond line");
    }

    @Test
    void distinguishesTimeoutFromOtherErrors() throws IOException {
        HttpTimeoutException timeout = new HttpTimeoutException("request timed out");
        when(httpClient.get(requestUrl())).thenThrow(timeout);

        assertThatThrownBy(() -> aggregator.pollOnce("earthquake", PARAMS)).isSameAs(timeout);

        assertThat(messages()).containsExactly("[START] " + LOGGED_PARAMS, "[END] " + LOGGED_PARAMS + " TIMEOUT");
    }

    @Test
    void rejectsUnknownSourceBeforeSendingARequest() {
        assertThatThrownBy(() -> aggregator.pollOnce("unknown", PARAMS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown API: unknown");

        verifyNoInteractions(httpClient);
        assertThat(messages()).isEmpty();
    }

    private String requestUrl() {
        return properties.source("earthquake").baseUrl() + "?format=geojson&limit=2&minmagnitude=4.5";
    }

    private List<String> messages() {
        return capturedLog.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }
}
