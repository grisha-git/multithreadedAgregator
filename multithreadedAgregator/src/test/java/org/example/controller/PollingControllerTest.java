package org.example.controller;

import org.example.Main;
import org.example.http.HttpClientWrapper;
import org.example.polling.PollingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = Main.class, properties = {
        "aggregator.storage.file-path=target/rest-tests/results.json",
        "aggregator.polling.log-file=target/rest-tests/polling.log"
})
@AutoConfigureMockMvc
class PollingControllerTest {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private PollingService polling;

    @MockBean
    private HttpClientWrapper httpClient;

    @BeforeEach
    void deletePreviousResults() throws Exception {
        Files.deleteIfExists(Path.of("target/rest-tests/results.json"));
        Files.deleteIfExists(Path.of("target/rest-tests/results.csv"));
    }

    @AfterEach
    void stopPolling() {
        polling.stop();
    }

    @Test
    void startsWithDefaultsStopsAndReturnsResultsFromEveryConfiguredTask() throws Exception {
        CountDownLatch requests = fakeResponses(6);
        mvc.perform(get("/polling/status")).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("STOPPED"));
        mvc.perform(get("/data")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/polling/start"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.n").value(3))
                .andExpect(jsonPath("$.t").value(120))
                .andExpect(jsonPath("$.sources.length()").value(3));
        mvc.perform(post("/polling/start")).andExpect(status().isConflict());
        assertThat(requests.await(5, TimeUnit.SECONDS)).isTrue();

        mvc.perform(post("/polling/stop")).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("STOPPED"));
        mvc.perform(get("/data")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(6));
        mvc.perform(get("/data").param("source", "earthquake"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].data.id").value("eq-1"));
        mvc.perform(get("/data").param("source", "unknown")).andExpect(status().isBadRequest());
        mvc.perform(post("/polling/stop")).andExpect(status().isOk());
    }

    @Test
    void replacesOnlyTheSpecifiedSourcesParametersAndReadsCsvThroughTheSameEndpoint() throws Exception {
        CountDownLatch requests = fakeResponses(3);
        mvc.perform(post("/polling/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"n":1,"t":90,"format":"csv","mode":"create",
                                "sources":["earthquake","spaceflight"],
                                "params":{"earthquake":[{"limit":"1","minmagnitude":"6.1"}]}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.format").value("CSV"))
                .andExpect(jsonPath("$.sources.length()").value(2));
        assertThat(requests.await(5, TimeUnit.SECONDS)).isTrue();
        mvc.perform(post("/polling/stop")).andExpect(status().isOk());
        mvc.perform(get("/data").param("source", "spaceflight"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].data.title").value("Launch"));
        assertThat(Path.of("target/rest-tests/results.csv")).exists();

        ArgumentCaptor<String> urls = ArgumentCaptor.forClass(String.class);
        verify(httpClient, times(3)).get(urls.capture());
        assertThat(urls.getAllValues()).anyMatch(url -> url.contains("limit=1&minmagnitude=6.1"));
        assertThat(urls.getAllValues()).anyMatch(url -> url.endsWith("limit=5&search=spacex"));
        assertThat(urls.getAllValues()).anyMatch(url -> url.endsWith("limit=5&search=nasa"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"n\":0}",
            "{\"n\":1.5}",
            "{\"t\":-1}",
            "{\"format\":\"xml\"}",
            "{\"mode\":\"overwrite\"}",
            "{\"sources\":[\"unknown\"]}",
            "{\"sources\":[null]}",
            "{\"sources\":[]}",
            "{\"sources\":[\"earthquake\",\"earthquake\"]}",
            "{\"sources\":[\"spaceflight\"],\"params\":{\"earthquake\":[{}]}}",
            "{\"params\":{\"earthquake\":[]}}",
            "{\"params\":{\"earthquake\":[{\"limit\":null}]}}",
            "{\"params\":{\"earthquake\":[{\"limit\":\"1\"},{\"limit\":\"1\"}]}}",
            "{\"unexpected\":true}",
            "{"
    })
    void rejectsInvalidStartsWithoutCallingExternalApis(String body) throws Exception {
        mvc.perform(post("/polling/start").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(httpClient);
    }

    private CountDownLatch fakeResponses(int calls) throws Exception {
        CountDownLatch requests = new CountDownLatch(calls);
        when(httpClient.get(anyString())).thenAnswer(call -> {
            String url = call.getArgument(0, String.class);
            String response;
            if (url.contains("earthquake.usgs.gov")) {
                response = "{\"features\":[{\"id\":\"eq-1\",\"properties\":{\"mag\":6.2}}]}";
            } else if (url.contains("spaceflightnewsapi")) {
                response = "{\"results\":[{\"id\":1,\"title\":\"Launch\",\"authors\":[{\"name\":\"Lee\"}]}]}";
            } else if (url.contains("remotive.com")) {
                response = "{\"jobs\":[{\"title\":\"Engineer\",\"tags\":[\"Java\"]}]}";
            } else {
                throw new AssertionError("Unexpected URL: " + url);
            }
            requests.countDown();
            return Optional.of(response);
        });
        return requests;
    }
}
