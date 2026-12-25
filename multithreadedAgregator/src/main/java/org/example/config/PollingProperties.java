package org.example.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

//превращает содержимое appl.yml в типизированный java-объект
@ConfigurationProperties(prefix = "aggregator") //spring-аннотация обоспечивает биндинг
public record PollingProperties(Polling polling, Storage storage, Map<String, Source> sources) {
//record-класс генерирует private final поля, канонический конструктор, equals, toString, hash
//выбрали его, потому что конфиг неизменяем, поддерживает constructor binding(вызов конструктора и передача из yml)
// можно было выбрать Класс с конструктором и @ConstructorBinding(привязка парам из yml не через setters а конструктор)
//канонический конструктор принимает все компоненты в порядке объявления и генерируется только для record
//Relaxed binding — правило Spring Boot, по которому имена в конфиге могут быть записаны в разных стилях, а Spring всё равно сматчит их с полем Java
    public PollingProperties { //конструктор
        if (polling == null || storage == null || sources == null || sources.isEmpty()) {
            throw new IllegalArgumentException("aggregator requires polling, storage and sources");
        }
        sources = Map.copyOf(sources);//делает значения в мапе неизменяемой(private final такого не дает)
    }

    public Source source(String name) {//геттер для source по конкретному имени
        Source source = sources.get(name);//ключа нет-null
        //получить можно через getOrDefault
        if (source == null) {
            throw new IllegalArgumentException("Missing configuration for API: " + name);
        }
        return source;
    }

//static вложенный класс. нет привязки к экземпляру внешнего. не может обращаться к нестатическим полям/методам внешнего класса напрямую.
//Можно создавать без внешнего объекта
    public record Polling(int maxConcurrentTasks, int intervalSeconds, Mode defaultMode) {
        public Polling {
            if (maxConcurrentTasks < 1 || intervalSeconds < 1 || defaultMode == null) {
                throw new IllegalArgumentException("polling requires a positive task limit, a positive interval and a mode");
            }
        }
    }

    public record Storage(Format defaultFormat, String filePath) {
        public Storage {
            if (defaultFormat == null || filePath == null || filePath.isBlank()) {
                throw new IllegalArgumentException("storage requires a format and a file path");
            }
            Path filename = Path.of(filePath).normalize().getFileName();
            if (filename == null || filename.toString().isEmpty() || filename.toString().equals("..")) {
                throw new IllegalArgumentException("storage file path must identify a file");
            }
        }
    }

    public record Source(URI baseUrl, List<Map<String, String>> paramSets) {
//URI - стандартное представление адреса, spring сам парсит
        public Source {
//проверки на null, хоста, тип http/https
            if (baseUrl == null || baseUrl.getHost() == null
                    || !("http".equalsIgnoreCase(baseUrl.getScheme()) || "https".equalsIgnoreCase(baseUrl.getScheme()))) {
                throw new IllegalArgumentException("source requires an HTTP or HTTPS base URL");
            }
//последняя проверка на наличие дубликотов через создания множества Set
            if (paramSets == null || paramSets.size() < 2 || new HashSet<>(paramSets).size() != paramSets.size()) {
                throw new IllegalArgumentException("source requires at least two distinct parameter sets");
            }
//каждую мапу делаем неизменяемой, поток превращаем в неизменяемый список
//список можно сделать неизм через copyOf
            paramSets = paramSets.stream().map(Map::copyOf).toList();
        }
    }

    public enum Mode {
        CREATE, APPEND
    }

    public enum Format {
        JSON, CSV
    }
}
