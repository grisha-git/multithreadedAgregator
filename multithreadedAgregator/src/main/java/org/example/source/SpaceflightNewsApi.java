package org.example.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;
import org.example.model.CommonModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SpaceflightNewsApi implements ApiSource {
    private final HttpClientWrapper httpClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final Map<String, String> defaultParams;

    public SpaceflightNewsApi(HttpClientWrapper httpClient, ObjectMapper objectMapper,
                              String baseUrl, Map<String, String> defaultParams) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.defaultParams = defaultParams;
    }

    @Override
    public String getSourceName() {
        return "spaceflight";
    }

    @Override
    public List<CommonModel> fetchData(Map<String, String> customParams) throws Exception {
        Map<String, String> finalParams = new HashMap<>(defaultParams);
        if (customParams != null) {
            finalParams.putAll(customParams);
        }

        String fullUrl = HttpClientWrapper.buildUrl(baseUrl, finalParams);
        String jsonResponse = httpClient.get(fullUrl);
        JsonNode rootNode = objectMapper.readTree(jsonResponse);
        JsonNode resultsArray = rootNode.path("results");

        List<CommonModel> records = new ArrayList<>();
        if (resultsArray.isArray()) {
            for (JsonNode article : resultsArray) {
                Map<String, Object> dataMap = new HashMap<>();
                dataMap.put("id", article.path("id").asInt());
                dataMap.put("title", article.path("title").asText());
                dataMap.put("news_site", article.path("news_site").asText());
                dataMap.put("url", article.path("url").asText());
                dataMap.put("published_at", article.path("published_at").asText());

                List<String> authors = new ArrayList<>();
                JsonNode authorsNode = article.path("authors");
                if (authorsNode.isArray()) {
                    for (JsonNode author : authorsNode) {
                        authors.add(author.path("name").asText());
                    }
                }
                dataMap.put("authors", authors);

                records.add(new CommonModel(
                        getSourceName(),
                        "news",
                        System.currentTimeMillis(),
                        dataMap
                ));
            }
        }
        return records;
    }
}