package org.example.source;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;
import org.example.model.CommonModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public abstract class AbstractApiSource implements ApiSource {
    private static final Logger POLLING_LOGGER = LoggerFactory.getLogger("POLLING_LOGGER");
    private final HttpClientWrapper httpClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final Map<String, String> defaultParams;

    protected AbstractApiSource(HttpClientWrapper httpClient,
                                ObjectMapper objectMapper,
                                String baseUrl,
                                Map<String, String> defaultParams) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.defaultParams = Map.copyOf(defaultParams);
    }

    @Override
    public final List<CommonModel> fetchData(Map<String, String> customParams) throws IOException {
        Map<String, String> requestParams = new TreeMap<>(defaultParams);
        if (customParams != null) {
            requestParams.putAll(customParams);
        }

        String sourceName = getSourceName();
        String loggedParams = singleLine(requestParams.toString());
        POLLING_LOGGER.info("[START] {} params={}", sourceName, loggedParams);
        try {
            List<CommonModel> records = fetchRecords(requestParams);
            POLLING_LOGGER.info("[END] {} params={} OK records={}", sourceName, loggedParams, records.size());
            return records;
        } catch (HttpTimeoutException e) {
            POLLING_LOGGER.warn("[END] {} params={} TIMEOUT", sourceName, loggedParams);
            throw e;
        } catch (IOException | RuntimeException e) {
            POLLING_LOGGER.warn("[END] {} params={} ERROR {}", sourceName, loggedParams, singleLine(e.toString()));
            throw e;
        }
    }

    protected abstract List<CommonModel> fetchRecords(Map<String, String> requestParams) throws IOException;

    protected JsonNode fetchArray(Map<String, String> requestParams, String field) throws IOException {
        String fullUrl = HttpClientWrapper.buildUrl(baseUrl, requestParams);
        Optional<String> jsonResponse = httpClient.get(fullUrl);
        if (jsonResponse.isEmpty()) {
            return objectMapper.createArrayNode();
        }

        JsonNode root = objectMapper.reader()
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .readTree(jsonResponse.get());
        JsonNode records = root == null ? null : root.get(field);
        if (records == null || !records.isArray()) {
            throw invalidResponse("поле '" + field + "' должно быть массивом");
        }
        return records;
    }

    protected String requireText(JsonNode record, String field) throws IOException {
        String value = record.path(field).textValue();
        if (value == null || value.isBlank()) {
            throw invalidResponse("поле '" + field + "' должно содержать непустой текст");
        }
        return value;
    }

    protected IOException invalidResponse(String reason) {
        return new IOException("Некорректный ответ " + getSourceName() + ": " + reason);
    }

    private static String singleLine(String value) {
        return value.replace("\r", "\\r").replace("\n", "\\n");
    }
}
