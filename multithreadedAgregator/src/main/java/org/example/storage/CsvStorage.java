package org.example.storage;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.example.model.CommonModel;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class CsvStorage implements Storage {
    private final ObjectMapper objectMapper;

    public CsvStorage(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void save(List<CommonModel> data, String filename, boolean append) throws Exception {
        File file = new File(filename);
        boolean fileExists = file.exists() && file.length() > 0;

        CSVFormat.Builder formatBuilder = CSVFormat.DEFAULT.builder();
        if (!(append && fileExists)) {
            formatBuilder.setHeader("source", "category", "timestamp", "data");
        }

        try (Writer writer = new FileWriter(file, StandardCharsets.UTF_8, append);
             CSVPrinter printer = new CSVPrinter(writer, formatBuilder.build())) {

            for (CommonModel model : data) {
                String dataAsJson = objectMapper.writeValueAsString(model.getData());
                printer.printRecord(
                        model.getSource(),
                        model.getCategory(),
                        model.getTimestamp(),
                        dataAsJson
                );
            }
        }
    }

    @Override
    public List<CommonModel> read(String filename) throws Exception {
        File file = new File(filename);
        if (!file.exists() || file.length() == 0) {
            return new ArrayList<>();
        }

        List<CommonModel> result = new ArrayList<>();
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader("source", "category", "timestamp", "data")
                .setSkipHeaderRecord(true)
                .build();

        try (Reader reader = new FileReader(file, StandardCharsets.UTF_8);
             CSVParser parser = new CSVParser(reader, format)) {

            for (CSVRecord record : parser) {
                CommonModel model = new CommonModel();
                model.setSource(record.get("source"));
                model.setCategory(record.get("category"));
                model.setTimestamp(Long.parseLong(record.get("timestamp")));

                String dataJson = record.get("data");
                Map<String, Object> dataMap = objectMapper.readValue(dataJson, new TypeReference<>() {});
                model.setData(dataMap);

                result.add(model);
            }
        }
        return result;
    }
}