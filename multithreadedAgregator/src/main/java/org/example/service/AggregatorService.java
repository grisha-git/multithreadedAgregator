package org.example.service;

import org.example.model.CommonModel;
import org.example.source.ApiSource;
import org.example.storage.Storage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

//класс для опроса апишек
public class AggregatorService {
//создаем логгер. в параметрах нужно имя для того настроить логирования в logback.xml, писался лог в строчке
    private static final Logger LOGGER = Logger.getLogger(AggregatorService.class.getName());

    private final Map<String, ApiSource> sources;
    private final Map<String, Storage> storages;

    public AggregatorService(Map<String, ApiSource> sources, Map<String, Storage> storages) {
        this.sources = sources;
        this.storages = storages;
    }

    public List<CommonModel> pollOnce(String sourceName, Map<String, String> queryParams) throws IOException {
        ApiSource source = sources.get(sourceName.toLowerCase(Locale.ROOT));
        if (source == null) {
            throw new IllegalArgumentException("Unknown API: " + sourceName + ". Available: " + sources.keySet());
        }
        return source.fetchData(queryParams);
    }

    public List<CommonModel> aggregateAndSave(List<String> apiNames,
                                              Map<String, String> queryParams,
                                              String format,
                                              String filename,
                                              boolean append) throws IOException {
        Storage storage = getStorage(format);
        List<CommonModel> allData = new ArrayList<>();
        boolean sourceSucceeded = false;
        IOException lastFailure = null;

        for (String name : apiNames) {
            try {
                allData.addAll(pollOnce(name, queryParams));
                sourceSucceeded = true;
            } catch (IOException e) {
                lastFailure = e;
                LOGGER.warning("Failed to fetch data from '" + name + "': " + e.getMessage());
            }
        }

        if (!sourceSucceeded && lastFailure != null) {
            throw new IOException("Не удалось опросить ни один из выбранных источников.", lastFailure);
        }
        if (sourceSucceeded && (!append || !allData.isEmpty())) {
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
