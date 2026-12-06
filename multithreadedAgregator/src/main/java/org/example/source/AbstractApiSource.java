package org.example.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public abstract class AbstractApiSource implements ApiSource {
    protected final HttpClientWrapper httpClient;
    protected final ObjectMapper objectMapper;
    protected final String baseUrl;
    protected final Map<String, String> defaultParams;

    protected AbstractApiSource(HttpClientWrapper httpClient,
                                ObjectMapper objectMapper,
                                String baseUrl,
                                Map<String, String> defaultParams) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.defaultParams = defaultParams;
    }

    protected JsonNode fetchRootNode(Map<String, String> customParams) throws IOException {
        Map<String, String> finalParams = new HashMap<>(defaultParams);
        if (customParams != null) {
            finalParams.putAll(customParams);
        }

        String fullUrl = HttpClientWrapper.buildUrl(baseUrl, finalParams);
        String jsonResponse = httpClient.get(fullUrl);
        return objectMapper.readTree(jsonResponse);
    }
}