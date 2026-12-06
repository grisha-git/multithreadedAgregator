package org.example.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;
import org.example.model.CommonModel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SpaceflightNewsApi extends AbstractApiSource {
    public SpaceflightNewsApi(HttpClientWrapper httpClient, ObjectMapper objectMapper,
                              String baseUrl, Map<String, String> defaultParams) {
        super(httpClient, objectMapper, baseUrl, defaultParams);
    }

    @Override
    public String getSourceName() {
        return "spaceflight";
    }

    @Override
    public List<CommonModel> fetchData(Map<String, String> customParams) throws IOException {
        JsonNode rootNode = fetchRootNode(customParams);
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