# Multi-threaded REST API Data Aggregator (Этап 1)

Консольное Java-приложение для сбора, нормализации и сохранения данных из нескольких публичных REST API. Ответы от разных сервисов приводятся к единой модели (`CommonModel`) с поддержкой вложенных объектов и массивов, после чего сохраняются в **JSON** или **CSV**.

---

## Что использовалось в проекте

### Стек технологий и библиотеки
* **Java 21** — основной язык разработки.
* **Apache Maven** (`maven-shade-plugin`) — управление зависимостями и сборка исполняемого fat-JAR.
* **`java.net.http.HttpClient`** — встроенный HTTP-клиент (обёрнут в `HttpClientWrapper` с таймаутами и URL-кодированием параметров).
* **Jackson Databind** — парсинг ответов API (`JsonNode`), сериализация и десериализация JSON.
* **Apache Commons CSV** — чтение и запись табличных файлов `.csv` в кодировке UTF-8.

### Архитектура
Проект разделён на независимые слои с соблюдением принципа открытости/закрытости (OCP) и внедрением зависимостей через единую точку сборки (`AppFactory`):
* `cli` (`CLIOptions`, `CommandLineParser`) — разбор и валидация флагов командной строки.
* `service` (`AggregatorService`) — ядро бизнес-логики: опрос источников, сохранение, чтение и фильтрация (не зависит от консоли).
* `source` (`ApiSource`, `EarthquakeApi`, `SpaceflightNewsApi`, `JobOpeningsApi`) — адаптеры для внешних REST API.
* `http` (`HttpClientWrapper`) — отправка GET-запросов и сборка URL с query-параметрами.
* `storage` (`Storage`, `JsonStorage`, `CsvStorage`) — сохранение (`create` / `append`) и чтение файлов.
* `model` (`CommonModel`) — единая структура записи (`source`, `category`, `timestamp`, `data`).

---

## Используемые API и query-параметры для тренировки

По умолчанию каждый источник использует базовые параметры из `AppFactory`. Любые из них можно дополнить или переопределить через флаг `--params`.

---

### 1. USGS Earthquake API (`earthquake`)
* **Эндпоинт:** `https://earthquake.usgs.gov/fdsnws/event/1/query`
* **Описание:** Данные о землетрясениях в формате GeoJSON.
* **Параметры по умолчанию:** `format=geojson&limit=5&minmagnitude=2.5`
* **Извлекаемые поля (`data`):** `id`, `title`, `place`, `magnitude`, `event_time`, `tsunami` и вложенный объект `coordinates` (`longitude`, `latitude`, `depth_km`).

**Query-параметры:**

| Параметр | Описание | Примеры значений |
| :--- | :--- | :--- |
| `format` | Формат ответа *(для парсера всегда должен оставаться `geojson`)*. | `geojson` |
| `limit` | Максимальное количество событий в ответе (`1` – `20000`). | `limit=3`, `limit=10` |
| `minmagnitude` | Минимальная магнитуда землетрясения. | `minmagnitude=2.5`, `minmagnitude=5.0` |
| `maxmagnitude` | Максимальная магнитуда землетрясения. | `maxmagnitude=6.0` |
| `orderby` | Сортировка: `time`, `time-asc`, `magnitude`, `magnitude-asc`. | `orderby=magnitude` |
| `starttime` / `endtime` | Диапазон дат в формате ISO-8601 (`YYYY-MM-DD`). | `starttime=2026-12-01` |
| `latitude`, `longitude`, `maxradiuskm` | Поиск событий в радиусе (км) от заданной точки. | `latitude=35.6&longitude=139.7&maxradiuskm=500` |

**Примеры для тренировки:**
```bash
# 3 самых сильных землетрясения с магнитудой от 4.5
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis earthquake --params "minmagnitude=4.5&orderby=magnitude&limit=3" --format json --mode create

# Землетрясения в радиусе 500 км от Токио
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis earthquake --params "latitude=35.6&longitude=139.7&maxradiuskm=500&limit=5" --format json --mode create
```

---

### 2. Spaceflight News API v4 (`spaceflight`)
* **Эндпоинт:** `https://api.spaceflightnewsapi.net/v4/articles/`
* **Описание:** Актуальные новости космонавтики и космических миссий.
* **Параметры по умолчанию:** `limit=5&search=spacex`
* **Извлекаемые поля (`data`):** `id`, `title`, `news_site`, `url`, `published_at` и вложенный массив `authors`.

**Query-параметры:**

| Параметр | Описание | Примеры значений |
| :--- | :--- | :--- |
| `limit` | Количество статей в ответе. | `limit=2`, `limit=10` |
| `offset` | Смещение от начала списка (для пагинации). | `offset=5` |
| `search` | Поиск по ключевому слову в заголовке и описании. | `search=spacex`, `search=nasa`, `search=mars` |
| `news_site` | Фильтрация по конкретному изданию. | `news_site=SpaceNews`, `news_site=NASA` |
| `ordering` | Поле сортировки (`-` означает по убыванию). | `ordering=-published_at` |
| `published_at_gte` | Статьи, опубликованные не ранее указанной даты (ISO-8601). | `published_at_gte=2026-12-01T00:00:00Z` |

**Примеры для тренировки:**
```bash
# 2 свежие новости про NASA
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis spaceflight --params "search=nasa&limit=2&ordering=-published_at" --format json --mode create

# 3 новости от издания SpaceNews с пропуском первых 5
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis spaceflight --params "news_site=SpaceNews&limit=3&offset=5" --format json --mode create
```

---

### 3. Remotive Jobs API (`remotive`)
* **Эндпоинт:** `https://remotive.com/api/remote-jobs`
* **Описание:** База вакансий для удалённой работы.
* **Параметры по умолчанию:** `limit=5`
* **Извлекаемые поля (`data`):** `title`, `company`, `category`, `job_type`, `location`, `salary`, `publication_date` и вложенный массив `tags`.

**Query-параметры:**

| Параметр | Описание | Примеры значений |
| :--- | :--- | :--- |
| `limit` | Ограничение количества возвращаемых вакансий. | `limit=5`, `limit=10` |
| `search` | Поиск по ключевым словам в названии и описании. | `search=java`, `search=spring`, `search=python` |
| `category` | Фильтр по категории (slug). | `category=software-dev`, `category=qa`, `category=devops` |
| `company_name` | Фильтр по названию компании-работодателя. | `company_name=gitlab` |

**Примеры для тренировки:**
```bash
# Удалённые вакансии для Java-разработчиков
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis remotive --params "category=software-dev&search=java&limit=5" --format json --mode create

# Вакансии в сфере DevOps
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis remotive --params "category=devops&limit=5" --format json --mode create
```

---

## Сборка и запуск

Сборка исполняемого JAR-файла:
```bash
mvn clean package
```

### Флаги командной строки (CLI)

| Флаг | Описание | Значения |
| :--- | :--- | :--- |
| `--apis` | Список источников через запятую. | `earthquake`, `spaceflight`, `remotive` |
| `--params` | Query-параметры в формате `key1=val1&key2=val2`. | Любые параметры выбранного API |
| `--format` | Формат выходного файла (по умолчанию `json`). | `json`, `csv` |
| `--mode` | Режим записи (по умолчанию `create`). | `create` (перезапись), `append` (дозапись) |
| `--read` | Чтение сохранённого файла и вывод в консоль. | Флаг без значения |
| `--source` | Фильтр по имени источника при использовании `--read`. | `earthquake`, `spaceflight`, `remotive` |

### Основные команды работы

```bash
# 1. Опрос всех 3 API и сохранение в новый JSON-файл
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis earthquake,spaceflight,remotive --format json --mode create

# 2. Дозапись данных в существующий файл (JSON или CSV)
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis spaceflight --format json --mode append
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis earthquake,remotive --format csv --mode create
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --apis spaceflight --format csv --mode append

# 3. Вывод всего файла в консоль
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --read --format json

# 4. Вывод записей только по одному API
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar --read --format csv --source earthquake
```
