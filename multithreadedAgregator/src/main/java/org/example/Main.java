package org.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.cli.CLIOptions;
import org.example.cli.CommandLineParser;
import org.example.model.CommonModel;
import org.example.service.AggregatorService;

import java.util.List;

public class Main {
    public static void main(String[] args) {
        try {
            CLIOptions options = CommandLineParser.parse(args);
            ObjectMapper mapper = AppFactory.createObjectMapper();
            AggregatorService aggregatorService = AppFactory.createAggregatorService(mapper);

            String filename = "results." + options.getFormat();

            if (options.isRead()) {
                List<CommonModel> data = aggregatorService.readData(
                        options.getFormat(),
                        filename,
                        options.getSourceFilter()
                );
                System.out.println("Прочитано записей: " + data.size());
                System.out.println(mapper.writeValueAsString(data));
                return;
            }

            boolean appendMode = options.getMode().equals("append");
            List<CommonModel> fetched = aggregatorService.aggregateAndSave(
                    options.getApis(),
                    options.getQueryParams(),
                    options.getFormat(),
                    filename,
                    appendMode
            );

            System.out.println("Всего собрано записей: " + fetched.size());
            if (!fetched.isEmpty()) {
                System.out.println("Данные сохранены в " + filename + " (режим: " + options.getMode() + ")");
            }
        } catch (IllegalArgumentException e) {
            System.err.println("Ошибка параметров: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("Ошибка выполнения: " + e.getMessage());
        }
    }
}