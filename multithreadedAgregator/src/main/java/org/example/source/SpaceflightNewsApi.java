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
    protected List<CommonModel> fetchRecords(Map<String, String> requestParams) throws IOException {
        JsonNode articles = fetchArray(requestParams, "results");

        List<CommonModel> records = new ArrayList<>();
        for (JsonNode article : articles) {
            JsonNode id = article.path("id");
            if (!id.isIntegralNumber() || !id.canConvertToInt()) {
                throw invalidResponse("поле 'id' статьи должно быть целым числом");
            }

            Map<String, Object> dataMap = new HashMap<>();
            dataMap.put("id", id.intValue());
            dataMap.put("title", requireText(article, "title"));
            dataMap.put("news_site", article.path("news_site").textValue());
            dataMap.put("url", article.path("url").textValue());
            dataMap.put("published_at", article.path("published_at").textValue());

            List<String> authors = new ArrayList<>();
            JsonNode authorsNode = article.path("authors");
            if (authorsNode.isArray()) {
                for (JsonNode author : authorsNode) {
                    String name = author.path("name").textValue();
                    if (name != null && !name.isBlank()) {
                        authors.add(name);
                    }
                }
            }
            dataMap.put("authors", authors);

            records.add(new CommonModel(getSourceName(), "news", System.currentTimeMillis(), dataMap));
        }
        return records;
    }
}
