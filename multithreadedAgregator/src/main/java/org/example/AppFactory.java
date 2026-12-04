package org.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.example.http.HttpClientWrapper;
import org.example.service.AggregatorService;
import org.example.source.ApiSource;
import org.example.source.EarthquakeApi;
import org.example.source.JobOpeningsApi;
import org.example.source.SpaceflightNewsApi;
import org.example.storage.CsvStorage;
import org.example.storage.JsonStorage;
import org.example.storage.Storage;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public class AppFactory {
    public static AggregatorService createAggregatorService(ObjectMapper mapper) {
        HttpClientWrapper httpClient = new HttpClientWrapper();

        List<ApiSource> sourceList = List.of(
                new EarthquakeApi(
                        httpClient, mapper,
                        "https://earthquake.usgs.gov/fdsnws/event/1/query",
                        Map.of("format", "geojson", "limit", "5", "minmagnitude", "2.5")
                ),
                new SpaceflightNewsApi(
                        httpClient, mapper,
                        "https://api.spaceflightnewsapi.net/v4/articles/",
                        Map.of("limit", "5", "search", "spacex")
                ),
                new JobOpeningsApi(
                        httpClient, mapper,
                        "https://remotive.com/api/remote-jobs",
                        Map.of("limit", "5")
                )
        );

        Map<String, ApiSource> sourceRegistry = sourceList.stream()
                .collect(Collectors.toMap(ApiSource::getSourceName, Function.identity()));

        Map<String, Storage> storageRegistry = Map.of(
                "json", new JsonStorage(mapper),
                "csv", new CsvStorage(mapper)
        );

        return new AggregatorService(sourceRegistry, storageRegistry);
    }

    public static ObjectMapper createObjectMapper() {
        return new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    }
}