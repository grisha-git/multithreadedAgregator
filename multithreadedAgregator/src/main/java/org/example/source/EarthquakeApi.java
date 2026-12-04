package org.example.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;
import org.example.model.CommonModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class EarthquakeApi implements ApiSource {
    private final HttpClientWrapper httpClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final Map<String, String> defaultParams;

    public EarthquakeApi(HttpClientWrapper httpClient, ObjectMapper objectMapper,
                         String baseUrl, Map<String, String> defaultParams) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.defaultParams = defaultParams;
    }

    @Override
    public String getSourceName() {
        return "earthquake";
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
        JsonNode featuresArray = rootNode.path("features"); //в случае null path вернет пустой объект

        List<CommonModel> records = new ArrayList<>();
        if (featuresArray.isArray()) {
            for (JsonNode feature : featuresArray) {
                JsonNode props = feature.path("properties");
                JsonNode coords = feature.path("geometry").path("coordinates");

                Map<String, Object> dataMap = new HashMap<>();
                dataMap.put("id", feature.path("id").asText());
                dataMap.put("title", props.path("title").asText());
                dataMap.put("place", props.path("place").asText());
                dataMap.put("magnitude", props.path("mag").asDouble());
                dataMap.put("event_time", props.path("time").asLong());
                dataMap.put("tsunami", props.path("tsunami").asInt()); //флаг угрозы 0 или 1

                if (coords.isArray() && coords.size() >= 3) {
                    Map<String, Double> location = new HashMap<>();
                    location.put("longitude", coords.get(0).asDouble()); //долгота
                    location.put("latitude", coords.get(1).asDouble()); //широта
                    location.put("depth_km", coords.get(2).asDouble()); //глубина очага
                    dataMap.put("coordinates", location);
                }

                records.add(new CommonModel(
                        getSourceName(),
                        "earthquake",
                        System.currentTimeMillis(),
                        dataMap
                ));
            }
        }
        return records;
    }
}