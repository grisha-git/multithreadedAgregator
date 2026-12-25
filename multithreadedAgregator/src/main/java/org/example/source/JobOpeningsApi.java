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

public class JobOpeningsApi extends AbstractApiSource {
    public JobOpeningsApi(HttpClientWrapper httpClient, ObjectMapper objectMapper,
                          String baseUrl, Map<String, String> defaultParams) {
        super(httpClient, objectMapper, baseUrl, defaultParams);
    }

    @Override
    public String getSourceName() {
        return "remotive";
    }

    @Override
    protected List<CommonModel> fetchRecords(Map<String, String> requestParams) throws IOException {
        JsonNode jobs = fetchArray(requestParams, "jobs");

        List<CommonModel> records = new ArrayList<>();
        for (JsonNode job : jobs) {
            Map<String, Object> dataMap = new HashMap<>();
            dataMap.put("title", requireText(job, "title"));
            dataMap.put("company", job.path("company_name").textValue());
            dataMap.put("category", job.path("category").textValue());
            dataMap.put("job_type", job.path("job_type").textValue());
            dataMap.put("location", job.path("candidate_required_location").textValue());
            dataMap.put("salary", job.path("salary").textValue());
            dataMap.put("publication_date", job.path("publication_date").textValue());

            List<String> tags = new ArrayList<>();
            JsonNode tagsNode = job.path("tags");
            if (tagsNode.isArray()) {
                for (JsonNode tag : tagsNode) {
                    if (tag.isTextual() && !tag.textValue().isBlank()) {
                        tags.add(tag.textValue());
                    }
                }
            }
            dataMap.put("tags", tags);

            records.add(new CommonModel(getSourceName(), "job", System.currentTimeMillis(), dataMap));
        }
        return records;
    }
}
