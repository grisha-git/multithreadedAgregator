package org.example.storage;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.model.CommonModel;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class JsonStorage implements Storage {
    private final ObjectMapper objectMapper;

    public JsonStorage(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void save(List<CommonModel> data, String filename, boolean append) throws IOException {
        File file = new File(filename);
        List<CommonModel> finalData = new ArrayList<>();

        if (append && file.exists() && file.length() > 0) {
            finalData.addAll(read(filename));
        }

        finalData.addAll(data);
        objectMapper.writeValue(file, finalData);
    }

    @Override
    public List<CommonModel> read(String filename) throws IOException {
        File file = new File(filename);
        if (!file.exists() || file.length() == 0) {
            return new ArrayList<>();
        }
        return objectMapper.readValue(file, new TypeReference<>() {});
    }
}