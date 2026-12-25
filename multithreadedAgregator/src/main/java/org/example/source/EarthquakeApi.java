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

public class EarthquakeApi extends AbstractApiSource {
    public EarthquakeApi(HttpClientWrapper httpClient, ObjectMapper objectMapper,
                         String baseUrl, Map<String, String> defaultParams) {
        super(httpClient, objectMapper, baseUrl, defaultParams);
    }

    @Override
    public String getSourceName() {
        return "earthquake";
    }

    @Override
    protected List<CommonModel> fetchRecords(Map<String, String> requestParams) throws IOException {
        JsonNode features = fetchArray(requestParams, "features");

        List<CommonModel> records = new ArrayList<>();
        for (JsonNode feature : features) {
            JsonNode props = feature.path("properties");
            if (!props.isObject()) {
                throw invalidResponse("поле 'properties' должно быть объектом");
            }

            Map<String, Object> dataMap = new HashMap<>();
            dataMap.put("id", requireText(feature, "id"));
            dataMap.put("title", props.path("title").textValue());
            dataMap.put("place", props.path("place").textValue());

            JsonNode magnitude = props.path("mag");
            JsonNode time = props.path("time");
            JsonNode tsunami = props.path("tsunami");
            dataMap.put("magnitude", magnitude.isNumber() ? magnitude.doubleValue() : null);
            dataMap.put("event_time", time.isIntegralNumber() && time.canConvertToLong() ? time.longValue() : null);
            dataMap.put("tsunami", tsunami.isIntegralNumber() && tsunami.canConvertToInt() ? tsunami.intValue() : null);

            JsonNode coords = feature.path("geometry").path("coordinates");
            if (coords.isArray() && coords.size() >= 3
                    && coords.get(0).isNumber() && coords.get(1).isNumber() && coords.get(2).isNumber()) {
                dataMap.put("coordinates", Map.of(
                        "longitude", coords.get(0).doubleValue(),
                        "latitude", coords.get(1).doubleValue(),
                        "depth_km", coords.get(2).doubleValue()
                ));
            }

            records.add(new CommonModel(getSourceName(), "earthquake", System.currentTimeMillis(), dataMap));
        }
        return records;
    }
}
