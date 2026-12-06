package org.example.service;

import org.example.model.CommonModel;
import org.example.source.ApiSource;
import org.example.storage.Storage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

public class AggregatorService {
    private static final Logger LOGGER = Logger.getLogger(AggregatorService.class.getName());

    private final Map<String, ApiSource> sources;
    private final Map<String, Storage> storages;

    public AggregatorService(Map<String, ApiSource> sources, Map<String, Storage> storages) {
        this.sources = sources;
        this.storages = storages;
    }

    public List<CommonModel> aggregateAndSave(List<String> apiNames,
                                              Map<String, String> queryParams,
                                              String format,
                                              String filename,
                                              boolean append) throws IOException {
        Storage storage = getStorage(format);
        List<CommonModel> allData = new ArrayList<>();

        for (String name : apiNames) {
            ApiSource source = sources.get(name.toLowerCase());
            if (source == null) {
                throw new IllegalArgumentException("Unknown API: " + name + ". Available: " + sources.keySet());
            }
            try {
                allData.addAll(source.fetchData(queryParams));
            } catch (IOException e) {
                LOGGER.warning("Failed to fetch data from '" + name + "': " + e.getMessage());
            }
        }

        if (!allData.isEmpty()) {
            storage.save(allData, filename, append);
        }
        return allData;
    }

    public List<CommonModel> readData(String format, String filename, String sourceFilter) throws IOException {
        Storage storage = getStorage(format);
        List<CommonModel> data = storage.read(filename);

        if (sourceFilter == null || sourceFilter.isBlank()) {
            return data;
        }
        return data.stream()
                .filter(item -> sourceFilter.equalsIgnoreCase(item.getSource()))
                .toList();
    }

    private Storage getStorage(String format) {
        Storage storage = storages.get(format.toLowerCase());
        if (storage == null) {
            throw new IllegalArgumentException("Unsupported format: " + format + ". Available: " + storages.keySet());
        }
        return storage;
    }
}