package org.example.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;
import org.example.polling.PollingScheduler;
import org.example.polling.PollingService;
import org.example.service.AggregatorService;
import org.example.service.ResultsService;
import org.example.source.ApiSource;
import org.example.source.EarthquakeApi;
import org.example.source.JobOpeningsApi;
import org.example.source.SpaceflightNewsApi;
import org.example.storage.CsvStorage;
import org.example.storage.JsonStorage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.function.Function;
import java.util.stream.Collectors;

//собирает и связывает бины
@Configuration(proxyBeanMethods = false)
//класс-конфигурации описывает, какие объекты (бины) должны быть созданы в Spring-контексте и как они связаны
//в скобках параметр - задействование прокси
//вместо @Configuration может быть component у которого нет прокси и он сам bean и возвращает копию а не singleton
//Рефлексия — это возможность программы в рантайме исследовать и вызывать классы/методы/поля по их именам и метаданным.
//контекст - это spring контейнер райнтайм объект, где живут бины и их зависимости
public class AppConfiguration {
    @Bean
    HttpClientWrapper httpClientWrapper() {
        return new HttpClientWrapper();
    }

//object mapper - класс библиотеки jackson для сериализации и десериализации
    @Bean
    EarthquakeApi earthquakeApi(HttpClientWrapper httpClient, ObjectMapper mapper, PollingProperties properties) {
        String baseUrl = properties.source("earthquake").baseUrl().toString();
        return new EarthquakeApi(httpClient, mapper, baseUrl, Map.of("format", "geojson"));
    }

    @Bean
    SpaceflightNewsApi spaceflightNewsApi(HttpClientWrapper httpClient, ObjectMapper mapper, PollingProperties properties) {
        String baseUrl = properties.source("spaceflight").baseUrl().toString();
        return new SpaceflightNewsApi(httpClient, mapper, baseUrl, Map.of());
    }

    @Bean
    JobOpeningsApi jobOpeningsApi(HttpClientWrapper httpClient, ObjectMapper mapper, PollingProperties properties) {
        String baseUrl = properties.source("remotive").baseUrl().toString();
        return new JobOpeningsApi(httpClient, mapper, baseUrl, Map.of());
    }

    @Bean
    JsonStorage jsonStorage(ObjectMapper mapper) {
        return new JsonStorage(mapper);
    }

    @Bean
    CsvStorage csvStorage(ObjectMapper mapper) {
        return new CsvStorage(mapper);
    }

    @Bean
    ResultsService resultsService(JsonStorage json, CsvStorage csv) {
        return new ResultsService(Map.of(PollingProperties.Format.JSON, json, PollingProperties.Format.CSV, csv));
    }

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    ScheduledThreadPoolExecutor pollingExecutor(PollingProperties properties) {
        return new ScheduledThreadPoolExecutor(properties.polling().maxConcurrentTasks(),
                Thread.ofPlatform().name("polling-", 1).factory());
    }

    @Bean
    PollingScheduler pollingScheduler(ObjectProvider<ScheduledThreadPoolExecutor> executors) {
        return new PollingScheduler(executors::getObject);
    }

    @Bean
    PollingService pollingService(PollingProperties properties, AggregatorService aggregator, ResultsService results,
                                  PollingScheduler scheduler) {
        return new PollingService(properties, aggregator, results, scheduler);
    }

//AggregatorService координирует опрос источников и работу с хранилищем, вызывает адаптеры, собирает CommonModel, сохраняет в файл и читает обратно с фильтром
//строим неизменяемую мапу из имени бина и самого бина
    @Bean
    AggregatorService aggregatorService(List<ApiSource> sources, JsonStorage json, CsvStorage csv,
                                        PollingProperties properties) {
        Map<String, ApiSource> sourceRegistry = sources.stream()
                .collect(Collectors.toUnmodifiableMap(ApiSource::getSourceName, Function.identity()));
//ApiSource::getSourceName это сокращенная запись лямбды. пробегается по каждому элементу apiSource
//Function.identity() это функция которая возвращает свой аргумент без изменений
        if (!sourceRegistry.keySet().containsAll(properties.sources().keySet())) {
            throw new IllegalArgumentException("Configured APIs must match the registered sources: " + sourceRegistry.keySet());
        }
//возвращается созданный класс для опроса апишек
        return new AggregatorService(sourceRegistry, Map.of("json", json, "csv", csv));
    }
}
