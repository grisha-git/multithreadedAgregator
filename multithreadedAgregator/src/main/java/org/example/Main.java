package org.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.cli.CLIOptions;
import org.example.cli.CommandLineParser;
import org.example.model.CommonModel;
import org.example.service.AggregatorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public class Main {
    private static final Logger logger = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        try {
            CLIOptions options = CommandLineParser.parse(args);
            ObjectMapper mapper = AppFactory.createObjectMapper();
            AggregatorService aggregatorService = AppFactory.createAggregatorService(mapper);

            String filename = "results." + options.format();

            if (options.read()) {
                List<CommonModel> data = aggregatorService.readData(
                        options.format(),
                        filename,
                        options.sourceFilter()
                );
                logger.info("Прочитано записей: {}", data.size());
                logger.info("Содержимое файла:\n{}", mapper.writeValueAsString(data));
                return;
            }

            boolean appendMode = options.mode().equals("append");
            List<CommonModel> fetched = aggregatorService.aggregateAndSave(
                    options.apis(),
                    options.queryParams(),
                    options.format(),
                    filename,
                    appendMode
            );

            logger.info("Всего собрано записей: {}", fetched.size());

            if (!fetched.isEmpty()) {
                logger.info("Данные сохранены в {} (режим: {})", filename, options.mode());
            } else {
                logger.warn("Не удалось собрать данные ни из одного источника.");
            }

        } catch (IllegalArgumentException e) {
            logger.error("Ошибка параметров: {}", e.getMessage());
        } catch (Exception e) {
            logger.error("Ошибка выполнения: {}", e.getMessage(), e);
        }
    }
}