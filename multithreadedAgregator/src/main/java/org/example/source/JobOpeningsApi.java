package org.example.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;
import org.example.model.CommonModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JobOpeningsApi implements ApiSource {
    private final HttpClientWrapper httpClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final Map<String, String> defaultParams;

    public JobOpeningsApi(HttpClientWrapper httpClient, ObjectMapper objectMapper,
                          String baseUrl, Map<String, String> defaultParams) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.defaultParams = defaultParams;
    }

    @Override
    public String getSourceName() {
        return "remotive";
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
        JsonNode jobsArray = rootNode.path("jobs");

        List<CommonModel> records = new ArrayList<>();
        if (jobsArray.isArray()) {
            for (JsonNode jobNode : jobsArray) {
                Map<String, Object> dataMap = new HashMap<>();
                dataMap.put("title", jobNode.path("title").asText());
                dataMap.put("company", jobNode.path("company_name").asText());
                dataMap.put("category", jobNode.path("category").asText());
                dataMap.put("job_type", jobNode.path("job_type").asText());
                dataMap.put("location", jobNode.path("candidate_required_location").asText());
                dataMap.put("salary", jobNode.path("salary").asText());
                dataMap.put("publication_date", jobNode.path("publication_date").asText());

                List<String> tags = new ArrayList<>();
                JsonNode tagsNode = jobNode.path("tags");
                if (tagsNode.isArray()) {
                    for (JsonNode tag : tagsNode) {
                        tags.add(tag.asText());
                    }
                }
                dataMap.put("tags", tags);

                records.add(new CommonModel(
                        getSourceName(),
                        "job",
                        System.currentTimeMillis(),
                        dataMap
                ));
            }
        }
        return records;
    }
}